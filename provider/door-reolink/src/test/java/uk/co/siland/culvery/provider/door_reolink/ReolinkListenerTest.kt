package uk.co.siland.culvery.provider.door_reolink

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import uk.co.siland.culvery.capability.door.BitmapSnapshot
import uk.co.siland.culvery.capability.door.DoorEventSink
import uk.co.siland.culvery.capability.door.DoorKind
import uk.co.siland.culvery.capability.door.DoorNotice
import uk.co.siland.culvery.capability.door.MAX_SNAPSHOT_PX
import uk.co.siland.culvery.core.homeassistant.HaProblem
import uk.co.siland.culvery.core.homeassistant.HomeAssistant
import uk.co.siland.culvery.core.homeassistant.HomeAssistantApi
import uk.co.siland.culvery.core.homeassistant.HomeAssistantException
import uk.co.siland.culvery.core.homeassistant.HomeAssistantLink
import uk.co.siland.culvery.core.homeassistant.RegistryEntry
import uk.co.siland.culvery.core.homeassistant.test.FakeHomeAssistantApi
import uk.co.siland.culvery.core.homeassistant.test.TEST_LINK
import uk.co.siland.culvery.core.homeassistant.test.entityState
import uk.co.siland.culvery.core.homeassistant.test.testHomeAssistant
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.retryDelayMillis

/** 26 §5.3, §5.4: rings and movement from the doorbell's socket messages, and the picture each one fetches. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReolinkListenerTest {
    private val visitor = "binary_sensor.reolink_video_doorbell_visitor"
    private val person = "binary_sensor.reolink_video_doorbell_person"
    private val motion = "binary_sensor.reolink_video_doorbell_motion"
    private val camera = "camera.reolink_video_doorbell_snapshots_fluent"
    private val battery = "sensor.reolink_video_doorbell_battery"

    private fun row(id: String, key: String? = null) = RegistryEntry(id, "reolink", "doorbell", null, key)

    private val withCamera = listOf(row(visitor, "visitor"), row(person, "person"), row(motion), row(camera, "snapshots_sub"), row(battery))
    private val withoutCamera = withCamera.filter { it.entityId != camera }

    private val api = FakeHomeAssistantApi().apply {
        registry = withCamera
        states[visitor] = entityState(visitor, "off")
        states[motion] = entityState(motion, "off", mapOf("device_class" to "motion"))
        states[person] = entityState(person, "off", mapOf("device_class" to "motion"))
        states[battery] = entityState(battery, "80", mapOf("device_class" to "battery"))
        pictures[camera] = picture()
    }
    private val link = MutableStateFlow<HomeAssistantLink?>(TEST_LINK)
    private val lit = MutableStateFlow(true)
    private var now = 1_000L
    private val clock = WallClock { now }
    private val sink = RecordingSink()

    private class RecordingSink : DoorEventSink {
        val heard = mutableListOf<Long>()
        val posts = mutableListOf<DoorNotice>()

        override fun heard(atMillis: Long) {
            heard += atMillis
        }

        override fun post(notice: DoorNotice) {
            posts += notice
        }

        override fun listening(bound: Boolean) = Unit

        override val capturing = false
    }

    /** The fake's API with the picture request scripted; the fake still records the call. */
    private class Scripted(private val inner: FakeHomeAssistantApi, private val script: suspend (call: Int) -> ByteArray?) : HomeAssistantApi by inner {
        val waits = mutableListOf<Long>()

        override suspend fun picture(link: HomeAssistantLink, entityId: String, timeoutMs: Long): ByteArray? {
            waits += timeoutMs
            inner.picture(link, entityId, timeoutMs)
            return script(waits.size)
        }
    }

    private fun picture(width: Int = 64, height: Int = 36): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private lateinit var ha: HomeAssistant

    private fun TestScope.listener(over: HomeAssistantApi = api): ReolinkListener {
        ha = testHomeAssistant(over, link, lit, backgroundScope, clock)
        return ReolinkListener(ha, sink, clock, backgroundScope).also {
            it.start()
            runCurrent()
        }
    }

    private suspend fun TestScope.after(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    /** One socket message, every followed entity as given. */
    private fun send(visitor: String = "off", motion: String = "off", person: String = "off", battery: String = "80") {
        api.socket.tryEmit(
            mapOf(
                this.visitor to entityState(this.visitor, visitor),
                this.motion to entityState(this.motion, motion),
                this.person to entityState(this.person, person),
                this.battery to entityState(this.battery, battery),
            ),
        )
    }

    private suspend fun TestScope.say(visitor: String = "off", motion: String = "off", person: String = "off", battery: String = "80") {
        send(visitor, motion, person, battery)
        runCurrent()
    }

    private fun count(call: String) = api.calls.count { it == call }

    private val pictureCalls get() = api.calls.count { it.startsWith("picture") }

    @Test
    fun aPressPostsARingAtOnceThenItsPicture() = runTest {
        val slow = Scripted(api) { delay(2_000).let { picture() } }
        listener(slow)
        say("off")
        now = 5_000
        say("on")
        assertThat(sink.posts).hasSize(1)
        assertThat(sink.posts[0]).isEqualTo(DoorNotice("reolink.ring", 5_000, DoorKind.RING, device = "", whenMillis = 5_000))
        after(2_000)
        assertThat(sink.posts).hasSize(2)
        assertThat(sink.posts[1].key).isEqualTo("reolink.ring")
        assertThat(sink.posts[1].kind).isEqualTo(DoorKind.RING)
        assertThat(sink.posts[1].whenMillis).isEqualTo(5_000)
        assertThat(sink.posts[1].atMillis).isEqualTo(5_000)
        assertThat(sink.posts[1].snapshot).isInstanceOf(BitmapSnapshot::class.java)
        assertThat(slow.waits).containsExactly(PICTURE_WAIT_MS)
    }

    @Test
    fun aMillisecondPressIsStillARing() = runTest {
        listener()
        send("off")
        send("on")
        send("off")
        runCurrent()
        assertThat(sink.posts.map { it.kind }).containsExactly(DoorKind.RING, DoorKind.RING)
        assertThat(sink.posts.map { it.key }.distinct()).containsExactly("reolink.ring")
    }

    @Test
    fun aPressInTheDarkIsHeard() = runTest {
        lit.value = false
        listener()
        assertThat(api.follows).containsExactly(setOf(visitor, motion, person, battery))
        say("off")
        say("on")
        assertThat(sink.posts.first().key).isEqualTo("reolink.ring")
        assertThat(sink.heard).hasSize(1)
    }

    @Test
    fun movementPostsMotionWithAPicture() = runTest {
        listener()
        say()
        now = 7_000
        say(person = "on")
        assertThat(sink.posts.map { it.key }).containsExactly("reolink.motion", "reolink.motion")
        assertThat(sink.posts.map { it.kind }.distinct()).containsExactly(DoorKind.MOTION)
        assertThat(sink.posts.map { it.whenMillis }.distinct()).containsExactly(7_000L)
        assertThat(sink.posts[0].snapshot).isNull()
        assertThat(sink.posts[1].snapshot).isInstanceOf(BitmapSnapshot::class.java)
    }

    @Test
    fun aPictureOfTheWrongTypeLeavesTheRingAlone() = runTest {
        api.pictures[camera] = "<html>not a picture</html>".toByteArray()
        listener()
        say()
        say("on")
        assertThat(sink.posts).hasSize(1)
        assertThat(sink.posts[0].snapshot).isNull()
    }

    @Test
    fun aFirstFailureIsTriedOnceMore() = runTest {
        val flaky = Scripted(api) { call -> if (call == 1) throw HomeAssistantException(HaProblem.UNREACHABLE) else picture() }
        listener(flaky)
        say()
        say("on")
        after(PICTURE_RETRY_AFTER_MS)
        assertThat(pictureCalls).isEqualTo(2)
        assertThat(sink.posts).hasSize(2)
        assertThat(sink.posts[1].snapshot).isInstanceOf(BitmapSnapshot::class.java)
    }

    @Test
    fun aFirstNothingIsTriedOnceMore() = runTest {
        val late = Scripted(api) { call -> if (call == 1) null else picture() }
        listener(late)
        say()
        say("on")
        after(PICTURE_RETRY_AFTER_MS)
        assertThat(pictureCalls).isEqualTo(2)
        assertThat(sink.posts).hasSize(2)
    }

    @Test
    fun theSecondTryWaitsAfterAFailure() = runTest {
        val flaky = Scripted(api) { call -> if (call == 1) throw HomeAssistantException(HaProblem.UNREACHABLE) else picture() }
        listener(flaky)
        say()
        say("on")
        assertThat(PICTURE_RETRY_AFTER_MS).isEqualTo(3_000L)
        after(PICTURE_RETRY_AFTER_MS - 1)
        assertThat(pictureCalls).isEqualTo(1)
        after(1)
        assertThat(pictureCalls).isEqualTo(2)
    }

    @Test
    fun aSecondTryDueAfterAMinuteNeverStarts() = runTest {
        val slow = Scripted(api) {
            delay(58_000)
            now += 58_000
            null
        }
        listener(slow)
        say()
        say("on")
        after(58_000)
        now += PICTURE_RETRY_AFTER_MS
        after(PICTURE_RETRY_AFTER_MS)
        assertThat(pictureCalls).isEqualTo(1)
    }

    // Each try fails after 10 s, as Home Assistant does while the doorbell wakes; the clock also covers the pause that follows.
    private fun waking(picturedFrom: Int) = Scripted(api) { call ->
        delay(10_000)
        now += 10_000 + PICTURE_RETRY_AFTER_MS
        if (call >= picturedFrom) picture() else throw HomeAssistantException(HaProblem.UNREACHABLE)
    }

    @Test
    fun failuresAreTriedAgainUntilAMinuteHasPassed() = runTest {
        listener(waking(picturedFrom = Int.MAX_VALUE))
        say()
        say("on")
        after(120_000)
        assertThat(pictureCalls).isEqualTo(5)
        assertThat(sink.posts).hasSize(1)
    }

    @Test
    fun aPictureOnTheFourthTryIsShown() = runTest {
        listener(waking(picturedFrom = 4))
        say()
        say("on")
        after(120_000)
        assertThat(pictureCalls).isEqualTo(4)
        assertThat(sink.posts).hasSize(2)
        assertThat(sink.posts[1].snapshot).isInstanceOf(BitmapSnapshot::class.java)
    }

    @Test
    fun nothingIsAskedAfterAMinute() = runTest {
        val slow = Scripted(api) {
            delay(61_000)
            now += 61_000
            null
        }
        listener(slow)
        say()
        say("on")
        after(61_000)
        assertThat(pictureCalls).isEqualTo(1)
        assertThat(sink.posts).hasSize(1)
    }

    @Test
    fun noCameraAsksForNoPicture() = runTest {
        api.registry = withoutCamera
        listener()
        say()
        say("on")
        assertThat(sink.posts).hasSize(1)
        assertThat(pictureCalls).isEqualTo(0)
    }

    @Test
    fun noEventAsksForNoPicture() = runTest {
        listener()
        say()
        say(battery = "79")
        say(motion = "unavailable")
        assertThat(sink.posts).isEmpty()
        assertThat(sink.heard).isEmpty()
        assertThat(pictureCalls).isEqualTo(0)
        assertThat(api.calls.filter { it.startsWith("state ") }).isEmpty()
        assertThat(count("states")).isEqualTo(count("registry"))
    }

    @Test
    fun theRegistryIsReadAgainWhenTheSocketOpens() = runTest {
        listener()
        assertThat(count("registry")).isEqualTo(1)
        say()
        assertThat(count("registry")).isEqualTo(2)
        say()
        assertThat(count("registry")).isEqualTo(2)
        api.dropSocket(HaProblem.UNREACHABLE)
        after(retryDelayMillis(0))
        say()
        assertThat(count("registry")).isEqualTo(3)
    }

    @Test
    fun theRegistryIsReadAgainWhenAskedTo() = runTest {
        val listener = listener()
        listener.refresh()
        runCurrent()
        assertThat(count("registry")).isEqualTo(2)
    }

    @Test
    fun aFailedRegistryReadIsRetriedWithBackoff() = runTest {
        api.registryProblem = HaProblem.UNREACHABLE
        val listener = listener()
        assertThat(count("registry")).isEqualTo(1)
        assertThat(listener.looked.value).isFalse()
        after(retryDelayMillis(0) - 1)
        assertThat(count("registry")).isEqualTo(1)
        after(1)
        assertThat(count("registry")).isEqualTo(2)
        after(retryDelayMillis(1))
        assertThat(count("registry")).isEqualTo(3)
        api.registryProblem = null
        after(retryDelayMillis(2))
        assertThat(count("registry")).isEqualTo(4)
        assertThat(listener.looked.value).isTrue()
        assertThat(listener.doorbell.value).isNotNull()
        after(10 * 60_000)
        assertThat(count("registry")).isEqualTo(4)
    }

    @Test
    fun nothingFoundIsLookedAndNull() = runTest {
        api.registry = emptyList()
        val listener = listener()
        assertThat(listener.looked.value).isTrue()
        assertThat(listener.doorbell.value).isNull()
        assertThat(api.follows).isEmpty()
        assertThat(count("states")).isEqualTo(0)
    }

    @Test
    fun aLaterFailedReadKeepsTheDoorbell() = runTest {
        val listener = listener()
        val found = listener.doorbell.value
        assertThat(found).isNotNull()
        api.registryProblem = HaProblem.UNREACHABLE
        listener.refresh()
        after(retryDelayMillis(0) + retryDelayMillis(1))
        assertThat(count("registry")).isAtLeast(3)
        assertThat(listener.doorbell.value).isEqualTo(found)
        assertThat(listener.looked.value).isTrue()
    }

    @Test
    fun aReReadBeforeTheStatesAreThereKeepsMotionAndBattery() = runTest {
        val listener = listener()
        val whole = listener.doorbell.value
        assertThat(whole!!.motion).isEqualTo(motion)
        assertThat(whole.battery).isEqualTo(battery)
        val saved = api.states.toMap()
        api.states.clear()
        api.dropSocket(HaProblem.UNREACHABLE)
        after(retryDelayMillis(0))
        say()
        val reads = count("registry")
        assertThat(reads).isAtLeast(2)
        assertThat(listener.doorbell.value).isEqualTo(whole)
        after(retryDelayMillis(0))
        assertThat(count("registry")).isGreaterThan(reads)
        assertThat(listener.doorbell.value).isEqualTo(whole)
        api.states.putAll(saved)
        after(retryDelayMillis(1) + retryDelayMillis(2))
        assertThat(listener.doorbell.value).isEqualTo(whole)
    }

    @Test
    fun aFirstReadBeforeTheStatesAreThereIsRetried() = runTest {
        val saved = api.states.toMap()
        api.states.clear()
        val listener = listener()
        assertThat(listener.looked.value).isFalse()
        assertThat(listener.doorbell.value).isNull()
        after(retryDelayMillis(0))
        assertThat(count("registry")).isAtLeast(2)
        assertThat(listener.looked.value).isFalse()
        api.states.putAll(saved)
        after(retryDelayMillis(1))
        assertThat(listener.looked.value).isTrue()
        val found = listener.doorbell.value
        assertThat(found!!.motion).isEqualTo(motion)
        assertThat(found.battery).isEqualTo(battery)
    }

    @Test
    fun aRefusedTokenStopsEverything() = runTest {
        val listener = listener()
        say()
        api.dropSocket(HaProblem.TOKEN_REFUSED)
        runCurrent()
        val registryBefore = count("registry")
        val followsBefore = api.follows.size
        listener.refresh()
        after(10 * 60_000)
        assertThat(count("registry")).isEqualTo(registryBefore)
        assertThat(api.follows).hasSize(followsBefore)
        assertThat(pictureCalls).isEqualTo(0)
    }

    @Test
    fun aRefusedReadWaitsForACheck() = runTest {
        api.failNext = HaProblem.TOKEN_REFUSED
        val listener = listener()
        after(10 * 60_000)
        assertThat(count("registry")).isEqualTo(1)
        assertThat(listener.looked.value).isFalse()
        assertThat(api.follows).isEmpty()
        assertThat(pictureCalls).isEqualTo(0)
        ha.check(TEST_LINK)
        after(1)
        assertThat(count("registry")).isEqualTo(2)
        assertThat(listener.looked.value).isTrue()
    }

    @Test
    fun unlinkingForgetsTheDoorbell() = runTest {
        val listener = listener()
        say()
        assertThat(listener.doorbell.value).isNotNull()
        assertThat(listener.latest.value).isNotEmpty()
        link.value = null
        runCurrent()
        assertThat(listener.doorbell.value).isNull()
        assertThat(listener.looked.value).isFalse()
        assertThat(listener.latest.value).isEmpty()
        assertThat(api.cancels).isEqualTo(1)
    }

    @Test
    fun aPressStillOnWhenTheLinkWentIsARingWhenItComesBack() = runTest {
        listener()
        say()
        say("on")
        link.value = null
        runCurrent()
        link.value = TEST_LINK
        runCurrent()
        say("on")
        assertThat(sink.heard).hasSize(2)
    }

    @Test
    fun lastHeardIsToldForEachEvent() = runTest {
        listener()
        say()
        assertThat(sink.heard).isEmpty()
        now = 5_000
        say("on")
        say("off")
        now = 6_000
        say(motion = "on")
        assertThat(sink.heard).containsExactly(5_000L, 6_000L).inOrder()
    }

    @Test
    fun latestHoldsWhatTheSocketLastSaid() = runTest {
        val listener = listener()
        assertThat(listener.latest.value).isEmpty()
        say(battery = "80")
        assertThat(listener.latest.value[battery]?.state).isEqualTo("80")
        say(battery = "79", motion = "on")
        assertThat(listener.latest.value[battery]?.state).isEqualTo("79")
        assertThat(listener.latest.value[motion]?.state).isEqualTo("on")
        assertThat(listener.latest.value.keys).containsExactly(visitor, motion, person, battery)
    }

    @Test
    fun aBigPictureIsHeldNoLargerThanTwiceTheSavedSize() {
        val held = decodeBounded(picture(5_000, 1_000))!!
        assertThat(maxOf(held.width, held.height)).isAtMost(2 * MAX_SNAPSHOT_PX)
        assertThat(maxOf(held.width, held.height)).isGreaterThan(MAX_SNAPSHOT_PX)
        val small = decodeBounded(picture(64, 36))!!
        assertThat(small.width to small.height).isEqualTo(64 to 36)
        assertThat(decodeBounded("<html>".toByteArray())).isNull()
    }
}
