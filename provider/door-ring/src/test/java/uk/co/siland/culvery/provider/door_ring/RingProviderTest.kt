package uk.co.siland.culvery.provider.door_ring

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uk.co.siland.culvery.capability.door.DoorStep

@RunWith(AndroidJUnit4::class)
class RingProviderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() = scope.cancel()

    private fun provider(assumeInstalled: Boolean = false) = RingProvider(context, assumeInstalled, scope)

    private fun launcherInstalled() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(RING_PACKAGE)
        shadowOf(context.packageManager).addResolveInfoForIntent(
            launcher,
            ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = RING_PACKAGE; name = "com.ringapp.MainActivity" } },
        )
    }

    private fun allowAccess(allowed: Boolean) {
        val ours = ComponentName(context, RingNotificationListener::class.java).flattenToString()
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", if (allowed) ours else "")
    }

    private fun checked(provider: RingProvider): List<DoorStep> = runBlocking {
        provider.refresh()
        withTimeout(5_000) { provider.steps.filterNotNull().first() }
    }

    private fun statusOf(provider: RingProvider): String? = runBlocking { withTimeout(5_000) { provider.status.first { true } } }

    @Test
    fun itIsRingAndNeverHoldsCredentials() {
        val provider = provider()
        assertThat(provider.descriptor.id).isEqualTo("door.ring")
        assertThat(provider.descriptor.displayName).isEqualTo("Ring")
        assertThat(provider.descriptor.connectHint).isEqualTo("Sign in as a Ring Shared User, and turn off the Ring app’s notification sound.")
    }

    @Test
    fun noStepsAreKnownUntilTheFirstCheck() {
        assertThat(provider().steps.value).isNull()
        assertThat(statusOf(provider())).isNull()
    }

    /** The real check: Ring's launcher entry, which the manifest's `<queries>` makes visible from Android 11. */
    @Test
    fun theAppStepIsDoneWhenRingCanBeLaunched() {
        allowAccess(true)
        assertThat(checked(provider()).first().done).isFalse()
        launcherInstalled()
        assertThat(checked(provider()).first().done).isTrue()
    }

    /** Debug builds count the Ring app as there: the emulator has none (5 §8.1). */
    @Test
    fun debugBuildsAssumeIt() = assertThat(checked(provider(assumeInstalled = true)).first().done).isTrue()

    @Test
    fun theAccessStepIsDoneWhenAndroidListsOurListener() {
        allowAccess(false)
        assertThat(checked(provider()).last().done).isFalse()
        allowAccess(true)
        assertThat(checked(provider()).last().done).isTrue()
    }

    /** Fails if a step's words, order or tick change, or the status doesn't put access off before the app missing. */
    @Test
    fun eachStateShowsItsStepsAndItsStatusLine() {
        val hint = "Sign in as a Ring Shared User, and turn off the Ring app’s notification sound."
        val access = "Opens Android’s notification access, where you allow Culvery."
        val accessOff = "Culvery can’t see Ring’s notifications. Allow notification access in Settings › Door."
        val appMissing = "The Ring app isn’t on this tablet. Install it and sign in, then check Settings › Door."

        allowAccess(false)
        val neither = provider()
        assertThat(checked(neither).map { Triple(it.title, it.line, it.done) })
            .containsExactly(
                Triple("Ring app installed and signed in", hint, false),
                Triple("Allow notification access", access, false),
            ).inOrder()
        assertThat(statusOf(neither)).isEqualTo(accessOff)

        allowAccess(true)
        val appOff = provider()
        assertThat(checked(appOff).map { it.done }).containsExactly(false, true).inOrder()
        assertThat(statusOf(appOff)).isEqualTo(appMissing)

        allowAccess(false)
        launcherInstalled()
        val accessOnlyOff = provider()
        assertThat(checked(accessOnlyOff).map { it.done }).containsExactly(true, false).inOrder()
        assertThat(statusOf(accessOnlyOff)).isEqualTo(accessOff)

        allowAccess(true)
        val both = provider()
        assertThat(checked(both).map { it.done }).containsExactly(true, true).inOrder()
        assertThat(statusOf(both)).isNull()
    }

    @Test
    fun onlyTheAccessStepOpensAnything() {
        val steps = checked(provider())
        assertThat(steps.first().opens).isEmpty()
        assertThat(steps.last().opensLabel).isEqualTo("open notification access")
        assertThat(steps.last().cantOpen).startsWith("Culvery can’t open notification access.")
    }

    @Test
    fun itReadsNotificationsAndSaysSoOnItsCheck() {
        val provider = provider()
        assertThat(provider.readsNotifications).isTrue()
        assertThat(provider.checkTitle).isEqualTo("Check Ring’s notifications")
        assertThat(provider.checkLine).isEqualTo(CAPTURE_LINE)
        assertThat(runBlocking { provider.settingsNote.first() }).isNull()
    }

    /** Android 11: Culvery's own toggle first, then the list in case One UI lacks it. */
    @Config(sdk = [30])
    @Test
    fun onAndroid11TheScreensAreCulverysToggleThenTheList() {
        val screens = checked(provider()).last().opens
        assertThat(screens.map { it.action })
            .containsExactly(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).inOrder()
        assertThat(screens.first().getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME))
            .isEqualTo(ComponentName(context, RingNotificationListener::class.java).flattenToString())
    }

    @Config(sdk = [29])
    @Test
    fun onAndroid10ItIsTheList() {
        assertThat(checked(provider()).last().opens.map { it.action }).containsExactly(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }
}
