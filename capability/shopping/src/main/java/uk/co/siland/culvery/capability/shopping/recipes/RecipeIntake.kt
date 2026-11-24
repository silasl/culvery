package uk.co.siland.culvery.capability.shopping.recipes

import android.util.Log
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    private val photoFiles: RecipePhotoFiles,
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

    // The ids whose files the directory holds, as of the last sweep and the photos kept since; null while a file may be there with no kept row, so the next pass sweeps.
    private var sweptIds: Set<String>? = null

    // When each recipe's page was last unreached for its photo; a restart forgets them.
    private val unreachedAt = HashMap<String, Long>()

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
            val taken = Taken(read.recipes)
            try {
                if (takeIn(connectionId, source, using, taken, forced)) findPhotos(connectionId, taken)
            } finally {
                val kept = taken.photos
                if (kept > 0) Log.i(TAG, "photos kept $kept")
            }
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

    /** Takes in each waiting task of [taken] while reads are left; false when Shopping no longer holds the pass's connection. */
    private suspend fun takeIn(connectionId: String, source: RecipeSource, conn: Connection, taken: Taken, forced: String?): Boolean {
        val failures = recipes.failuresNow()
        // Logged however the pass ends, a throw included.
        try {
            for ((at, task) in taken.tasks.toList().withIndex()) {
                val link = waitingLink(task, forced, failures) ?: continue
                if (!mayRead()) return true
                if (!takeOne(connectionId, source, conn, taken, at, task, link)) return false
            }
            return true
        } finally {
            if (taken.count > 0) Log.i(TAG, "taken in ${taken.count}")
        }
    }

    /** Reads the page of each recipe of [taken] whose photo is not kept or due a retry, while reads are left, and keeps what it finds. */
    private suspend fun findPhotos(connectionId: String, taken: Taken) {
        val photos = recipes.photosNow()
        val keptIds = photos.filterValues { it.kept }.keys.toSet()
        if (keptIds != sweptIds) {
            photoFiles.sweep(keptIds)
            sweptIds = keptIds
        }
        for (task in taken.tasks) {
            val note = parseNote(task.title, task.note)
            val link = note.link ?: continue
            if (note.ingredients.isEmpty()) continue
            val photo = photos[task.id]
            if (photo != null && (photo.keptFor(link) || (photo.link == link && clock.within(photo.atMillis, RECIPE_PHOTO_RETRY_MS)))) continue
            if (clock.within(unreachedAt[task.id], RECIPE_PHOTO_UNREACHED_MS)) continue
            if (!mayRead(RECIPE_PHOTO_READS_PER_HOUR)) return
            val answer = readPage(link)
            // Unreached is not a miss: it is tried again after the hour.
            if (answer.unreachable) {
                unreachedAt[task.id] = clock.nowMillis()
                continue
            }
            val held = when (val page = answer.page) {
                is PageRead.Failed -> missed(connectionId, task.id, link, PhotoMiss.PAGE)
                is PageRead.Found -> keepPhoto(connectionId, taken, task.id, link, chosenOf(task.title, page.recipes).photo)
            }
            if (!held) return
        }
    }

    /** Fetches, scales and keeps [id]'s photo from [address], or remembers the miss; false when Shopping no longer holds the pass's connection. */
    private suspend fun keepPhoto(connectionId: String, taken: Taken, id: String, link: String, address: String?): Boolean {
        if (address == null) return missed(connectionId, id, link, PhotoMiss.NO_ADDRESS)
        val bytes = orderedReaders.firstNotNullOfOrNull { it.photo(address) } ?: return missed(connectionId, id, link, PhotoMiss.FETCH)
        val jpeg = withContext(Dispatchers.Default) { scalePhoto(bytes) } ?: return missed(connectionId, id, link, PhotoMiss.DECODE)
        if (!holds(connectionId)) return false
        val swept = sweptIds
        sweptIds = null
        try {
            photoFiles.write(id, jpeg)
        } catch (_: IOException) {
            return missed(connectionId, id, link, PhotoMiss.WRITE)
        }
        if (guarded(connectionId) { recipes.putPhoto(id, link, kept = true, clock.nowMillis()) } == null) {
            // Stopped while the file was written: the stop's sweep may have run before it.
            photoFiles.delete(id)
            return false
        }
        taken.photos++
        sweptIds = swept?.plus(id)
        unreachedAt -= id
        return true
    }

    /** Remembers that [id] has no photo for [link], so it waits a week; false when Shopping no longer holds the pass's connection. */
    private suspend fun missed(connectionId: String, id: String, link: String, why: PhotoMiss): Boolean {
        guarded(connectionId) { recipes.putPhoto(id, link, kept = false, clock.nowMillis()) } ?: return false
        unreachedAt -= id
        Log.w(TAG, "photo missed (${why.name})")
        return true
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
        _reading.update { it + task.id }
        val page = try {
            readPage(link).page
        } finally {
            _reading.update { it - task.id }
        }
        if (!holds(connectionId)) return false
        val found = when (page) {
            is PageRead.Failed -> return failed(connectionId, task, page.why)
            is PageRead.Found -> page.recipes
        }
        val chosen = chosenOf(task.title, found)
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
        if (!keep(connectionId, taken, written, link, chosen.guessed, at)) return false
        // Every task before any photo: a pass cancelled at a photo would otherwise leave the page's other recipes unadded.
        val photos = mutableListOf(written.id to chosen.photo)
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
            if (!keep(connectionId, taken, added, link, other.guessed)) return false
            photos += added.id to other.photo
        }
        return photos.all { (id, address) -> keepPhoto(connectionId, taken, id, link, address) }
    }

    /** Puts [task], written from [link]'s page, in the copy and in [taken], in place at [at] or last, marked not checked when [guessed]; false when Shopping no longer holds the pass's connection. */
    private suspend fun keep(connectionId: String, taken: Taken, task: RecipeTask, link: String, guessed: Boolean, at: Int? = null): Boolean {
        guarded(connectionId) {
            recipes.put(task)
            if (guessed) recipes.markUnchecked(task.id, link) else recipes.markChecked(task.id)
        } ?: return false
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

    /** Asks each reader in turn for [link]'s recipes, counting the read: the first found, else the last failure, and whether no reader could reach the page. */
    private suspend fun readPage(link: String): PageAnswer {
        readTimes += clock.nowMillis()
        var last: PageRead = PageRead.Failed(PageFailure.NO_RECIPE)
        var unreachable = true
        for (reader in orderedReaders) {
            val page = reader.read(link)
            if (page is PageRead.Found && page.recipes.isNotEmpty()) return PageAnswer(page, unreachable = false)
            if (page is PageRead.Failed) last = page
            if (page != PageRead.Failed(PageFailure.CANT_REACH)) unreachable = false
        }
        return PageAnswer(last, unreachable)
    }

    /** Whether fewer than [limit] pages were read in the last hour. */
    private fun mayRead(limit: Int = RECIPE_READS_PER_HOUR): Boolean {
        val now = clock.nowMillis()
        while (readTimes.isNotEmpty() && now - readTimes.first() >= HOUR_MS) readTimes.removeFirst()
        return readTimes.size < limit
    }

    /** Whether Shopping still holds the pass's connection, checked before a call that writes where the recipes live. */
    private suspend fun holds(connectionId: String) = shopping.connectionNow(connectionId) != null

    /** Runs [write] under the lock if Shopping still holds the pass's connection; null when it was stopped or reconnected, which cleared the copy (24 ruling 12). */
    private suspend fun <T : Any> guarded(connectionId: String, write: suspend (StoredShopping) -> T): T? = lock.withLock {
        shopping.connectionNow(connectionId)?.let { write(it) }
    }
}

/** The Recipes list as a pass has written it so far, how many tasks it wrote or added, and how many photos it kept. */
private class Taken(read: List<RecipeTask>) {
    val tasks = read.toMutableList()
    var count = 0
    var photos = 0
}

/** What the readers said of a page, and whether every one of them failed to reach it. */
private class PageAnswer(val page: PageRead, val unreachable: Boolean)

/** The recipe of [found] named as [title], else the first. */
private fun chosenOf(title: String, found: List<PageRecipe>): PageRecipe {
    val titleKey = textKey(title)
    return found.firstOrNull { textKey(titleOf(it)) == titleKey } ?: found.first()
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
