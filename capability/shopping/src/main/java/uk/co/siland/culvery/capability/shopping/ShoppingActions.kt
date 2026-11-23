package uk.co.siland.culvery.capability.shopping

import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uk.co.siland.culvery.capability.shopping.db.QueuedEntity
import uk.co.siland.culvery.core.plugin.ApplicationScope
import uk.co.siland.culvery.core.plugin.ToastAction
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.textKey

/** The longest an item's text may be (10 §4.8). */
const val ADD_MAX_CHARS = 100

/** Adds past either rate are refused, so a stuck key or a bored child can't fill the list (10 §4.11). */
const val ADDS_PER_SECOND = 3
const val ADDS_PER_MINUTE = 60

/** How long the row an add matched shows in the accent colour (10 §4.6). */
const val FLASH_MS = 1_200L

/** How long a ticked item can be taken back with Undo, and its toast shows. */
const val TICK_UNDO_MS = 6_000L

private const val ONE_SECOND_MS = 1_000L
private const val ONE_MINUTE_MS = 60_000L

/** Healths in which nothing queued can be sent until someone fixes it in Settings. */
internal val UNFIXED_HEALTHS = setOf(ShoppingHealth.ACCOUNT_GONE, ShoppingHealth.LIST_GONE)

internal fun newShoppingKey(): String = UUID.randomUUID().toString().replace("-", "")

/** What an add did. */
sealed interface AddResult {
    data object Added : AddResult

    /** An open row of [key] already has this text; it flashes instead. */
    data class AlreadyThere(val key: String) : AddResult

    data object Empty : AddResult

    data object TooFast : AddResult

    /** The queue is full while the list can't be reached for good. */
    data object Full : AddResult
}

/** What adding a recipe's ingredients did. */
sealed interface RecipeAdd {
    /** [count] names were queued; none if each was already open or repeated. */
    data class Added(val count: Int) : RecipeAdd

    /** The rest wouldn't fit in the queue, so none were queued. */
    data object Full : RecipeAdd
}

/** Adding, ticking and taking a tick back (10 §4.6, §4.8). Each change is queued, then sent by [ShoppingDrainLoop]. */
@Singleton
class ShoppingActions @Inject constructor(
    private val store: ShoppingStore,
    private val learning: ShoppingLearning,
    private val lock: ShoppingLock,
    private val loop: ShoppingDrainLoop,
    private val checks: ShoppingChecks,
    private val toaster: Toaster,
    private val clock: WallClock,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val recentAdds = ArrayDeque<Long>()

    private val latestTick = Expiring<Ticked>(scope, TICK_UNDO_MS)

    /** The latest tick while Undo can still take it back. */
    internal val undoable: StateFlow<Ticked?> = latestTick.value

    private val matched = Expiring<String>(scope, FLASH_MS)

    /** The row key an add just matched, for [FLASH_MS]. */
    internal val flashing: StateFlow<String?> = matched.value

    /**
     * Queues [text] unless it is empty, already on the list, too fast, or the queue is full. One at a time, and the queue
     * is read under the lock, so two taps at once queue one add.
     */
    suspend fun add(text: String): AddResult = lock.withLock { addLocked(text) }

    /**
     * Queues the names of a recipe's chosen ingredients, none learned and none rate-limited. Names already open on the
     * list or repeated are left out; if the rest won't fit in the queue, nothing is queued.
     */
    suspend fun addFromRecipe(names: List<String>): RecipeAdd = lock.withLock {
        val queue = store.queueNow()
        val rows = shown(store.itemsNow(), queue, undoable.value)
        val open = rows.filter { !it.ticked }.mapTo(HashSet()) { textKey(it.text) }
        val fresh = names.map(::cleaned).filter { it.isNotEmpty() && open.add(textKey(it)) }
        if (queue.size + fresh.size > QUEUE_MAX) return@withLock RecipeAdd.Full
        if (fresh.isEmpty()) return@withLock RecipeAdd.Added(0)
        val now = clock.nowMillis()
        store.inTransaction {
            fresh.asReversed().forEach { store.enqueue(QueuedKind.ADD, newShoppingKey(), null, it, now, excludeIds(queue, it)) }
        }
        loop.wake()
        RecipeAdd.Added(fresh.size)
    }

    private fun cleaned(text: String) = text.trim().take(ADD_MAX_CHARS).trimEnd()

    /** The ids of items this add must never be matched to: those the house just ticked off (10 §4.6). */
    private suspend fun excludeIds(queue: List<QueuedEntity>, cleaned: String): String? {
        val key = textKey(cleaned)
        val ticking = queue.filter { it.kind == QueuedKind.TICK.name && textKey(it.text) == key }.mapNotNull { it.itemId }
        val undoing = undoable.value?.takeIf { textKey(it.text) == key }?.let { it.itemId ?: store.idOfSentAdd(it.clientKey) }
        return joinIds((ticking + listOfNotNull(undoing)).toSet())
    }

    private suspend fun addLocked(text: String): AddResult {
        val cleaned = cleaned(text)
        if (cleaned.isEmpty()) return AddResult.Empty
        val key = textKey(cleaned)
        val queue = store.queueNow()
        val rows = shown(store.itemsNow(), queue, undoable.value)
        rows.firstOrNull { !it.ticked && textKey(it.text) == key }?.let { there ->
            matched.set(there.key)
            checks.askNow()
            return AddResult.AlreadyThere(there.key)
        }
        val now = clock.nowMillis()
        while (recentAdds.isNotEmpty() && now - recentAdds.first() >= ONE_MINUTE_MS) recentAdds.removeFirst()
        if (recentAdds.count { now - it < ONE_SECOND_MS } >= ADDS_PER_SECOND || recentAdds.size >= ADDS_PER_MINUTE) {
            toaster.show(tooFast(cleaned))
            return AddResult.TooFast
        }
        if (queue.size >= QUEUE_MAX && store.connectionNow()?.health in UNFIXED_HEALTHS) return AddResult.Full

        val exclude = excludeIds(queue, cleaned)
        store.inTransaction {
            store.enqueue(QueuedKind.ADD, newShoppingKey(), null, cleaned, now, exclude)
            learning.added(cleaned)
        }
        recentAdds.addLast(now)
        loop.wake()
        return AddResult.Added
    }

    /** Ticks [row] off: queued at once, with an Undo for [TICK_UNDO_MS]. A newer tick takes its place. */
    suspend fun tick(row: ShownItem) {
        val latest = lock.withLock { tickLocked(row) } ?: return
        toaster.show(ticked(latest.text), action = ToastAction(UNDO, TICK_UNDO_MS) { scope.launch { undo(latest) } })
    }

    private suspend fun tickLocked(row: ShownItem): Ticked? {
        val queue = store.queueNow()
        val rows = shown(store.itemsNow(), queue, undoable.value)
        val index = rows.indexOfFirst { it.key == row.key }
        // The list moved under the tap, or the row is already ticked.
        if (index < 0 || rows[index].ticked) return null
        val queuedAdd = row.key.startsWith(QUEUED_KEY_PREFIX)
        val clientKey = if (queuedAdd) row.key.removePrefix(QUEUED_KEY_PREFIX) else newShoppingKey()
        val itemId = if (queuedAdd) null else row.key
        store.inTransaction {
            store.enqueue(QueuedKind.TICK, clientKey, itemId, row.text, clock.nowMillis())
            learning.ticked(row.text)
        }
        val latest = Ticked(itemId, clientKey, row.text, index)
        latestTick.set(latest)
        loop.wake()
        return latest
    }

    /** Takes back [latest]: its tick is dropped if still queued, else an untick is queued. Only the latest tick can be taken back. */
    internal suspend fun undo(latest: Ticked) = lock.withLock {
        if (undoable.value != latest) return@withLock
        latestTick.clear()
        val queue = store.queueNow()
        val queued = queue.firstOrNull { it.kind == QueuedKind.TICK.name && it.clientKey == latest.clientKey }
        // A tick on a queued add had no id until the add was sent.
        val itemId = latest.itemId ?: queued?.itemId ?: store.idOfSentAdd(latest.clientKey)
        // Putting it back as it was: an add made after the tick would leave a second one.
        if (itemId != null) {
            val reAdds = queue.filter { it.kind == QueuedKind.ADD.name && itemId in splitIds(it.excludeIds) }
            reAdds.forEach { store.drop(it.seq) }
            // The refusal was the head add's; with it gone, nothing refused is waiting.
            if (queue.firstOrNull() in reAdds && store.connectionNow()?.health == ShoppingHealth.REFUSED) store.setHealth(ShoppingHealth.OK)
        }
        if (queued != null) {
            store.drop(queued.seq)
        } else if (itemId != null) {
            store.enqueue(QueuedKind.UNTICK, newShoppingKey(), itemId, latest.text, clock.nowMillis())
            loop.wake()
        }
    }
}

/** A value that goes back to null [lifeMillis] after it was set, unless it is set again first. */
private class Expiring<T : Any>(private val scope: CoroutineScope, private val lifeMillis: Long) {
    private val held = MutableStateFlow<T?>(null)
    val value: StateFlow<T?> = held.asStateFlow()
    private var expiry: Job? = null

    fun set(value: T) {
        held.value = value
        expiry?.cancel()
        expiry = scope.launch {
            delay(lifeMillis)
            held.update { if (it == value) null else it }
        }
    }

    fun clear() {
        held.value = null
    }
}
