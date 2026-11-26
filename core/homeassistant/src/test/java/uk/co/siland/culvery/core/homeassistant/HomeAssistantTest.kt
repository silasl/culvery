package uk.co.siland.culvery.core.homeassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import uk.co.siland.culvery.core.homeassistant.test.FakeHomeAssistantApi
import uk.co.siland.culvery.core.homeassistant.test.TEST_LINK
import uk.co.siland.culvery.core.homeassistant.test.entityState
import uk.co.siland.culvery.core.homeassistant.test.testHomeAssistant
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.retryDelayMillis

/** 11 §4.3, §6: one cache, one problem, one socket while a screen watches and the screen is lit; a refused token stops all but Check. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class HomeAssistantTest {
    private val api = FakeHomeAssistantApi()
    private val lit = MutableStateFlow(true)
    private val hoover = entityState("vacuum.hoover", "docked")
    private val battery = entityState("sensor.hoover_battery", "86")
    private val hall = entityState("climate.hall", "heat", mapOf("friendly_name" to "Hall"))

    private var now = 1_000L
    private val clock = WallClock { now }

    private fun TestScope.ha(link: Flow<HomeAssistantLink?> = flowOf(TEST_LINK)) =
        testHomeAssistant(api, link, lit, backgroundScope, clock).also { runCurrent() }

    private suspend fun TestScope.after(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private suspend fun refusal(block: suspend () -> Unit): HaProblem = try {
        block()
        error("Nothing was refused")
    } catch (e: HomeAssistantException) {
        e.problem
    }

    /** Fails if a read doesn't land in the cache, or an entity Home Assistant doesn't have isn't cached as null. */
    @Test
    fun aReadFillsTheCacheAndAMissingOneIsNull() = runTest {
        api.states["vacuum.hoover"] = hoover
        val ha = ha()
        assertThat(ha.read("vacuum.hoover")).isEqualTo(hoover)
        assertThat(ha.read("sensor.hoover_battery")).isNull()
        assertThat(ha.entities.value).containsExactly("vacuum.hoover", hoover, "sensor.hoover_battery", null)
    }

    /** Fails if a failed read leaves no problem, or the next good read doesn't clear it. */
    @Test
    fun aFailureSetsTheProblemAndASuccessClearsIt() = runTest {
        api.states["vacuum.hoover"] = hoover
        val ha = ha()
        api.failNext = HaProblem.UNREACHABLE
        assertThat(refusal { ha.read("vacuum.hoover") }).isEqualTo(HaProblem.UNREACHABLE)
        assertThat(ha.problem.value).isEqualTo(HaProblem.UNREACHABLE)
        ha.read("vacuum.hoover")
        assertThat(ha.problem.value).isNull()
    }

    /** Fails if a changed certificate isn't the link's problem. */
    @Test
    fun aChangedCertificateIsTheLinksProblem() = runTest {
        api.states["vacuum.hoover"] = hoover
        val ha = ha()
        api.failNext = HaProblem.CERTIFICATE_CHANGED
        assertThat(refusal { ha.read("vacuum.hoover") }).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
        assertThat(ha.problem.value).isEqualTo(HaProblem.CERTIFICATE_CHANGED)
    }

    /** Regression guard: Forget (the link going) closes the socket, and the rows then say not linked, with no other problem. */
    @Test
    fun forgetClosesTheSocketAndTheRowsSayNotLinked() = runTest {
        val settings = HomeAssistantSettings(MemoryStore())
        settings.save(TEST_LINK)
        val ha = ha(settings.link)
        ha.watch(flowOf(setOf("vacuum.hoover")))
        after(1_000)
        assertThat(api.follows).hasSize(1)
        settings.forget()
        after(1_000)
        assertThat(api.cancels).isEqualTo(1)
        assertThat(ha.liveSince.value).isNull()
        assertThat(ha.link.value).isNull()
        assertThat(ha.savedLink()).isNull()
        assertThat(ha.problem.value).isNull()
        assertThat(refusal { ha.read("vacuum.hoover") }).isEqualTo(HaProblem.NOT_LINKED)
    }

    /** Fails if a service Home Assistant refuses is taken as the link's problem. */
    @Test
    fun aRefusedServiceLeavesTheProblemAlone() = runTest {
        val ha = ha()
        api.failNext = HaProblem.REFUSED
        assertThat(refusal { ha.call("vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.REFUSED)
        assertThat(ha.problem.value).isNull()
    }

    /** Fails if the certificate read isn't the API's, or a failed one becomes the link's problem. */
    @Test
    fun theCertificateReadRecordsNoProblem() = runTest {
        val ha = ha()
        api.certificate = "cGlu"
        assertThat(ha.certificate(TEST_LINK.baseUrl)).isEqualTo("cGlu")
        api.failNext = HaProblem.UNREACHABLE
        assertThat(refusal { ha.certificate(TEST_LINK.baseUrl) }).isEqualTo(HaProblem.UNREACHABLE)
        assertThat(ha.problem.value).isNull()
        assertThat(api.calls).containsExactly("certificate", "certificate")
    }

    /** Fails if a call with no link saved is anything but Not linked, calls something, or becomes the link's problem. */
    @Test
    fun noLinkIsNotLinkedNotTokenRefused() = runTest {
        val ha = ha(flowOf(null))
        assertThat(refusal { ha.read("vacuum.hoover") }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(refusal { ha.states() }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(refusal { ha.call("vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.NOT_LINKED)
        assertThat(ha.problem.value).isNull()
        assertThat(api.calls).isEmpty()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        after(60_000)
        assertThat(api.follows).isEmpty()
    }

    /** Fails if the saved link isn't found before start() has collected the settings. */
    @Test
    fun savedLinkReadsTheStoreBeforeStart() = runTest {
        val cold = HomeAssistant(api, flowOf(TEST_LINK), lit, clock, backgroundScope)
        assertThat(cold.link.value).isNull()
        assertThat(cold.savedLink()).isEqualTo(TEST_LINK)
    }

    /** Fails if a new link keeps the old one's entities or problem. */
    @Test
    fun aNewLinkStartsAfresh() = runTest {
        api.states["vacuum.hoover"] = hoover
        val link = MutableStateFlow<HomeAssistantLink?>(TEST_LINK)
        val ha = ha(link)
        ha.read("vacuum.hoover")
        api.failNext = HaProblem.UNREACHABLE
        refusal { ha.read("vacuum.hoover") }
        link.value = HomeAssistantLink(TEST_LINK.baseUrl, "new-token", pin = null)
        runCurrent()
        assertThat(ha.link.value).isEqualTo(link.value)
        assertThat(ha.entities.value).isEmpty()
        assertThat(ha.problem.value).isNull()
    }

    /** Fails if the socket opens with no screen watching. */
    @Test
    fun nothingOpensUntilAScreenWatches() = runTest {
        ha()
        after(60_000)
        assertThat(api.follows).isEmpty()
    }

    /** Fails if each watcher opens its own socket, or the socket's states don't reach the cache. */
    @Test
    fun watchersShareOneSocket() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover", "sensor.hoover_battery")))
        ha.watch(flowOf(setOf("climate.hall")))
        runCurrent()
        assertThat(ha.watching).isEqualTo(2)
        assertThat(api.follows.last()).containsExactly("vacuum.hoover", "sensor.hoover_battery", "climate.hall")
        assertThat(api.follows.size - api.cancels).isEqualTo(1)
        api.socket.emit(mapOf("vacuum.hoover" to hoover, "sensor.hoover_battery" to battery, "climate.hall" to null))
        runCurrent()
        assertThat(ha.entities.value).containsExactly("vacuum.hoover", hoover, "sensor.hoover_battery", battery, "climate.hall", null)
    }

    /**
     * Regression guard: fails if the socket stays open while the screen is not lit, if the dark screen leaves the socket's
     * liveness set, or if it doesn't come back when the screen is lit.
     */
    @Test
    fun theSocketClosesWhileTheScreenIsNotLit() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        assertThat(api.follows).hasSize(1)
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        assertThat(ha.liveSince.value).isNotNull()
        lit.value = false
        runCurrent()
        assertThat(api.cancels).isEqualTo(1)
        assertThat(ha.liveSince.value).isNull()
        after(60_000)
        assertThat(api.follows).hasSize(1)
        lit.value = true
        runCurrent()
        assertThat(api.follows).hasSize(2)
    }

    /** Regression guard: fails if waking doesn't open a new follow whose first event fills the cache. */
    @Test
    fun wakingReopensTheSocketWithItsFullRead() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        lit.value = false
        runCurrent()
        lit.value = true
        runCurrent()
        assertThat(api.follows).hasSize(2)
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        assertThat(ha.entities.value).containsExactly("vacuum.hoover", hoover)
    }

    /** Regression guard: fails if a command needs the screen lit to reach Home Assistant. */
    @Test
    fun aCommandWorksWhileTheScreenIsDark() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        lit.value = false
        runCurrent()
        ha.call("vacuum", "start", "vacuum.hoover")
        assertThat(api.calls).hasSize(1)
    }

    /** Fails if a drop leaves no problem, reopens sooner than the backoff's first wait, or the first event doesn't clear it. */
    @Test
    fun aDroppedSocketReopensAndReadsAgain() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.dropSocket(HaProblem.UNREACHABLE)
        runCurrent()
        assertThat(ha.problem.value).isEqualTo(HaProblem.UNREACHABLE)
        after(retryDelayMillis(0) - 1)
        assertThat(api.follows).hasSize(1)
        after(1)
        assertThat(api.follows).hasSize(2)
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        assertThat(ha.problem.value).isNull()
        assertThat(ha.entities.value).containsExactly("vacuum.hoover", hoover)
    }

    /** Fails if one REST call that times out while the socket is live puts a line up that nothing would clear. */
    @Test
    fun aFailedCallWhileTheSocketIsLiveLeavesNoProblem() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        listOf(HaProblem.UNREACHABLE, HaProblem.OFFLINE).forEach { problem ->
            api.failNext = problem
            assertThat(refusal { ha.read("vacuum.hoover") }).isEqualTo(problem)
            assertThat(ha.problem.value).isNull()
        }
        lit.value = false
        runCurrent()
        api.failNext = HaProblem.UNREACHABLE
        refusal { ha.read("vacuum.hoover") }
        assertThat(ha.problem.value).isEqualTo(HaProblem.UNREACHABLE)
    }

    /** Fails if a live socket hides a refused token or a blocked tablet that REST reports. */
    @Test
    fun aRefusedTokenFromRestStillCountsWhileTheSocketIsLive() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        api.failNext = HaProblem.BLOCKED
        refusal { ha.read("vacuum.hoover") }
        assertThat(ha.problem.value).isEqualTo(HaProblem.BLOCKED)
        api.failNext = HaProblem.TOKEN_REFUSED
        refusal { ha.read("vacuum.hoover") }
        assertThat(ha.problem.value).isEqualTo(HaProblem.TOKEN_REFUSED)
    }

    /** Fails if a subscription Home Assistant refuses leaves the row at Checking with no line. */
    @Test
    fun aRefusedSubscriptionShowsALine() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.dropSocket(HaProblem.REFUSED)
        runCurrent()
        assertThat(ha.problem.value).isEqualTo(HaProblem.UNREACHABLE)
    }

    /** Fails if a refused token reopens the socket, or lets a read or a service call reach Home Assistant. */
    @Test
    fun aRefusedTokenStopsEverythingButCheck() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.dropSocket(HaProblem.TOKEN_REFUSED)
        runCurrent()
        assertThat(ha.problem.value).isEqualTo(HaProblem.TOKEN_REFUSED)
        after(600_000)
        assertThat(api.follows).hasSize(1)
        assertThat(refusal { ha.read("vacuum.hoover") }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(refusal { ha.states() }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(refusal { ha.call("vacuum", "start", "vacuum.hoover") }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(api.calls).isEmpty()
        api.failNext = HaProblem.TOKEN_REFUSED
        assertThat(refusal { ha.check(TEST_LINK) }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(api.calls).containsExactly("check")
    }

    /** Fails if a later failure replaces a refused token, which would reopen the socket and send the token again. */
    @Test
    fun aRefusedTokenOutlastsOtherFailures() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.dropSocket(HaProblem.TOKEN_REFUSED)
        runCurrent()
        ha.failed(HaProblem.BLOCKED)
        ha.failed(HaProblem.UNREACHABLE)
        after(600_000)
        assertThat(ha.problem.value).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(api.follows).hasSize(1)
    }

    /** Fails if the wait reads sooner or later than every 5 s, or stops being a wait once the entity shows the change. */
    @Test
    fun awaitEntityReadsEveryFiveSecondsUntilItHolds() = runTest {
        api.states["vacuum.hoover"] = hoover
        val ha = ha()
        var result: EntityState? = null
        var finished = false
        launch {
            result = ha.awaitEntity("vacuum.hoover", CONFIRM_FOR_MS) { it.state == "cleaning" }
            finished = true
        }
        after(CONFIRM_EVERY_MS - 1)
        assertThat(api.calls).isEmpty()
        after(1)
        assertThat(api.calls).containsExactly("state vacuum.hoover")
        assertThat(finished).isFalse()
        api.states["vacuum.hoover"] = entityState("vacuum.hoover", "cleaning")
        after(CONFIRM_EVERY_MS)
        assertThat(api.calls).hasSize(2)
        assertThat(result?.state).isEqualTo("cleaning")
        after(CONFIRM_FOR_MS)
        assertThat(api.calls).hasSize(2)
    }

    /** Fails if the wait gives up before the timeout, or goes on after it. */
    @Test
    fun awaitEntityGivesUpAtTheTimeout() = runTest {
        api.states["vacuum.hoover"] = hoover
        val ha = ha()
        var result: EntityState? = null
        var finished = false
        launch {
            result = ha.awaitEntity("vacuum.hoover", CONFIRM_FOR_MS) { it.state == "cleaning" }
            finished = true
        }
        after(CONFIRM_FOR_MS - 1)
        assertThat(finished).isFalse()
        after(1)
        assertThat(finished).isTrue()
        assertThat(result).isNull()
        val reads = api.calls.size
        after(CONFIRM_FOR_MS)
        assertThat(api.calls).hasSize(reads)
    }

    /** Fails if a change the socket brings has to wait for the next read. */
    @Test
    fun awaitEntityCountsALiveChange() = runTest {
        api.states["vacuum.hoover"] = hoover
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        var result: EntityState? = null
        var finished = false
        launch {
            result = ha.awaitEntity("vacuum.hoover", CONFIRM_FOR_MS) { it.state == "cleaning" }
            finished = true
        }
        after(2_000)
        assertThat(finished).isFalse()
        api.socket.emit(mapOf("vacuum.hoover" to entityState("vacuum.hoover", "cleaning")))
        runCurrent()
        assertThat(result?.state).isEqualTo("cleaning")
        assertThat(api.calls).isEmpty()
    }

    /** Fails if a wait whose every read failed is swallowed, or gives up before the timeout. */
    @Test
    fun awaitEntityPassesOnWhenEveryReadFails() = runTest {
        val ha = ha()
        api.failAll = HaProblem.UNREACHABLE
        var problem: HaProblem? = null
        launch { problem = refusal { ha.awaitEntity("vacuum.hoover", CONFIRM_FOR_MS) { false } } }
        after(CONFIRM_FOR_MS - 1)
        assertThat(problem).isNull()
        after(1)
        assertThat(problem).isEqualTo(HaProblem.UNREACHABLE)
    }

    /** Fails if one failed read ends the wait, rather than the next read that shows the change. */
    @Test
    fun awaitEntityRidesOutOneFailedRead() = runTest {
        api.states["vacuum.hoover"] = entityState("vacuum.hoover", "cleaning")
        val ha = ha()
        api.failNext = HaProblem.UNREACHABLE
        var result: EntityState? = null
        launch { result = ha.awaitEntity("vacuum.hoover", CONFIRM_FOR_MS) { it.state == "cleaning" } }
        after(CONFIRM_EVERY_MS)
        assertThat(result).isNull()
        after(CONFIRM_EVERY_MS)
        assertThat(result?.state).isEqualTo("cleaning")
    }

    /** Fails if an entry cached before the wait confirms it, at once or when the socket brings another entity. */
    @Test
    fun awaitEntityIgnoresAnUnrelatedEmissionCarryingTheOldEntry() = runTest {
        api.states["vacuum.hoover"] = entityState("vacuum.hoover", "cleaning")
        val ha = ha()
        ha.read("vacuum.hoover")
        api.states["vacuum.hoover"] = hoover
        ha.watch(flowOf(setOf("vacuum.hoover", "sensor.hoover_battery")))
        runCurrent()
        var finished = false
        launch {
            ha.awaitEntity("vacuum.hoover", CONFIRM_FOR_MS) { it.state == "cleaning" }
            finished = true
        }
        runCurrent()
        assertThat(finished).isFalse()
        api.socket.emit(mapOf("sensor.hoover_battery" to battery))
        runCurrent()
        assertThat(finished).isFalse()
        assertThat(ha.entities.value["vacuum.hoover"]?.state).isEqualTo("cleaning")
    }

    /** Fails if a read that shows what the cache already held doesn't confirm, as when the change was made elsewhere first. */
    @Test
    fun awaitEntityCountsAReadThatAgreesWithTheCache() = runTest {
        api.states["vacuum.hoover"] = entityState("vacuum.hoover", "cleaning")
        val ha = ha()
        ha.read("vacuum.hoover")
        var result: EntityState? = null
        launch { result = ha.awaitEntity("vacuum.hoover", CONFIRM_FOR_MS) { it.state == "cleaning" } }
        after(CONFIRM_EVERY_MS - 1)
        assertThat(result).isNull()
        after(1)
        assertThat(result?.state).isEqualTo("cleaning")
    }

    /** Fails if the fake lets a test drop a socket that has already closed. */
    @Test
    fun droppingAClosedSocketFails() = runTest {
        val ha = ha()
        val stop = ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        stop()
        runCurrent()
        assertThat(api.cancels).isEqualTo(1)
        val e = runCatching { api.dropSocket(HaProblem.UNREACHABLE) }.exceptionOrNull()
        assertThat(e).isInstanceOf(IllegalStateException::class.java)
    }

    /** Fails if a good Check of the saved token leaves the line or the socket closed. */
    @Test
    fun aGoodCheckOfTheSameTokenReopensTheSocket() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.dropSocket(HaProblem.TOKEN_REFUSED)
        runCurrent()
        ha.check(TEST_LINK)
        assertThat(ha.problem.value).isNull()
        runCurrent()
        assertThat(api.follows).hasSize(2)
    }

    /** Fails if a Check of a link not yet saved clears a refused token, so the old token would be sent again. */
    @Test
    fun aGoodCheckOfAnotherLinkLeavesTheRefusal() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        api.dropSocket(HaProblem.TOKEN_REFUSED)
        runCurrent()
        ha.check(HomeAssistantLink(TEST_LINK.baseUrl, "new-token", pin = null))
        runCurrent()
        assertThat(ha.problem.value).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(api.follows).hasSize(1)
    }

    /** Fails if a failed Check is recorded as the link's problem. */
    @Test
    fun aFailedCheckLeavesTheProblemAlone() = runTest {
        val ha = ha()
        api.failNext = HaProblem.UNREACHABLE
        refusal { ha.check(TEST_LINK) }
        assertThat(ha.problem.value).isNull()
    }

    /** Fails if a second stop removes another watcher. */
    @Test
    fun stoppingTwiceCountsOnce() = runTest {
        val ha = ha()
        val home = ha.watch(flowOf(setOf("vacuum.hoover")))
        ha.watch(flowOf(setOf("climate.hall")))
        runCurrent()
        home()
        home()
        runCurrent()
        assertThat(ha.watching).isEqualTo(1)
        assertThat(api.follows.last()).containsExactly("climate.hall")
        assertThat(api.follows.size - api.cancels).isEqualTo(1)
    }

    /** Fails if a socket opens for a watcher that follows nothing. */
    @Test
    fun nothingWatchedNoSocket() = runTest {
        val ha = ha()
        ha.watch(flowOf(emptySet()))
        after(60_000)
        assertThat(api.follows).isEmpty()
    }

    /** Fails if liveSince isn't the wall time of the socket's first event, or moves on later events, a drop or a reopen. */
    @Test
    fun liveSinceMarksTheSocketsFirstEvent() = runTest {
        val ha = ha()
        assertThat(ha.liveSince.value).isNull()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        assertThat(ha.liveSince.value).isNull()
        now = 5_000
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        assertThat(ha.liveSince.value).isEqualTo(5_000L)
        now = 9_000
        api.socket.emit(mapOf("vacuum.hoover" to entityState("vacuum.hoover", "cleaning")))
        runCurrent()
        assertThat(ha.liveSince.value).isEqualTo(5_000L)
        api.dropSocket(HaProblem.UNREACHABLE)
        runCurrent()
        assertThat(ha.liveSince.value).isNull()
        now = 20_000
        after(retryDelayMillis(0))
        assertThat(ha.liveSince.value).isNull()
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        assertThat(ha.liveSince.value).isEqualTo(20_000L)
    }

    /** Fails if the registry doesn't come through the link, or a failed read doesn't record its problem. */
    @Test
    fun theRegistryIsReadThroughTheLink() = runTest {
        val ha = ha()
        api.registry = HaJson.registry(HaFixtures.REGISTRY)
        assertThat(ha.registry()).hasSize(6)
        assertThat(api.calls).containsExactly("registry")
        api.failNext = HaProblem.UNREACHABLE
        assertThat(refusal { ha.registry() }).isEqualTo(HaProblem.UNREACHABLE)
        assertThat(ha.problem.value).isEqualTo(HaProblem.UNREACHABLE)
    }

    private val door = "binary_sensor.v"

    private fun press(state: String) = entityState(door, state)

    private fun TestScope.listening(
        ha: HomeAssistant,
        ids: Set<String> = setOf(door),
        into: MutableList<Heard> = mutableListOf(),
        pause: Long = 0,
    ) = backgroundScope.launch {
        ha.listen(flowOf(ids)).collect {
            if (pause > 0) delay(pause)
            into += it
        }
    }.also { runCurrent() }

    /** Fails if the dark screen closes the socket of an entity that is listened to. */
    @Test
    fun theSocketStaysOpenInTheDarkForListenedIds() = runTest {
        lit.value = false
        listening(ha())
        after(60_000)
        assertThat(api.follows).containsExactly(setOf(door))
        assertThat(api.cancels).isEqualTo(0)
    }

    /** Fails if the screen lighting or going dark reopens the listening socket, or a message across the flips is lost. */
    @Test
    fun lightingTheScreenLeavesTheListeningSocketOpen() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        val heard = mutableListOf<Heard>()
        listening(ha, into = heard)
        api.socket.emit(mapOf(door to press("off")))
        lit.value = false
        runCurrent()
        api.socket.emit(mapOf(door to press("on")))
        lit.value = true
        runCurrent()
        api.socket.emit(mapOf(door to press("off")))
        lit.value = false
        runCurrent()
        assertThat(api.follows.count { it == setOf(door) }).isEqualTo(1)
        assertThat(api.cancelled).doesNotContain(setOf(door))
        assertThat(heard.map { it.states[door]?.state }).containsExactly("off", "on", "off").inOrder()
    }

    /** Fails if a screen opening or closing reopens the listening socket. */
    @Test
    fun aScreenOpeningLeavesTheListeningSocketOpen() = runTest {
        val ha = ha()
        listening(ha)
        val stop = ha.watch(flowOf(setOf("vacuum.hoover")))
        runCurrent()
        stop()
        runCurrent()
        assertThat(api.follows).containsExactly(setOf(door), setOf("vacuum.hoover"))
        assertThat(api.cancelled).containsExactly(setOf("vacuum.hoover"))
    }

    /** Fails if the listening socket makes the watched one look live while the screen is dark. */
    @Test
    fun liveSinceIsTheWatchedSocketsAlone() = runTest {
        lit.value = false
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        listening(ha)
        api.socket.emit(mapOf(door to press("off")))
        runCurrent()
        assertThat(ha.liveSince.value).isNull()
    }

    /** Fails if a socket opens in the dark for watched ids alone. */
    @Test
    fun darkWithNothingListenedOpensNoSocket() = runTest {
        lit.value = false
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        after(60_000)
        assertThat(api.follows).isEmpty()
    }

    /** Fails if a press that is on for one message is lost to a slow collector, or the order changes. */
    @Test
    fun everyMessageIsHeardInOrderBySlowCollector() = runTest {
        val heard = mutableListOf<Heard>()
        listening(ha(), into = heard, pause = 100)
        api.socket.emit(mapOf(door to press("on")))
        api.socket.emit(mapOf(door to press("off")))
        after(1_000)
        assertThat(heard.map { it.states[door]?.state }).containsExactly("on", "off").inOrder()
    }

    /** Fails if a message without the listened ids is dropped, or carries the watched ones. */
    @Test
    fun aMessageWithNoListenedIdStillDeliversThemAsNull() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        val heard = mutableListOf<Heard>()
        listening(ha, into = heard)
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        assertThat(heard).hasSize(1)
        assertThat(heard.single().states).containsExactly(door, null)
    }

    /** Fails if the first message of a socket isn't marked, a later one is, or a reopened socket isn't marked again. */
    @Test
    fun theFirstMessageAfterOpeningIsMarkedOpened() = runTest {
        val heard = mutableListOf<Heard>()
        listening(ha(), into = heard)
        api.socket.emit(mapOf(door to press("off")))
        api.socket.emit(mapOf(door to press("on")))
        runCurrent()
        assertThat(heard.map { it.opened }).containsExactly(true, false).inOrder()
        api.dropSocket(HaProblem.UNREACHABLE)
        runCurrent()
        after(retryDelayMillis(0))
        api.socket.emit(mapOf(door to press("off")))
        runCurrent()
        assertThat(heard.map { it.opened }).containsExactly(true, false, true).inOrder()
    }

    /** Fails if a refused token leaves the listened socket opening again, or a Check doesn't reopen it. */
    @Test
    fun aRefusedTokenClosesTheListenedSocketUntilACheck() = runTest {
        lit.value = false
        val ha = ha()
        listening(ha)
        api.dropSocket(HaProblem.TOKEN_REFUSED)
        runCurrent()
        after(600_000)
        assertThat(api.follows).hasSize(1)
        ha.check(TEST_LINK)
        runCurrent()
        assertThat(api.follows).hasSize(2)
    }

    /** Fails if a listening socket that drops leaves no problem, or its next message doesn't clear it. */
    @Test
    fun theListeningSocketRecordsAndClearsTheLinksProblem() = runTest {
        val ha = ha()
        listening(ha)
        api.dropSocket(HaProblem.UNREACHABLE)
        runCurrent()
        assertThat(ha.problem.value).isEqualTo(HaProblem.UNREACHABLE)
        after(retryDelayMillis(0))
        api.socket.emit(mapOf(door to press("off")))
        runCurrent()
        assertThat(ha.problem.value).isNull()
    }

    /** Fails if a picture reaches Home Assistant after a refused token. */
    @Test
    fun aPictureIsRefusedLocallyAfterARefusedToken() = runTest {
        val ha = ha()
        listening(ha)
        api.dropSocket(HaProblem.TOKEN_REFUSED)
        runCurrent()
        assertThat(refusal { ha.picture("camera.door", 5_000) }).isEqualTo(HaProblem.TOKEN_REFUSED)
        assertThat(api.calls).isEmpty()
    }

    /** Fails if a picture that times out while the watched socket is live puts a line up that nothing would clear. */
    @Test
    fun aFailedPictureWhileTheSocketIsLiveIsNotTheLinksProblem() = runTest {
        val ha = ha()
        ha.watch(flowOf(setOf("vacuum.hoover")))
        listening(ha)
        api.socket.emit(mapOf("vacuum.hoover" to hoover))
        runCurrent()
        api.pictureProblem = HaProblem.UNREACHABLE
        assertThat(refusal { ha.picture("camera.door", 5_000) }).isEqualTo(HaProblem.UNREACHABLE)
        assertThat(ha.problem.value).isNull()
    }

    /** Fails if a picture that times out in the dark, with only the listening socket live, puts up a line nothing would clear. */
    @Test
    fun aFailedPictureWhileOnlyTheListeningSocketIsLiveIsNotTheLinksProblem() = runTest {
        lit.value = false
        val ha = ha()
        listening(ha)
        api.socket.emit(mapOf(door to press("off")))
        runCurrent()
        api.pictureProblem = HaProblem.UNREACHABLE
        assertThat(refusal { ha.picture("camera.door", 5_000) }).isEqualTo(HaProblem.UNREACHABLE)
        assertThat(ha.problem.value).isNull()
    }

    /** Fails if a picture isn't the API's bytes, or a camera with none isn't null. */
    @Test
    fun aPictureIsReadThroughTheLink() = runTest {
        val ha = ha()
        api.pictures["camera.door"] = byteArrayOf(1, 2, 3)
        assertThat(ha.picture("camera.door", 5_000)).isEqualTo(byteArrayOf(1, 2, 3))
        assertThat(ha.picture("camera.gate", 5_000)).isNull()
        assertThat(api.calls).containsExactly("picture camera.door", "picture camera.gate")
    }

    /** Fails if the dark socket outlives its listener. */
    @Test
    fun stoppingListeningClosesTheDarkSocket() = runTest {
        lit.value = false
        val job = listening(ha())
        assertThat(api.follows).hasSize(1)
        job.cancel()
        runCurrent()
        assertThat(api.cancels).isEqualTo(1)
        after(60_000)
        assertThat(api.follows).hasSize(1)
    }
}
