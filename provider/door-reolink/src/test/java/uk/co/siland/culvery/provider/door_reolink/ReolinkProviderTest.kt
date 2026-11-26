package uk.co.siland.culvery.provider.door_reolink

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import uk.co.siland.culvery.capability.door.DoorEventSink
import uk.co.siland.culvery.capability.door.DoorNotice
import uk.co.siland.culvery.core.homeassistant.HaProblem
import uk.co.siland.culvery.core.homeassistant.HomeAssistantLink
import uk.co.siland.culvery.core.homeassistant.NOT_LINKED
import uk.co.siland.culvery.core.homeassistant.RegistryEntry
import uk.co.siland.culvery.core.homeassistant.problemLine
import uk.co.siland.culvery.core.homeassistant.test.FakeHomeAssistantApi
import uk.co.siland.culvery.core.homeassistant.test.TEST_LINK
import uk.co.siland.culvery.core.homeassistant.test.entityState
import uk.co.siland.culvery.core.homeassistant.test.testHomeAssistant
import uk.co.siland.culvery.core.plugin.WallClock

/** 26 §4: the steps and the one status line, from what the listener has found and heard. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ReolinkProviderTest {
    private val visitor = "binary_sensor.reolink_video_doorbell_visitor"
    private val camera = "camera.reolink_video_doorbell_snapshots_fluent"
    private val battery = "sensor.reolink_video_doorbell_battery"

    private fun row(id: String, key: String? = null) = RegistryEntry(id, "reolink", "doorbell", null, key)

    private val withCamera = listOf(row(visitor, "visitor"), row(camera, "snapshots_sub"), row(battery))

    private val api = FakeHomeAssistantApi().apply {
        registry = withCamera
        states[visitor] = entityState(visitor, "off")
        states[battery] = entityState(battery, "80", mapOf("device_class" to "battery"))
    }
    private val link = MutableStateFlow<HomeAssistantLink?>(TEST_LINK)

    private object NoSink : DoorEventSink {
        override fun heard(atMillis: Long) = Unit

        override fun post(notice: DoorNotice) = Unit

        override fun listening(bound: Boolean) = Unit

        override val capturing = false
    }

    private fun TestScope.provider(saved: Flow<HomeAssistantLink?> = link, sampleOn: Boolean = false): ReolinkProvider {
        val clock = WallClock { 0L }
        val ha = testHomeAssistant(api, saved, scope = backgroundScope, clock = clock)
        val listener = ReolinkListener(ha, NoSink, clock, backgroundScope).also { it.start() }
        return ReolinkProvider(ha, listener, backgroundScope, sampleOn).also { runCurrent() }
    }

    private fun TestScope.say(visitorState: String = "off", batteryState: String = "80") {
        api.socket.tryEmit(mapOf(visitor to entityState(visitor, visitorState), battery to entityState(battery, batteryState)))
        runCurrent()
    }

    private suspend fun ReolinkProvider.line(): String? = status.first()

    @Test
    fun noLinkLeavesTheFirstStepUndone() = runTest {
        link.value = null
        val steps = provider().steps.value!!
        assertThat(steps.map { it.done }).containsExactly(false, false).inOrder()
        assertThat(steps.map { it.title }).containsExactly(LINK_STEP, FOUND_STEP).inOrder()
        assertThat(steps.map { it.line }).containsExactly(LINK_STEP_LINE, FOUND_STEP_LINE).inOrder()
    }

    @Test
    fun linkedButNoDoorbellLeavesTheSecondUndone() = runTest {
        api.registry = emptyList()
        assertThat(provider().steps.value!!.map { it.done }).containsExactly(true, false).inOrder()
    }

    @Test
    fun bothDoneWhenFound() = runTest {
        assertThat(provider().steps.value!!.map { it.done }).containsExactly(true, true).inOrder()
    }

    @Test
    fun aDoneStepShowsItsTitleAlone() = runTest {
        assertThat(provider().steps.value!!.map { it.line }).containsExactly(null, null).inOrder()
    }

    @Test
    fun onlyTheUndoneStepShowsItsLine() = runTest {
        api.registry = emptyList()
        assertThat(provider().steps.value!!.map { it.line }).containsExactly(null, FOUND_STEP_LINE).inOrder()
    }

    @Test
    fun stepsAreNullUntilTheLinkIsRead() = runTest {
        val saved = MutableSharedFlow<HomeAssistantLink?>()
        val provider = provider(saved)
        assertThat(provider.steps.value).isNull()
        assertThat(provider.line()).isNull()
        saved.emit(TEST_LINK)
        runCurrent()
        assertThat(provider.steps.value).isNotNull()
    }

    @Test
    fun neitherStepIsTappable() = runTest {
        provider().steps.value!!.forEach {
            assertThat(it.opens).isEmpty()
            assertThat(it.opensLabel).isNull()
            assertThat(it.cantOpen).isNull()
        }
    }

    @Test
    fun noLinkSaysNotLinked() = runTest {
        link.value = null
        assertThat(provider().line()).isEqualTo(NOT_LINKED)
    }

    @Test
    fun homeAssistantsProblemIsSaidFirst() = runTest {
        val provider = provider()
        say(visitorState = "unavailable", batteryState = "5")
        api.dropSocket(HaProblem.UNREACHABLE)
        runCurrent()
        assertThat(provider.line()).isEqualTo(problemLine(HaProblem.UNREACHABLE))
    }

    @Test
    fun cantFindIsSaidOnceAReadFoundNone() = runTest {
        api.registry = emptyList()
        assertThat(provider().line()).isEqualTo(CANT_FIND)
    }

    @Test
    fun cantFindWaitsForARead() = runTest {
        api.registryProblem = HaProblem.UNREACHABLE
        assertThat(provider().line()).isEqualTo(problemLine(HaProblem.UNREACHABLE))
    }

    @Test
    fun unavailableVisitorSaysTheDoorbellCantBeReached() = runTest {
        val provider = provider()
        say(visitorState = "unavailable", batteryState = "5")
        assertThat(provider.line()).isEqualTo(CANT_REACH)
    }

    @Test
    fun batteryAtFifteenIsSaid() = runTest {
        val provider = provider()
        say(batteryState = "15")
        assertThat(provider.line()).isEqualTo(batteryLow(15))
    }

    @Test
    fun batteryAtSixteenIsNot() = runTest {
        val provider = provider()
        say(batteryState = "16")
        assertThat(provider.line()).isNull()
    }

    @Test
    fun anUnreadableBatteryIsNot() = runTest {
        val provider = provider()
        say(batteryState = "unknown")
        assertThat(provider.line()).isNull()
    }

    @Test
    fun noCameraGivesTheNote() = runTest {
        api.registry = withCamera.filter { it.entityId != camera }
        assertThat(provider().settingsNote.first()).isEqualTo(NO_PICTURE)
    }

    @Test
    fun aCameraGivesNoNote() = runTest {
        assertThat(provider().settingsNote.first()).isNull()
    }

    @Test
    fun itDoesNotReadNotifications() = runTest {
        val provider = provider()
        assertThat(provider.readsNotifications).isFalse()
        assertThat(provider.checkTitle).isEmpty()
        assertThat(provider.checkLine).isEmpty()
        assertThat(provider.descriptor.id).isEqualTo(REOLINK_PROVIDER_ID)
        assertThat(provider.descriptor.displayName).isEqualTo("Reolink")
    }

    @Test
    fun theSampleCountsBothStepsDoneWithNoLinkAndSaysNothing() = runTest {
        link.value = null
        val provider = provider(sampleOn = true)
        assertThat(provider.steps.value!!.map { it.done }).containsExactly(true, true)
        assertThat(provider.line()).isNull()
    }
}
