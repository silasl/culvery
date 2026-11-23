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
import uk.co.siland.culvery.capability.shopping.ItemGoneException
import uk.co.siland.culvery.capability.shopping.ListGoneException
import uk.co.siland.culvery.capability.shopping.ShoppingLock
import uk.co.siland.culvery.capability.shopping.ShoppingRejectedException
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

/** A title the wall writes is cut to this, at a word. */
const val RECIPE_TITLE_MAX_CHARS = 1_024

private const val TAG = "Recipes"
private const val HOUR_MS = 60 * 60_000L

/** Takes in the recipes sent from a phone (24 §5.2); no source or reader call holds [ShoppingLock], and every write is under it. */
@Singleton
class RecipeIntake @Inject constructor(
    private val shopping: ShoppingStore,
    private val recipes: RecipeStore,
    private val sources: Set<@JvmSuppressWildcards RecipeSource>,
    readers: Set<@JvmSuppressWildcards RecipePageReader>,
    private val lock: ShoppingLock,
    private val clock: WallClock,
) {
    // One pass at a time: a pass's tasks live across lock releases, and the reads it counts are shared.
    private val passes = Mutex()

    private val orderedReaders = readers.sortedBy { it::class.java.name }

    // When each page of the last hour was asked for; a restart forgets them (24 ruling 5).
    private val readTimes = ArrayDeque<Long>()

    // So an unchanged read isn't logged every minute.
    private var lastReadCount = -1

    private val _reading = MutableStateFlow(emptySet<String>())

    /** The ids being read now. */
    val reading: StateFlow<Set<String>> = _reading.asStateFlow()

    /** Whether the connected list has recipes beside it: a source for its provider is bound. */
    val hasSource: Flow<Boolean> = shopping.connection
        .map { stored -> stored != null && sources.forConnection(stored.connection) != null }
        .distinctUntilChanged()

    /** Reads the list, then takes in what is waiting. Throws only cancellation. */
    suspend fun check() = passes.withLock { pass(forced = null) }

    /** Forgets [id]'s failure and takes it in now, whatever its settle time. */
    suspend fun tryAgain(id: String) = passes.withLock { pass(forced = id) }

    private suspend fun pass(forced: String?) {
        val started = shopping.connectionNow() ?: return
        val connectionId = started.connection.id
        val source = sources.forConnection(started.connection) ?: return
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
            val newly = guarded(connectionId) { stored -> stored.connection.config == using.config && recipes.setListGone() }
            if (newly == true) Log.w(TAG, "list gone")
        } catch (e: Exception) {
            Log.w(TAG, "A pass failed (${e::class.simpleName})")
        }
    }

    /** Keeps the read, and the config entries merged into the connection as it stands now; that connection, or null when it went. */
    private suspend fun keepRead(connectionId: String, entries: Map<String, String>, recipes: List<RecipeTask>): Connection? =
        guarded(connectionId) { stored ->
            val conn = shopping.mergeConfig(stored, entries)
            this.recipes.saveRead(recipes)
            if (recipes.size != lastReadCount) Log.i(TAG, "read ${recipes.size}")
            lastReadCount = recipes.size
            conn
        }

    private suspend fun takeIn(connectionId: String, source: RecipeSource, conn: Connection, read: List<RecipeTask>, forced: String?) {
        val failures = recipes.failuresNow()
        val taken = Taken(read)
        // Logged however the pass ends, a throw included.
        try {
            for ((at, task) in read.withIndex()) {
                val link = waitingLink(task, forced, failures) ?: continue
                if (!mayRead() || !takeOne(connectionId, source, conn, taken, at, task, link)) return
            }
        } finally {
            if (taken.count > 0) Log.i(TAG, "taken in ${taken.count}")
        }
    }

    /** [task]'s link if it waits to be read now: a link and no ingredients, settled, and not failed in the last day unless [forced]. */
    private fun waitingLink(task: RecipeTask, forced: String?, failures: Map<String, RecipeFailure>): String? {
        val note = parseNote(task.title, task.note)
        val link = note.link ?: return null
        if (note.ingredients.isNotEmpty()) return null
        if (task.id == forced) return link
        // A task dated ahead of the clock is still being typed.
        if (clock.nowMillis() - task.changedAt.toEpochMilli() < RECIPE_SETTLE_MS) return null
        return link.takeUnless { clock.within(failures[task.id]?.atMillis, RECIPE_RETRY_MS) }
    }

    /** Reads [task]'s page and writes what it found into the task, and the page's other recipes as new tasks; false to end the pass. */
    private suspend fun takeOne(connectionId: String, source: RecipeSource, conn: Connection, taken: Taken, at: Int, task: RecipeTask, link: String): Boolean {
        val page = readPage(task.id, link)
        if (!holds(connectionId)) return false
        val found = when (page) {
            is PageRead.Failed -> return failed(connectionId, task, page.why)
            is PageRead.Found -> page.recipes
        }
        val titleKey = textKey(task.title)
        val chosen = found.firstOrNull { textKey(titleOf(it)) == titleKey } ?: found.first()
        val keys = cupboardKeys(taken.tasks.filter { it.id != task.id }.map { parseNote(it.title, it.note) })
        val title = if (takesPageName(task.title, link) && chosen.name.isNotBlank()) titleOf(chosen) else task.title
        val text = writeNote(noteFrom(link, chosen, keys))
        // A note that reads back with no ingredients would be waiting again, so the page would be read and written every pass.
        if (parseNote(title, text).ingredients.isEmpty()) return failed(connectionId, task, PageFailure.NO_RECIPE)
        val written = try {
            source.writeRecipe(conn, task.id, title, text, readAt = task.changedAt)
        } catch (_: ItemGoneException) {
            // Deleted on a phone since the read.
            return true
        } catch (_: ShoppingRejectedException) {
            return failed(connectionId, task, PageFailure.REFUSED)
        }
        if (written == null) {
            Log.i(TAG, "write skipped, changed")
            return true
        }
        if (!keep(connectionId, taken, written, at)) return false
        for (other in found) {
            val otherTitle = titleOf(other)
            val otherKey = textKey(otherTitle)
            if (other === chosen || taken.tasks.any { textKey(it.title) == otherKey }) continue
            val otherText = writeNote(noteFrom(link, other, keys))
            if (parseNote(otherTitle, otherText).ingredients.isEmpty()) continue
            if (!holds(connectionId)) return false
            val added = try {
                source.addRecipe(conn, otherTitle, otherText)
            } catch (_: ShoppingRejectedException) {
                continue
            }
            if (!keep(connectionId, taken, added)) return false
        }
        return true
    }

    /** Puts [task] in the copy and in [taken], in place at [at] or last; false when Shopping no longer holds the pass's connection. */
    private suspend fun keep(connectionId: String, taken: Taken, task: RecipeTask, at: Int? = null): Boolean {
        guarded(connectionId) { recipes.put(task) } ?: return false
        if (at != null) taken.tasks[at] = task else taken.tasks += task
        taken.count++
        return true
    }

    /** Remembers why [task]'s page couldn't be read; false when Shopping no longer holds the pass's connection. */
    private suspend fun failed(connectionId: String, task: RecipeTask, why: PageFailure): Boolean {
        guarded(connectionId) { recipes.failed(task.id, why, task.changedAt.toEpochMilli(), clock.nowMillis()) } ?: return false
        Log.w(TAG, "page failed (${why.name})")
        return true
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
    private suspend fun holds(connectionId: String) = shopping.connectionNow(connectionId) != null

    /** Runs [write] under the lock if Shopping still holds the pass's connection; null when it was stopped or reconnected, which cleared the copy (24 ruling 12). */
    private suspend fun <T : Any> guarded(connectionId: String, write: suspend (StoredShopping) -> T): T? = lock.withLock {
        shopping.connectionNow(connectionId)?.let { write(it) }
    }
}

/** The Recipes list as a pass has written it so far, and how many tasks it wrote or added. */
private class Taken(read: List<RecipeTask>) {
    val tasks = read.toMutableList()
    var count = 0
}

/** [recipe]'s name cut to [RECIPE_TITLE_MAX_CHARS] at a word. */
private fun titleOf(recipe: PageRecipe): String {
    val name = recipe.name
    if (name.length <= RECIPE_TITLE_MAX_CHARS) return name
    val cut = name.substring(0, RECIPE_TITLE_MAX_CHARS + 1).indexOfLast(Char::isWhitespace)
    return name.substring(0, if (cut > 0) cut else RECIPE_TITLE_MAX_CHARS).trimEnd()
}

/** A title that is empty, the link, or the link's site was not typed by a person, so it takes the recipe's name. */
private fun takesPageName(title: String, link: String): Boolean =
    isBlankOrLink(title) || title.trim().equals(siteOf(link), ignoreCase = true)
