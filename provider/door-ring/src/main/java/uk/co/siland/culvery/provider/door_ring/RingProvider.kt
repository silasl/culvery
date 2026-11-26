package uk.co.siland.culvery.provider.door_ring

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uk.co.siland.culvery.capability.door.DoorProvider
import uk.co.siland.culvery.capability.door.DoorStep
import uk.co.siland.culvery.core.plugin.ApplicationScope
import uk.co.siland.culvery.core.plugin.Feature
import uk.co.siland.culvery.core.plugin.ProviderDescriptor
import uk.co.siland.culvery.core.ui.Icons

const val RING_PROVIDER_ID = "door.ring"

private const val RING = "Ring"

/** Connect Ring's first step's hint (5 §2.3, §2.11). */
internal const val RING_HINT = "Sign in as a Ring Shared User, and turn off the Ring app’s notification sound."

/** Ring through its app's notifications (5 §3.2): it never sees Ring credentials. */
@Singleton
class RingProvider internal constructor(
    private val context: Context,
    private val assumeInstalled: Boolean,
    private val scope: CoroutineScope,
) : DoorProvider {
    @Inject
    constructor(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope) : this(context, FakeRings.ENABLED, scope)

    private data class Checks(val appInstalled: Boolean, val accessAllowed: Boolean)

    private val checks = MutableStateFlow<Checks?>(null)

    override val descriptor = ProviderDescriptor(RING_PROVIDER_ID, RING, Icons.DOORBELL, setOf(Feature.READ), connectHint = RING_HINT)

    override val steps: StateFlow<List<DoorStep>?> = checks.map { it?.let(::stepsOf) }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Access off is said before the app missing, though the page lists the app first. */
    override val status: Flow<String?> = checks.map { c ->
        when {
            c == null -> null
            !c.accessAllowed -> accessOff(RING)
            !c.appInstalled -> appMissing(RING)
            else -> null
        }
    }.distinctUntilChanged()

    override val settingsNote: Flow<String?> = flowOf(null)

    override val readsNotifications = true
    override val checkTitle = checkNotifications(RING)
    override val checkLine = CAPTURE_LINE

    override fun refresh() {
        scope.launch { checks.value = Checks(appInstalled(), accessAllowed()) }
    }

    private fun stepsOf(c: Checks) = listOf(
        DoorStep(appStep(RING), RING_HINT, c.appInstalled),
        DoorStep(ACCESS_STEP, ACCESS_STEP_LINE, c.accessAllowed, accessScreens(), OPEN_NOTIFICATION_ACCESS, NOTIFICATION_ACCESS_MISSING),
    )

    /** Ring's launcher entry, visible from Android 11 only through the manifest's `<queries>`. */
    private fun appInstalled(): Boolean = assumeInstalled || context.packageManager.getLaunchIntentForPackage(RING_PACKAGE) != null

    private fun accessAllowed(): Boolean = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    /** Android's notification-access screens, best first: Culvery's own toggle, then the list. */
    private fun accessScreens(): List<Intent> {
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return listOf(list)
        val ours = ComponentName(context, RingNotificationListener::class.java).flattenToString()
        return listOf(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ours), list)
    }
}
