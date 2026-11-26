package uk.co.siland.culvery.capability.door

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import uk.co.siland.culvery.core.plugin.settingsDataStore

/** 5 §5.5, §6: checked on each return to the front and whenever Android binds or unbinds the listener. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DoorHealthTest {
    @get:Rule val folder = TemporaryFolder()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settings by lazy { doorSettings(folder.root, io) }
    private val provider = FakeDoorProvider()
    private val bound = MutableStateFlow<Boolean?>(null)
    private val inFront = MutableStateFlow(true)

    @After
    fun tearDown() = io.cancel()

    private fun TestScope.health() = DoorHealth(provider, settings, bound, inFront, backgroundScope)

    private val accessOff = "Culvery can’t see Ring’s notifications. Allow notification access in Settings › Door."

    private suspend fun awaitSteps() = provider.steps.first { it != null }

    /** Fails if the status speaks before Ring is connected. */
    @Test
    fun nothingIsSaidBeforeRingIsConnected() = runTest {
        provider.installed = false
        provider.access = false
        provider.problem = accessOff
        val health = health()
        awaitSteps()
        assertThat(health.status.first()).isNull()
    }

    /** The provider's line is the status line once connected, a step come undone included. Fails if Door words or reorders it. */
    @Test
    fun theProvidersStatusIsTheStatusOnceConnected() = runTest {
        settings.setConnected(true)
        provider.access = false
        provider.problem = accessOff
        val health = health()
        awaitSteps()
        assertThat(health.status.first()).isEqualTo(accessOff)
    }

    /** Fails if the provider's status shows while Door isn't connected, which its steps being undone would otherwise say. */
    @Test
    fun theProvidersStatusIsNotSaidBeforeConnecting() = runTest {
        provider.problem = "Something is wrong."
        val health = health()
        awaitSteps()
        assertThat(health.status.first()).isNull()
    }

    /** 5 §5.5: every step done connects Ring, whether or not Settings › Door is open. Fails if the connection is never saved. */
    @Test
    fun bothStepsDoneConnectsRing() = runTest {
        // The health runs on a real dispatcher here: the save goes through DataStore's, which the test scheduler doesn't drive.
        DoorHealth(provider, settings, bound, inFront, io)
        withContext(Dispatchers.Default) { withTimeout(5_000) { settings.current.first { it.connected } } }
    }

    /** Fails if a step not done connects, or if a provider that has not answered yet counts as done. */
    @Test
    fun aProviderWithNoStepsYetConnectsNothing() = runTest {
        provider.answers = false
        val health = DoorHealth(provider, settings, bound, inFront, io)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { while (provider.refreshes == 0) delay(10) }
            health.refresh()
            delay(200)
        }
        assertThat(provider.steps.value).isNull()
        assertThat(settings.prefs.first().connected).isFalse()
    }

    /** Fails if an empty list of steps counts as all done. */
    @Test
    fun aProviderWithAnEmptyStepListConnectsNothing() = runTest {
        provider.emptySteps = true
        val health = DoorHealth(provider, settings, bound, inFront, io)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { while (provider.refreshes == 0) delay(10) }
            health.refresh()
            delay(200)
        }
        assertThat(provider.steps.value).isEmpty()
        assertThat(settings.prefs.first().connected).isFalse()
    }

    /** A save that failed is tried again on the next refresh, though the steps are unchanged. Fails if only a change in the steps retries it. */
    @Test
    fun aConnectionThatFailedToSaveIsSavedOnTheNextRefresh() = runTest {
        val real = settingsDataStore(io) { File(folder.root, "flaky.preferences_pb") }
        val attempts = AtomicInteger()
        val flaky = object : DataStore<Preferences> by real {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                if (attempts.getAndIncrement() == 0) throw IOException("disk full")
                return real.updateData(transform)
            }
        }
        val flakySettings = DoorSettings(flaky, io)
        val health = DoorHealth(provider, flakySettings, bound, MutableStateFlow(false), io)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { while (attempts.get() == 0) delay(10) }
            assertThat(flakySettings.current.value.connected).isFalse()
            health.refresh()
            withTimeout(5_000) { flakySettings.current.first { it.connected } }
        }
    }

    /** 5 §5.5: turning access off later leaves the connection; the status says so instead. Fails if access off clears the connection. */
    @Test
    fun turningAccessOffLeavesTheConnection() = runTest {
        settings.setConnected(true)
        health()
        awaitSteps()
        provider.access = false
        bound.value = false
        runCurrent()
        provider.steps.first { it?.get(1)?.done == false }
        assertThat(settings.prefs.first().connected).isTrue()
    }

    /** Fails if the status waits for a resume instead of following Android unbinding and binding the listener. */
    @Test
    fun accessTurnedOffWhileInFrontShowsAtOnceAndClearsWhenBack() = runTest {
        settings.setConnected(true)
        val health = health()
        provider.steps.first { it?.get(1)?.done == true }
        assertThat(health.status.first()).isNull()
        provider.access = false
        provider.problem = accessOff
        bound.value = false
        runCurrent()
        provider.steps.first { it?.get(1)?.done == false }
        assertThat(health.status.first()).isEqualTo(accessOff)
        assertThat(inFront.value).isTrue()
        provider.access = true
        provider.problem = null
        bound.value = true
        runCurrent()
        provider.steps.first { it?.get(1)?.done == true }
        assertThat(health.status.first()).isNull()
    }

    /** Fails if coming back to the front doesn't ask the provider again. */
    @Test
    fun theRingAppRemovedShowsWhenCulveryComesBack() = runTest {
        settings.setConnected(true)
        inFront.value = false
        val health = health()
        awaitSteps()
        val asked = provider.refreshes
        provider.installed = false
        provider.problem = "The Ring app isn’t on this tablet."
        inFront.value = true
        runCurrent()
        provider.steps.first { it?.get(0)?.done == false }
        assertThat(provider.refreshes).isGreaterThan(asked)
        assertThat(health.status.first()).isEqualTo("The Ring app isn’t on this tablet.")
    }

    /** 5 §6: three unrecognised alerts in a row; a recognised one ends it. Fails if the limit isn't three or a recognised alert doesn't reset it. */
    @Test
    fun threeUnrecognisedAlertsSayRingsShowAsNoticeFromRing() = runTest {
        settings.setConnected(true)
        val health = health()
        awaitSteps()
        repeat(2) { settings.countAlert(recognised = false) }
        assertThat(health.status.first()).isNull()
        settings.countAlert(recognised = false)
        assertThat(health.status.first()).isEqualTo("Culvery can’t fully read Ring’s notifications, so rings show as ‘Notice from Ring’.")
        settings.countAlert(recognised = true)
        assertThat(health.status.first()).isNull()
    }

    /** Fails if a provider that doesn't read notifications is told its notices can't be read. */
    @Test
    fun theUnrecognisedRuleIsOnlyForAProviderThatReadsNotifications() = runTest {
        val quiet = FakeDoorProvider(readsNotifications = false)
        val health = DoorHealth(quiet, settings, bound, inFront, backgroundScope)
        settings.setConnected(true)
        quiet.steps.first { it != null }
        repeat(3) { settings.countAlert(recognised = false) }
        assertThat(health.status.first()).isNull()
    }
}
