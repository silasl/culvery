package uk.co.siland.culvery.provider.door_reolink

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import uk.co.siland.culvery.capability.door.BitmapSnapshot
import uk.co.siland.culvery.capability.door.DoorEventSink
import uk.co.siland.culvery.capability.door.DoorKind
import uk.co.siland.culvery.capability.door.DoorNotice
import uk.co.siland.culvery.capability.door.MAX_SNAPSHOT_PX
import uk.co.siland.culvery.core.homeassistant.EntityState
import uk.co.siland.culvery.core.homeassistant.HaProblem
import uk.co.siland.culvery.core.homeassistant.HomeAssistant
import uk.co.siland.culvery.core.homeassistant.HomeAssistantException
import uk.co.siland.culvery.core.homeassistant.RegistryEntry
import uk.co.siland.culvery.core.plugin.ApplicationScope
import uk.co.siland.culvery.core.plugin.Startable
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.attempt
import uk.co.siland.culvery.core.plugin.retryWithBackoff

private const val TAG = "ReolinkListener"

/** How long one picture request waits, and when the listener stops trying (26 §5.4). */
const val PICTURE_WAIT_MS = 30_000L
const val PICTURE_GIVE_UP_MS = 60_000L

/** The picture's second try waits this long after a failed or empty first. */
const val PICTURE_RETRY_AFTER_MS = 3_000L

/** Thrown, with no id in it, to have the registry read retried. */
private class StatesNotThereYet : Exception("The doorbell has no state yet")

private val JPEG_START = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
private val PNG_START = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())

/** [bytes] as a bitmap no longer than twice [MAX_SNAPSHOT_PX] on its long side, or null when they are no JPEG or PNG. */
internal fun decodeBounded(bytes: ByteArray): Bitmap? {
    if (!bytes.startsWith(JPEG_START) && !bytes.startsWith(PNG_START)) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2 * MAX_SNAPSHOT_PX) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

/**
 * Finds the Reolink doorbell in Home Assistant, turns what its listening socket says into rings and movement for the
 * Door tab, and fetches each event's picture (26 §5).
 */
@Singleton
internal class ReolinkListener @Inject constructor(
    private val ha: HomeAssistant,
    private val sink: DoorEventSink,
    private val clock: WallClock,
    @param:ApplicationScope private val scope: CoroutineScope,
) : Startable {
    private val _doorbell = MutableStateFlow<ReolinkDoorbell?>(null)

    /** The doorbell as last found; null before a read succeeds or when Home Assistant has none. */
    val doorbell: StateFlow<ReolinkDoorbell?> = _doorbell.asStateFlow()

    private val _looked = MutableStateFlow(false)

    /** True once a registry read has succeeded, whatever it found. */
    val looked: StateFlow<Boolean> = _looked.asStateFlow()

    private val _latest = MutableStateFlow<Map<String, EntityState?>>(emptyMap())

    /** The doorbell's entities as the listening socket last reported them; empty before it has. Not for detecting a press. */
    val latest: StateFlow<Map<String, EntityState?>> = _latest.asStateFlow()

    private val reads = Channel<Unit>(Channel.CONFLATED)
    private val events = ReolinkEvents()

    /** Read the registry again now. */
    fun refresh() {
        reads.trySend(Unit)
    }

    override fun start() {
        scope.launch {
            ha.link.collectLatest { link ->
                if (link == null) {
                    events.reset()
                    _doorbell.value = null
                    _looked.value = false
                    _latest.value = emptyMap()
                } else {
                    refresh()
                    reads.receiveAsFlow().collect { read() }
                }
            }
        }
        scope.launch { listen() }
    }

    /**
     * One read of the registry and the device classes, retried with backoff until it succeeds; a refused token waits for a
     * Check. A doorbell whose states Home Assistant has not written yet (it is starting) fails the read, so the one
     * already found is kept rather than replaced by one missing Motion and the battery.
     */
    private suspend fun read() {
        val (entries, classes) = flow {
            ha.problem.first { it != HaProblem.TOKEN_REFUSED }
            val entries = ha.registry()
            emit(entries to deviceClasses(entries))
        }
            .retryWithBackoff { e -> Log.w(TAG, "registry failed (${e::class.simpleName})") }
            .first()
        val found = findDoorbell(entries, classes)
        _doorbell.value = found
        _looked.value = true
        Log.d(TAG, "doorbells found: ${doorbellCount(entries)}, parts: $found")
        // Debug builds only: the integration's row kinds, never an id, to correct the matching from.
        if (found?.camera == null) Log.d(TAG, "reolink rows: ${rowKinds(entries)}")
    }

    private suspend fun deviceClasses(entries: List<RegistryEntry>): Map<String, String> {
        val visitor = firstVisitor(entries) ?: return emptyMap()
        val states = ha.states()
        if (states.none { it.entityId == visitor }) throw StatesNotThereYet()
        return states.mapNotNull { state -> state.texts["device_class"]?.let { state.entityId to it } }.toMap()
    }

    private suspend fun listen() {
        ha.listen(_doorbell.map { it?.followed.orEmpty() }.distinctUntilChanged()).collect { heard ->
            _latest.value = heard.states
            if (heard.opened) refresh()
            val bell = _doorbell.value ?: return@collect
            events.heard(bell, heard).forEach { happened(it, bell) }
        }
    }

    private fun happened(event: ReolinkEvent, bell: ReolinkDoorbell) {
        val now = clock.nowMillis()
        val (key, kind) = when (event) {
            ReolinkEvent.RING -> "reolink.ring" to DoorKind.RING
            ReolinkEvent.MOTION -> "reolink.motion" to DoorKind.MOTION
        }
        sink.heard(now)
        val notice = DoorNotice(key, now, kind, device = "", whenMillis = now)
        sink.post(notice)
        bell.camera?.let { camera -> scope.launch { fetchPicture(camera, notice) } }
    }

    /** The event's picture: one more try after a failure or nothing, none after [PICTURE_GIVE_UP_MS], posted again under the same key and time. */
    private suspend fun fetchPicture(camera: String, notice: DoorNotice) {
        var failure: Exception? = null
        for (tries in 1..2) {
            if (tries == 2) delay(PICTURE_RETRY_AFTER_MS)
            if (clock.nowMillis() - notice.atMillis >= PICTURE_GIVE_UP_MS) break
            failure = null
            val bitmap = attempt({ ha.picture(camera, PICTURE_WAIT_MS)?.let(::decodeBounded) }) {
                failure = it
                null
            }
            if (bitmap != null) {
                sink.post(notice.copy(snapshot = BitmapSnapshot(bitmap)))
                Log.i(TAG, "picture: fetched")
                return
            }
            if ((failure as? HomeAssistantException)?.problem == HaProblem.TOKEN_REFUSED) break
        }
        val e = failure
        if (e != null) Log.w(TAG, "picture: failed (${e::class.simpleName})") else Log.i(TAG, "picture: none")
    }
}
