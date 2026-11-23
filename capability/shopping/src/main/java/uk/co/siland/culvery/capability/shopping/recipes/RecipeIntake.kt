package uk.co.siland.culvery.capability.shopping.recipes

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uk.co.siland.culvery.capability.shopping.ListGoneException
import uk.co.siland.culvery.capability.shopping.ShoppingLock
import uk.co.siland.culvery.capability.shopping.ShoppingStore
import uk.co.siland.culvery.capability.shopping.StoredShopping
import uk.co.siland.culvery.core.plugin.Connection
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.textKey
import uk.co.siland.culvery.core.plugin.within

/** A task is left this long after it last changed, so the wall doesn't write under someone still typing (24 §5.2). */
const val RECIPE_SETTLE_MS = 60_000L

/** A page that couldn't be read is tried again no sooner than this, unless its task changes or Try again is pressed. */
const val RECIPE_RETRY_MS = 24 * 60 * 60_000L

/** At most this many pages are read in an hour, so a flooded list can't make the tablet hammer a site (24 §5.3). */
const val RECIPE_READS_PER_HOUR = 10

private const val TAG = "Recipes"
private const val HOUR_MS = 60 * 60_000L

/**
 * Takes in the recipes sent from a phone (24 §5.2): reads the Recipes list, reads the page of each task that holds only
 * a link, and writes its ingredients into the task's note unless the task changed meanwhile. No source or reader call
 * is made holding [ShoppingLock]; every write is made under it, and only while Shopping holds the connection the pass
 * began with. Nothing is logged but counts, the failure's name and the exception's class.
 */
@Singleton
class RecipeIntake @Inject constructor(
    private val shopping: ShoppingStore,
    private val recipes: RecipeStore,
    private val sources: Set<@JvmSuppressWildcards RecipeSource>,
    private val readers: Set<@JvmSuppressWildcards RecipePageReader>,
    private val lock: ShoppingLock,
    private val clock: WallClock,
) {
    // One pass at a time: a pass's tasks live across lock releases, and the reads it counts are shared.
    private val passes = Mutex()

    private val orderedReaders = readers.sortedBy { it::class.java.name }

    // When each page of the last hour was asked for; a restart forgets them (24 ruling 5).
    private val readTimes = ArrayDeque<Long>()

    private val _reading = MutableStateFlow(emptySet<String>())

    /** The ids being read now. */
    val reading: StateFlow<Set<String>> = _reading.asStateFlow()

    /** Whether the connected list has recipes beside it: a source for its provider is bound. */
    val hasSource: Flow<Boolean> = shopping.connection
        .map { stored -> stored != null && sources.any { it.providerId == stored.connection.providerId } }
        .distinctUntilChanged()

    /** Reads the list, then takes in what is waiting. Throws only cancellation. */
    suspend fun check() = passes.withLock { pass(forced = null) }

    /** Forgets [id]'s failure and takes it in now, whatever its settle time. */
    suspend fun tryAgain(id: String) = passes.withLock { pass(forced = id) }

    private suspend fun pass(forced: String?) {
        val started = shopping.connectionNow() ?: return
        val connectionId = started.connection.id
        val source = sources.firstOrNull { it.providerId == started.connection.providerId } ?: return
        var using = started.connection
        try {
            if (forced != null && guarded(connectionId) { recipes.clearFailure(forced) } == null) return
            val read = source.recipes(started.connection)
            using = keepRead(connectionId, read.config, read.recipes) ?: return
            takeIn(connectionId, source, using, read.recipes, forced)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ListGoneException) {
            // A list made again since the pass began is not the one that went.
            guarded(connectionId) { stored -> if (stored.connection.config == using.config) recipes.setListGone() }
            Log.w(TAG, "list gone")
        } catch (e: Exception) {
            Log.w(TAG, "A pass failed (${e::class.simpleName})")
        }
    }

    /** Keeps the read, and the config entries merged into the connection as it stands now; that connection, or null when it went. */
    private suspend fun keepRead(connectionId: String, entries: Map<String, String>, recipes: List<RecipeTask>): Connection? =
        guarded(connectionId) { stored ->
            val conn = stored.connection.copy(config = stored.connection.config + entries)
            if (conn != stored.connection) shopping.replaceConnection(conn)
            this.recipes.saveRead(recipes, clock.nowMillis())
            Log.i(TAG, "read ${recipes.size}")
            conn
        }

    private suspend fun takeIn(connectionId: String, source: RecipeSource, conn: Connection, read: List<RecipeTask>, forced: String?) {
        val tasks = read.toMutableList()
        val failures = recipes.failuresNow()
        val added = mutableListOf<RecipeTask>()
        try {
            for ((at, task) in read.withIndex()) {
                val note = parseNote(task.title, task.note)
                val link = note.link
                if (link == null || note.ingredients.isNotEmpty()) continue
                if (task.id != forced) {
                    // Not within(): a task dated ahead of the tablet's clock is still being typed.
                    if (clock.nowMillis() - task.changedAt.toEpochMilli() < RECIPE_SETTLE_MS) continue
                    if (clock.within(failures[task.id]?.atMillis, RECIPE_RETRY_MS)) continue
                }
                if (!mayRead()) return
                val page = readPage(task.id, link)
                if (!holds(connectionId)) return
                val why = when (page) {
                    is PageRead.Failed -> page.why
                    is PageRead.Found -> {
                        val chosen = page.recipes.firstOrNull { textKey(it.name) == textKey(task.title) } ?: page.recipes.first()
                        val keys = cupboardKeys(tasks.filter { it.id != task.id }.map { parseNote(it.title, it.note) })
                        val title = if (takesPageName(task.title, link)) chosen.name else task.title
                        val text = writeNote(noteFrom(link, chosen, keys))
                        // A note that reads back with no ingredients would be waiting again, so the page would be read and written every pass.
                        if (parseNote(title, text).ingredients.isEmpty()) {
                            PageFailure.NO_RECIPE
                        } else {
                            val written = source.writeRecipe(conn, task.id, title, text, readAt = task.changedAt)
                            if (written == null) {
                                Log.i(TAG, "write skipped, changed")
                                continue
                            }
                            guarded(connectionId) { recipes.put(written) } ?: return
                            tasks[at] = written
                            added += written
                            for (other in page.recipes) {
                                if (other === chosen || tasks.any { textKey(it.title) == textKey(other.name) }) continue
                                val otherText = writeNote(noteFrom(link, other, keys))
                                if (parseNote(other.name, otherText).ingredients.isEmpty()) continue
                                if (!holds(connectionId)) return
                                val made = source.addRecipe(conn, other.name, otherText)
                                guarded(connectionId) { recipes.put(made) } ?: return
                                tasks += made
                                added += made
                            }
                            null
                        }
                    }
                }
                if (why != null) {
                    guarded(connectionId) { recipes.failed(task.id, why, task.changedAt.toEpochMilli(), clock.nowMillis()) } ?: return
                    Log.w(TAG, "page failed (${why.name})")
                }
            }
        } finally {
            if (added.isNotEmpty()) Log.i(TAG, "taken in ${added.size}")
        }
    }

    /** Asks each reader in turn for [link]'s recipes: the first found, else the last failure. */
    private suspend fun readPage(id: String, link: String): PageRead {
        readTimes += clock.nowMillis()
        _reading.update { it + id }
        try {
            var last: PageRead = PageRead.Failed(PageFailure.NO_RECIPE)
            for (reader in orderedReaders) {
                val page = reader.read(link)
                if (page is PageRead.Found && page.recipes.isNotEmpty()) return page
                if (page is PageRead.Failed) last = page
            }
            return last
        } finally {
            _reading.update { it - id }
        }
    }

    private fun mayRead(): Boolean {
        val now = clock.nowMillis()
        while (readTimes.isNotEmpty() && now - readTimes.first() >= HOUR_MS) readTimes.removeFirst()
        return readTimes.size < RECIPE_READS_PER_HOUR
    }

    /** Whether Shopping still holds the pass's connection, checked before a call that writes where the recipes live. */
    private suspend fun holds(connectionId: String) = shopping.connectionNow()?.connection?.id == connectionId

    /** Runs [write] under the lock if Shopping still holds the pass's connection; null when it was stopped or reconnected, which cleared the copy (24 ruling 12). */
    private suspend fun <T : Any> guarded(connectionId: String, write: suspend (StoredShopping) -> T): T? = lock.withLock {
        val stored = shopping.connectionNow()
        if (stored?.connection?.id == connectionId) write(stored) else null
    }
}

/** A title that is empty, the link, or the link's site was not typed by a person, so it takes the recipe's name. */
private fun takesPageName(title: String, link: String): Boolean {
    val typed = title.trim()
    return typed.isEmpty() || linkIn(typed) == typed || typed.equals(siteOf(link), ignoreCase = true)
}
