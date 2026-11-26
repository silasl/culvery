package uk.co.siland.culvery.capability.door

import android.util.Log
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uk.co.siland.culvery.core.plugin.AlertHost
import uk.co.siland.culvery.core.plugin.ApplicationScope

/** Three unrecognised alerts in a row mean Ring's words have changed (5 §6). */
private const val UNRECOGNISED_LIMIT = 3
private const val TAG = "DoorHealth"

/**
 * Whether the tablet can hear the doorbell (5 §5.5, §6), asked of the provider on each return to the front and, for a
 * notification-read doorbell, each time Android binds or unbinds its listener (which it does when notification access
 * is turned off), so the status needn't wait for a resume. Every step done connects the doorbell wherever they were done; a step undone later leaves the
 * connection and shows the status instead.
 */
@Singleton
class DoorHealth internal constructor(
    private val provider: DoorProvider?,
    private val settings: DoorSettings,
    bound: StateFlow<Boolean?>,
    inFront: StateFlow<Boolean>,
    scope: CoroutineScope,
) {
    @Inject
    constructor(
        providers: Set<@JvmSuppressWildcards DoorProvider>,
        settings: DoorSettings,
        recorder: DoorRecorder,
        host: AlertHost,
        @ApplicationScope scope: CoroutineScope,
    ) : this(providers.firstOrNull(), settings, recorder.bound, host.inFront, scope)

    /** Counts every refresh, so a save that failed is tried again by the next one though the steps are equal and a StateFlow drops them. */
    private val refreshed = MutableStateFlow(0)

    init {
        scope.launch {
            refresh()
            merge(inFront.filter { it }, bound.filterNotNull()).collect { refresh() }
        }
        scope.launch {
            val steps = provider?.steps ?: return@launch
            combine(steps.filterNotNull(), settings.prefs, refreshed) { s, prefs, _ -> s.isNotEmpty() && s.all { it.done } && !prefs.connected }
                .filter { it }
                .collect { connect() }
        }
    }

    /** Settings › Door asks again as it opens: the household may have just set the doorbell up. */
    fun refresh() {
        provider?.refresh()
        refreshed.update { it + 1 }
    }

    private suspend fun connect() {
        try {
            settings.setConnected(true)
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't save the doorbell's connection (${e::class.simpleName})")
        }
    }

    /** The one line the Door tab and Settings › Door show when something is wrong; null while all is well or before the doorbell is connected. */
    val status: Flow<String?> = if (provider == null) {
        flowOf(null)
    } else {
        combine(provider.status, settings.prefs) { problem, prefs ->
            when {
                !prefs.connected -> null
                problem != null -> problem
                provider.readsNotifications && prefs.unrecognisedRun >= UNRECOGNISED_LIMIT -> cantFullyRead(provider.descriptor.displayName)
                else -> null
            }
        }.distinctUntilChanged()
    }
}
