package uk.co.siland.culvery.provider.door_reolink

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import uk.co.siland.culvery.capability.door.DoorCheckWords
import uk.co.siland.culvery.capability.door.DoorProvider
import uk.co.siland.culvery.capability.door.DoorStep
import uk.co.siland.culvery.core.homeassistant.EntityState
import uk.co.siland.culvery.core.homeassistant.HomeAssistant
import uk.co.siland.culvery.core.homeassistant.NOT_LINKED
import uk.co.siland.culvery.core.homeassistant.problemLine
import uk.co.siland.culvery.core.plugin.ApplicationScope
import uk.co.siland.culvery.core.plugin.Feature
import uk.co.siland.culvery.core.plugin.ProviderDescriptor
import uk.co.siland.culvery.core.ui.Icons

const val REOLINK_PROVIDER_ID = "door.reolink"

/** The battery line shows at this reading or less (26 §4.4). */
const val LOW_BATTERY = 15

/** The Reolink doorbell through Home Assistant (26): its steps and status come from what [ReolinkListener] found and heard. */
@Singleton
internal class ReolinkProvider internal constructor(
    ha: HomeAssistant,
    private val listener: ReolinkListener,
    scope: CoroutineScope,
    private val sampleOn: Boolean,
) : DoorProvider {
    @Inject
    constructor(ha: HomeAssistant, listener: ReolinkListener, @ApplicationScope scope: CoroutineScope) : this(ha, listener, scope, SampleDoorbell.ENABLED)

    /** Whether a link is saved; null until the saved link has been read once. */
    private val linked: StateFlow<Boolean?> = flow<Boolean?> {
        val saved = ha.savedLink()
        emit(saved != null)
        emitAll(ha.link.dropWhile { it == null && saved != null }.map { it != null })
    }.stateIn(scope, SharingStarted.Eagerly, null)

    override val descriptor = ProviderDescriptor(REOLINK_PROVIDER_ID, "Reolink", Icons.DOORBELL, setOf(Feature.READ))

    private fun sampled(isLinked: Boolean) = sampleOn && !isLinked

    override val steps: StateFlow<List<DoorStep>?> = combine(linked, listener.doorbell) { isLinked, doorbell ->
        isLinked?.let {
            val sampled = sampled(it)
            val linkDone = it || sampled
            val foundDone = doorbell != null || sampled
            listOf(
                DoorStep(LINK_STEP, LINK_STEP_LINE.takeUnless { linkDone }, linkDone),
                DoorStep(FOUND_STEP, FOUND_STEP_LINE.takeUnless { foundDone }, foundDone),
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    override val status: Flow<String?> = combine(linked, ha.problem, listener.looked, listener.doorbell, listener.latest) { isLinked, problem, looked, doorbell, latest ->
        when {
            isLinked == null -> null
            !isLinked -> if (sampled(false)) null else NOT_LINKED
            problem != null -> problemLine(problem)
            looked && doorbell == null -> CANT_FIND
            doorbell != null && latest[doorbell.visitor]?.state == "unavailable" -> CANT_REACH
            else -> lowBattery(doorbell, latest)?.let(::batteryLow)
        }
    }.distinctUntilChanged()

    override val settingsNote: Flow<String?> = listener.doorbell.map { if (it != null && it.camera == null) NO_PICTURE else null }

    override val check: DoorCheckWords? = null

    override fun refresh() = listener.refresh()

    private fun lowBattery(doorbell: ReolinkDoorbell?, latest: Map<String, EntityState?>): Int? {
        val reading = doorbell?.battery?.let { latest[it] }?.state?.toDoubleOrNull() ?: return null
        return if (reading <= LOW_BATTERY) reading.roundToInt() else null
    }
}
