package uk.co.siland.culvery.capability.door.ui

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import uk.co.siland.culvery.capability.door.CAPTURE_MS
import uk.co.siland.culvery.capability.door.CHIME
import uk.co.siland.culvery.capability.door.CHIME_VOLUME
import uk.co.siland.culvery.capability.door.Chime
import uk.co.siland.culvery.capability.door.DONE
import uk.co.siland.culvery.capability.door.DELETE
import uk.co.siland.culvery.capability.door.DELETE_OLDER_EVENTS
import uk.co.siland.culvery.capability.door.DOOR
import uk.co.siland.culvery.capability.door.DoorHealth
import uk.co.siland.culvery.capability.door.DoorPermissions
import uk.co.siland.culvery.capability.door.DoorProvider
import uk.co.siland.culvery.capability.door.DOORBELL_SOUND
import uk.co.siland.culvery.capability.door.DoorSettings
import uk.co.siland.culvery.capability.door.DoorStep
import uk.co.siland.culvery.capability.door.FOLLOW_THEME_ID
import uk.co.siland.culvery.capability.door.FOLLOW_THE_THEME
import uk.co.siland.culvery.capability.door.FOLLOW_THE_THEME_LINE
import uk.co.siland.culvery.capability.door.KEEP_HISTORY_FOR
import uk.co.siland.culvery.capability.door.KeepDays
import uk.co.siland.culvery.capability.door.NOT_DONE_YET
import uk.co.siland.culvery.capability.door.PLAY_CHIME
import uk.co.siland.culvery.capability.door.QUIET_HOURS
import uk.co.siland.culvery.capability.door.doorbellSound
import uk.co.siland.culvery.capability.door.keepLabel
import uk.co.siland.culvery.capability.door.lastHeard
import uk.co.siland.culvery.capability.door.quietHoursLine
import uk.co.siland.culvery.capability.door.shortenQuestion
import uk.co.siland.culvery.core.access.AccessControl
import uk.co.siland.culvery.core.plugin.HouseholdClock
import uk.co.siland.culvery.core.plugin.KEEP
import uk.co.siland.culvery.core.plugin.LocalShellNavigator
import uk.co.siland.culvery.core.plugin.SettingsPage
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.plugin.rememberNowMillis
import uk.co.siland.culvery.core.plugin.save
import uk.co.siland.culvery.core.plugin.saving
import uk.co.siland.culvery.core.sound.NOT_ON_THIS_TABLET
import uk.co.siland.culvery.core.sound.Sound
import uk.co.siland.culvery.core.sound.SoundLibrary
import uk.co.siland.culvery.core.sound.couldntPlay
import uk.co.siland.culvery.core.sound.sayWhyNotPlayed
import uk.co.siland.culvery.core.sound.soundFor
import uk.co.siland.culvery.core.sound.soundNameFromId
import uk.co.siland.culvery.core.sound.tabletLine
import uk.co.siland.culvery.core.ui.ButtonSurface
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.FROM
import uk.co.siland.culvery.core.ui.HhButton
import uk.co.siland.culvery.core.ui.HhConfirmCard
import uk.co.siland.culvery.core.ui.HhIcon
import uk.co.siland.culvery.core.ui.HhListRow
import uk.co.siland.culvery.core.ui.HhPageTitle
import uk.co.siland.culvery.core.ui.HhRadioGroup
import uk.co.siland.culvery.core.ui.HhRadioRow
import uk.co.siland.culvery.core.ui.HhSoundRow
import uk.co.siland.culvery.core.ui.HhSectionLabel
import uk.co.siland.culvery.core.ui.HhSliderRow
import uk.co.siland.culvery.core.ui.HhSwitchRow
import uk.co.siland.culvery.core.ui.HhTimeStepperRow
import uk.co.siland.culvery.core.ui.HhType
import uk.co.siland.culvery.core.ui.Icons
import uk.co.siland.culvery.core.ui.ListRowTokens
import uk.co.siland.culvery.core.ui.ShowingTheme
import uk.co.siland.culvery.core.ui.SettingsTokens
import uk.co.siland.culvery.core.ui.UNTIL
import uk.co.siland.culvery.core.ui.rememberSingleAction

private const val TAG = "DoorSettings"

const val DOOR_PAGE_ID = "door"

/** Settings › Door (5 §5.4), admin-only as the rest of Settings; after Calendars (400), before Tablet lock (900). */
class DoorPage internal constructor(private val content: @Composable () -> Unit) : SettingsPage {
    override val id = DOOR_PAGE_ID
    override val title = DOOR
    override val order = 500

    @Composable
    override fun Content() = content()
}

/** The switch that writes each notification's details to the log, with its [on] state. */
data class DoorCheck(val title: String, val line: String, val on: Boolean)

data class DoorSettingsUi(
    val service: String,
    val volume: Float,
    /** [FOLLOW_THEME_ID] or a sound's id. */
    val doorbell: String,
    /** Every sound the doorbell can play, in the store's order. */
    val sounds: List<Sound>,
    val quietOn: Boolean,
    val quietFrom: LocalTime,
    val quietUntil: LocalTime,
    val status: String?,
    val lastHeard: String,
    /** The provider's connect steps, in page order; empty until it has checked. */
    val steps: List<DoorStep>,
    /** A muted line under the steps, or null. */
    val note: String?,
    /** The notification check's switch, or null for a provider that doesn't read notifications. */
    val check: DoorCheck?,
    val keep: KeepDays,
    /** The shorter keep waiting on its question, or null when none is. */
    val shortenTo: KeepDays? = null,
    val busy: Boolean = false,
    /** The id of the sound being previewed, or null. */
    val previewing: String? = null,
    /** False until the sounds folder has been read; a chosen tablet sound isn't called gone before then. */
    val folderRead: Boolean = true,
)

class DoorSettingsActions(
    val onVolume: (Float) -> Unit,
    val onDoorbell: (String) -> Unit,
    /** A tap on a sound's row: plays it, or stops it while it plays. */
    val onPreview: (Sound) -> Unit,
    val onPlayChime: () -> Unit,
    val onQuietHours: (on: Boolean, from: LocalTime, until: LocalTime) -> Unit,
    val onStep: (DoorStep) -> Unit,
    val onCapture: (Boolean) -> Unit,
    val onKeep: (KeepDays) -> Unit,
    val onKeepAsIs: () -> Unit,
    val onConfirmShorter: () -> Unit,
)

@Composable
fun DoorSettingsScreen(ui: DoorSettingsUi, actions: DoorSettingsActions) {
    val c = Culvery.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.rowGap),
        modifier = Modifier.testTag("settings_door"),
    ) {
        HhPageTitle(DOOR)
        HhSectionLabel(DOORBELL_SOUND)
        HhRadioGroup {
            HhRadioRow(FOLLOW_THE_THEME, FOLLOW_THE_THEME_LINE, ui.doorbell == FOLLOW_THEME_ID, "door_doorbell_$FOLLOW_THEME_ID") { actions.onDoorbell(FOLLOW_THEME_ID) }
            val chosen = ui.sounds.soundFor(ui.doorbell)?.id
            ui.sounds.forEach { sound ->
                HhSoundRow(
                    sound.name, sound.tabletLine, ui.previewing == sound.id, chosen == sound.id, "door_doorbell_${sound.id}",
                    onPlay = { actions.onPreview(sound) }, onChoose = { actions.onDoorbell(sound.id) },
                )
            }
            remember(ui.doorbell) { soundNameFromId(ui.doorbell) }?.takeIf { ui.sounds.none { it.id == ui.doorbell } }?.let { name ->
                HhRadioRow(name, NOT_ON_THIS_TABLET.takeIf { ui.folderRead }, selected = true, "door_doorbell_${ui.doorbell}") {}
            }
        }
        HhSectionLabel(CHIME)
        HhSliderRow(
            CHIME_VOLUME, (ui.volume * 100).roundToInt(), "door_volume",
            onLetGo = { actions.onVolume(it / 100f) }, steps = DoorDimens.VOLUME_STEPS,
        )
        HhButton(PLAY_CHIME, actions.onPlayChime, Modifier.testTag("door_play_chime"), icon = Icons.DOORBELL, on = ButtonSurface.Bg)
        HhSectionLabel(QUIET_HOURS)
        HhSwitchRow(QUIET_HOURS, quietHoursLine(ui.quietFrom, ui.quietUntil), ui.quietOn, "door_quiet", onChange = { actions.onQuietHours(it, ui.quietFrom, ui.quietUntil) })
        HhTimeStepperRow(FROM, "quiet hours start", ui.quietFrom, "door_from") { actions.onQuietHours(ui.quietOn, it, ui.quietUntil) }
        HhTimeStepperRow(UNTIL, "quiet hours end", ui.quietUntil, "door_until") { actions.onQuietHours(ui.quietOn, ui.quietFrom, it) }
        HhSectionLabel(KEEP_HISTORY_FOR)
        HhRadioGroup {
            KeepDays.entries.forEach { option ->
                HhRadioRow(keepLabel(option), null, option == ui.keep, "door_keep_${option.days}") { actions.onKeep(option) }
            }
        }
        ui.shortenTo?.let {
            HhConfirmCard(
                tag = "door_keep_confirm", title = shortenQuestion(it),
                keep = KEEP, keepTag = "door_keep_as_is",
                confirm = DELETE, confirmTag = "door_keep_delete",
                busy = ui.busy, onKeep = actions.onKeepAsIs, onConfirm = actions.onConfirmShorter,
            )
        }
        HhSectionLabel(ui.service)
        ui.status?.let { DoorStatusLine(it) }
        Text(ui.lastHeard, style = HhType.body, color = c.mute, modifier = Modifier.testTag("door_last_heard"))
        ui.steps.forEachIndexed { i, step ->
            StepRow(step, tag = "door_step_$i", onClick = if (step.opens.isEmpty()) null else ({ actions.onStep(step) }))
        }
        ui.note?.let { Text(it, style = HhType.body, color = c.mute, modifier = Modifier.testTag("door_note")) }
        ui.check?.let { HhSwitchRow(it.title, it.line, it.on, "door_capture", actions.onCapture) }
    }
}

/** A connect step (5 §5.5), ticked when done. */
@Composable
private fun StepRow(step: DoorStep, tag: String, onClick: (() -> Unit)?) {
    val c = Culvery.colors
    val done = step.done
    HhListRow(
        title = step.title,
        subtitle = step.line,
        modifier = Modifier.testTag(tag).semantics { stateDescription = if (done) DONE else NOT_DONE_YET },
        leading = {
            HhIcon(
                if (done) Icons.CHECK else Icons.INFO,
                size = ListRowTokens.icon,
                tint = if (done) c.accent else c.mute,
                modifier = if (done) Modifier.testTag("${tag}_done") else Modifier,
            )
        },
        onClick = onClick,
        clickLabel = onClick?.let { step.opensLabel },
    )
}

/** Settings › Door with its data; says when a setting didn't save. */
@Composable
internal fun DoorSettingsHost(
    settings: DoorSettings,
    health: DoorHealth,
    provider: DoorProvider,
    chime: Chime,
    library: SoundLibrary,
    clock: HouseholdClock,
    zone: Flow<ZoneId>,
    toaster: Toaster,
    showing: ShowingTheme,
    access: AccessControl,
) {
    val prefs by settings.prefs.collectAsStateWithLifecycle(null)
    val sounds by library.choices.collectAsStateWithLifecycle(null)
    val folderRead by library.firstReadDone.collectAsStateWithLifecycle()
    val previewing by chime.previewing.collectAsStateWithLifecycle()
    val birthday by showing.birthdayShowing.collectAsStateWithLifecycle()
    val steps by provider.steps.collectAsStateWithLifecycle()
    val note by provider.settingsNote.collectAsStateWithLifecycle(null)
    val status by health.status.collectAsStateWithLifecycle(null)
    val householdZone by zone.collectAsStateWithLifecycle(null)
    val now = rememberNowMillis(clock)
    val navigator = LocalShellNavigator.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { health.refresh() }
    LaunchedEffect(Unit) { library.refresh() }
    val p = prefs ?: return
    val choices = sounds ?: return
    val z = householdZone ?: return
    var shortenTo by remember { mutableStateOf<KeepDays?>(null) }
    val logSave: (Exception) -> Unit = { Log.w(TAG, "Couldn't save a door setting (${it::class.simpleName})") }
    val change = scope.saving(toaster, logSave)
    val shorten = rememberSingleAction(Unit, logSave)
    val service = provider.descriptor.displayName
    DoorSettingsScreen(
        DoorSettingsUi(
            service = service,
            volume = p.volume,
            doorbell = p.doorbell,
            sounds = choices,
            previewing = previewing,
            folderRead = folderRead,
            quietOn = p.quietOn,
            quietFrom = p.quietFrom,
            quietUntil = p.quietUntil,
            status = status,
            lastHeard = lastHeard(service, p.lastHeardMillis, z),
            steps = steps.orEmpty(),
            note = note,
            check = DoorCheck(provider.checkTitle, provider.checkLine, p.capturingAt(now)).takeIf { provider.readsNotifications },
            keep = p.keep,
            shortenTo = shortenTo,
            busy = shorten.busy,
        ),
        DoorSettingsActions(
            onVolume = { v -> change { settings.setVolume(v) } },
            onDoorbell = { choice -> change { settings.setDoorbell(choice) } },
            onPreview = { sound ->
                if (previewing == sound.id) {
                    chime.stopPreview()
                } else {
                    scope.launch { toaster.sayWhyNotPlayed(sound, chime.preview(sound, p.volume)) }
                }
            },
            onPlayChime = {
                scope.launch {
                    val sound = p.doorbellSound(library, showing.showing.value, birthday)
                    if (!chime.play(sound, p.volume)) toaster.show(couldntPlay(sound), urgent = true)
                }
            },
            onQuietHours = { on, from, until -> change { settings.setQuietHours(on, from, until) } },
            onStep = { step -> navigator.openSystemScreen(step.opens, step.cantOpen.orEmpty()) },
            onCapture = { on -> change { settings.setCapture(if (on) clock.nowMillis() + CAPTURE_MS else 0L) } },
            onKeep = { choice ->
                if (choice.days < p.keep.days) {
                    shortenTo = choice
                } else {
                    shortenTo = null
                    if (choice != p.keep) change { settings.setKeep(choice) }
                }
            },
            onKeepAsIs = { shortenTo = null },
            onConfirmShorter = {
                val choice = shortenTo
                if (choice != null) {
                    shorten.run {
                        toaster.save({
                            // Deleting is a fresh PIN's decision even with Settings open, so the pad asks whoever is signed in.
                            access.authorise(DoorPermissions.CLEAR, label = DELETE_OLDER_EVENTS) ?: return@save
                            settings.setKeep(choice)
                            shortenTo = null
                        }, logSave)
                    }
                }
            },
        ),
    )
}
