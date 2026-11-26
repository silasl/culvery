package uk.co.siland.culvery.capability.door.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.co.siland.culvery.capability.door.FOLLOW_THEME_ID
import uk.co.siland.culvery.capability.door.DoorStep
import uk.co.siland.culvery.capability.door.KeepDays
import uk.co.siland.culvery.core.sound.BuiltInSound
import uk.co.siland.culvery.core.sound.Sound
import uk.co.siland.culvery.core.sound.SoundSource
import uk.co.siland.culvery.core.sound.asSound
import uk.co.siland.culvery.core.sound.id
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.CulveryTheme
import uk.co.siland.culvery.core.ui.SeasonalTheme
import uk.co.siland.culvery.core.ui.WithFontScale

/** Settings › Door as Settings shows it: in the page area beside the 320 dp page list, tall enough for the whole page as Display is. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h1200dp-land-hdpi")
class DoorSettingsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val actions = DoorSettingsActions({}, {}, {}, {}, { _, _, _ -> }, {}, {}, {}, {}, {})

    private val sounds = (BuiltInSound.choices - BuiltInSound.HAPPY_BIRTHDAY).map { it.asSound() } +
        Sound("file:Test Honk.wav", "Test Honk", SoundSource.OnTablet(File("Test Honk.wav")), null)

    private val ringSteps = listOf(
        DoorStep("Ring app installed and signed in", "Sign in as a Ring Shared User, and turn off the Ring app’s notification sound.", done = true),
        DoorStep(
            "Allow notification access", "Opens Android’s notification access, where you allow Culvery.", done = true,
            opens = listOf(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")), opensLabel = "open notification access", cantOpen = "Can’t open it.",
        ),
    )

    private val connected = DoorSettingsUi(
        service = "Ring", volume = 1.0f, doorbell = FOLLOW_THEME_ID,
        sounds = sounds,
        quietOn = true, quietFrom = LocalTime.of(21, 0), quietUntil = LocalTime.of(7, 0), status = null,
        lastHeard = "Last heard from Ring: Wednesday 14:02", steps = ringSteps, note = null,
        check = DoorCheck("Check Ring’s notifications", "Writes each notification’s details to the tablet’s log for 30 minutes, so Culvery can learn to read them.", on = false),
        keep = KeepDays.TWO,
    )

    private val reolinkSteps = listOf(
        DoorStep("Home Assistant linked", null, done = true),
        DoorStep("Doorbell found in Home Assistant", null, done = true),
    )

    private val reolink = connected.copy(
        service = "Reolink", lastHeard = "Last heard from Reolink: Thursday 09:58", steps = reolinkSteps, check = null,
    )

    /** The window holds 1280 dp of the page, which is now less than all of it: [toEnd] scrolls to what is below. */
    private fun snap(name: String, dark: Boolean, ui: DoorSettingsUi, seasonal: SeasonalTheme? = null, toEnd: Boolean = false, fontScale: Float = 1f) {
        compose.setContent {
            val scroll = rememberScrollState()
            if (toEnd) LaunchedEffect(Unit) { scroll.scrollTo(scroll.maxValue) }
            CulveryTheme(dark = dark, seasonal = seasonal) {
                Scaled(fontScale) {
                    Box(Modifier.size(960.dp, 1200.dp).background(Culvery.colors.bg)) { InSettingsPane(scroll = scroll) { DoorSettingsScreen(ui, actions) } }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    /** Left alone at 1, so the existing baselines draw as they did. */
    @Composable
    private fun Scaled(fontScale: Float, content: @Composable () -> Unit) = if (fontScale == 1f) content() else WithFontScale(fontScale, content)

    @Test fun doorDark() = snap("settings_door_dark", true, connected)

    @Test fun doorLight() = snap("settings_door_light", false, connected)

    @Test fun doorHalloweenDark() = snap("settings_door_halloween_dark", true, connected.copy(doorbell = BuiltInSound.ORGAN.id), SeasonalTheme.HALLOWEEN)

    @Test fun doorHalloweenLight() = snap("settings_door_halloween_light", false, connected.copy(doorbell = BuiltInSound.ORGAN.id), SeasonalTheme.HALLOWEEN)

    @Test fun doorKeepConfirmDark() = snap("settings_door_keep_confirm_dark", true, connected.copy(keep = KeepDays.THIRTY, shortenTo = KeepDays.TWO), toEnd = true)

    @Test fun doorKeepConfirmLight() = snap("settings_door_keep_confirm_light", false, connected.copy(keep = KeepDays.THIRTY, shortenTo = KeepDays.TWO), toEnd = true)

    @Test
    fun doorStepsDark() = snap(
        "settings_door_steps_dark", true, connected.copy(steps = listOf(ringSteps[0], ringSteps[1].copy(done = false)), lastHeard = "Culvery hasn’t heard from Ring yet."), toEnd = true,
    )

    @Test fun reolinkDark() = snap("settings_door_reolink_dark", true, reolink, toEnd = true)

    @Test fun reolinkLight() = snap("settings_door_reolink_light", false, reolink, toEnd = true)

    @Test fun reolinkFont13Dark() = snap("settings_door_reolink_font13_dark", true, reolink, toEnd = true, fontScale = 1.3f)

    @Test
    fun reolinkUndoneDark() = snap(
        "settings_door_reolink_undone_dark", true,
        reolink.copy(
            steps = listOf(
                reolinkSteps[0],
                DoorStep("Doorbell found in Home Assistant", "Add the Reolink doorbell to Home Assistant with its Reolink integration.", done = false),
            ),
            status = "Culvery can’t find a Reolink doorbell in Home Assistant. Add it there, then check Settings › Door.",
            note = "Rings show without a picture. Turn on the doorbell’s ‘Snapshots fluent’ camera in Home Assistant.",
        ),
        toEnd = true,
    )
}
