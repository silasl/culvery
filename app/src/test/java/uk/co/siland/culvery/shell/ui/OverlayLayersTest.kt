package uk.co.siland.culvery.shell.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.co.siland.culvery.core.plugin.CLOSING_WARNING_MS
import uk.co.siland.culvery.core.plugin.EDIT_HOLD_MS
import uk.co.siland.culvery.core.plugin.OVERLAY_IDLE_MS
import uk.co.siland.culvery.core.plugin.ToastAction
import uk.co.siland.culvery.core.plugin.test.FakeUserActivity
import uk.co.siland.culvery.core.ui.test.assertClickablesHaveRoleAndLabel
import uk.co.siland.culvery.core.ui.CulveryTheme
import uk.co.siland.culvery.core.ui.HhSheet
import uk.co.siland.culvery.core.ui.HhTextField
import uk.co.siland.culvery.core.ui.KeepsToastsAbove
import uk.co.siland.culvery.shell.OverlayState
import uk.co.siland.culvery.shell.ToastMessage

@RunWith(AndroidJUnit4::class)
class OverlayLayersTest {
    @get:Rule val compose = createComposeRule()
    private val overlay = OverlayState()

    private fun showLayer() = compose.setContent { CulveryTheme(dark = true) { OverlayLayer(overlay) } }

    @Test
    fun nothingIsDrawnUntilSomethingIsShown() {
        showLayer()
        compose.onNodeWithTag("overlay_scrim").assertDoesNotExist()
        assertThat(overlay.isShowing).isFalse()
    }

    @Test
    fun tappingTheScrimDismissesTheContent() {
        showLayer()
        compose.runOnIdle { overlay.show { Text("Sheet body") } }
        compose.onNodeWithText("Sheet body").assertExists()
        compose.onNodeWithTag("overlay_scrim").performClick()
        compose.onNodeWithText("Sheet body").assertDoesNotExist()
        assertThat(overlay.isShowing).isFalse()
    }

    @Test
    fun tapsOnTheSheetDoNotDismissIt() {
        showLayer()
        compose.runOnIdle { overlay.show { HhSheet(padding = PaddingValues(0.dp)) { Text("Sheet body") } } }
        compose.onNodeWithText("Sheet body").performClick()
        assertThat(overlay.isShowing).isTrue()
    }

    @Test
    fun showReplacesTheCurrentContentAndDismissHidesIt() {
        showLayer()
        compose.runOnIdle { overlay.show { Text("First") } }
        compose.runOnIdle { overlay.show { Text("Second") } }
        compose.onNodeWithText("First").assertDoesNotExist()
        compose.onNodeWithText("Second").assertExists()
        compose.runOnIdle { overlay.dismiss() }
        compose.onNodeWithText("Second").assertDoesNotExist()
    }

    private val activity = FakeUserActivity()
    private var toast by mutableStateOf<ToastMessage?>(null)

    private fun showToasts() {
        compose.mainClock.autoAdvance = false
        compose.setContent { CulveryTheme(dark = true) { ToastLayer(toast, activity) { id -> if (toast?.id == id) toast = null } } }
    }

    private fun post(message: ToastMessage) {
        toast = message
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun shownAt(millis: Long, text: String): Boolean {
        compose.mainClock.advanceTimeBy(millis)
        compose.mainClock.advanceTimeByFrame()
        return compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun aPlainToastLastsSixSeconds() {
        showToasts()
        post(ToastMessage(1, "Event deleted.", "info"))
        assertThat(shownAt(5_880, "Event deleted.")).isTrue()
        assertThat(shownAt(120, "Event deleted.")).isFalse()
    }

    @Test
    fun anUrgentToastLastsSixSeconds() {
        showToasts()
        post(ToastMessage(1, "Couldn’t save — try again.", "info", urgent = true))
        assertThat(shownAt(5_880, "Couldn’t save — try again.")).isTrue()
        assertThat(shownAt(120, "Couldn’t save — try again.")).isFalse()
    }

    @Test
    fun withTalkBacksLongerTimeAToastStaysForIt() {
        activity.timeouts = { base, hasControls -> if (hasControls) base else 20_000L }
        showToasts()
        post(ToastMessage(1, "Event deleted.", "info"))
        assertThat(shownAt(19_880, "Event deleted.")).isTrue()
        assertThat(shownAt(120, "Event deleted.")).isFalse()
    }

    /** The plain toast that replaces an urgent one lasts its own 6 s and reads politely. */
    @Test
    fun aPlainToastAfterAnUrgentOneKeepsItsOwnTimeAndPoliteness() {
        showToasts()
        post(ToastMessage(1, "Couldn’t save — try again.", "info", urgent = true))
        compose.mainClock.advanceTimeBy(1_000)
        post(ToastMessage(2, "Event added.", "info"))
        compose.onNodeWithTag("toast").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        assertThat(shownAt(5_880, "Event added.")).isTrue()
        assertThat(shownAt(120, "Event added.")).isFalse()
    }

    @Test
    fun theToastSitsAboveTheKeyboard() {
        val keyboard = 320.dp
        compose.setContent {
            CulveryTheme(dark = true) {
                ToastLayer(ToastMessage(1, "Mia can add events for Mia only.", "info"), activity, keyboard = WindowInsets(bottom = keyboard)) {}
            }
        }
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val toast = compose.onNodeWithTag("toast").getUnclippedBoundsInRoot()
        // Hand-off §7: 28 dp above the keyboard, which puts it about 340 dp from the bottom.
        assertThat(toast.bottom.value).isWithin(0.5f).of((screen.bottom - keyboard - 28.dp).value)
    }

    private var foot by mutableStateOf(true)
    private var card by mutableStateOf(false)
    private var footClicks = 0

    private fun showWithFoot() {
        overlay.showFullScreen {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.weight(1f))
                if (foot) KeepsToastsAbove(Modifier.fillMaxWidth().height(100.dp).testTag("foot")) {
                    Box(Modifier.fillMaxSize().testTag("foot_button").clickable { footClicks++ })
                }
                if (card) KeepsToastsAbove(Modifier.fillMaxWidth().height(160.dp).testTag("card")) { Box(Modifier.fillMaxSize()) }
            }
        }
        compose.setContent {
            CulveryTheme(dark = true) {
                ShellLayers(
                    overlay = overlay, toast = toast, onToastHidden = {}, pinShowing = false, pinPad = {},
                    activity = activity, onTouch = activity::touch,
                ) { Text("Home") }
            }
        }
        compose.waitForIdle()
    }

    private fun gapAbove(tag: String): Float =
        compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top.value - compose.onNodeWithTag("toast").getUnclippedBoundsInRoot().bottom.value

    @Test
    fun aToastSitsAboveAFootThatKeepsToastsAbove() {
        toast = ToastMessage(1, "Added Piano.", "info", action = ToastAction("Undo") {})
        showWithFoot()
        assertThat(gapAbove("foot")).isAtLeast(11.5f)
        assertThat(gapAbove("foot")).isAtMost(12.5f)
        compose.onNodeWithTag("foot_button").performClick()
        assertThat(footClicks).isEqualTo(1)
    }

    @Test
    fun whenTheFootGoesTheToastReturnsToItsPlace() {
        toast = ToastMessage(1, "Added Piano.", "info")
        showWithFoot()
        foot = false
        compose.waitForIdle()
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        assertThat(compose.onNodeWithTag("toast").getUnclippedBoundsInRoot().bottom.value).isWithin(0.5f).of((screen.bottom - 28.dp).value)
    }

    @Test
    fun aFootReplacedByItsCardKeepsTheToastAbove() {
        toast = ToastMessage(1, "Added Piano.", "info")
        showWithFoot()
        compose.runOnIdle { foot = false; card = true }
        compose.waitForIdle()
        assertThat(gapAbove("card")).isAtLeast(11.5f)
        assertThat(gapAbove("card")).isAtMost(12.5f)
        compose.runOnIdle { card = false; foot = true }
        compose.waitForIdle()
        assertThat(gapAbove("foot")).isAtLeast(11.5f)
    }

    @Test
    fun theScrimIsSilent() {
        showLayer()
        compose.runOnIdle { overlay.show { Text("Sheet body") } }
        compose.onNodeWithTag("overlay_scrim").assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
    }

    @Test
    fun theToastLayerSpeaksAnUrgentToastAssertively() {
        compose.setContent { CulveryTheme(dark = true) { ToastLayer(ToastMessage(1, "Couldn’t save — try again.", "info", urgent = true), activity) {} } }
        compose.onNodeWithTag("toast").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
    }

    @Test
    fun aSheetIsUnchanged() {
        showLayer()
        compose.runOnIdle { overlay.show { HhSheet(padding = PaddingValues(0.dp), modifier = Modifier.testTag("sheet")) { Text("Sheet body") } } }
        compose.onNodeWithTag("overlay_scrim").assertExists()
        assertThat(overlay.fullScreen).isFalse()
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        assertThat(compose.onNodeWithTag("sheet").getUnclippedBoundsInRoot().right.value).isWithin(0.5f).of(screen.right.value)
        compose.assertClickablesHaveRoleAndLabel()
    }

    @Test
    fun aFullScreenOverlayCoversTheRailAndHasNoScrim() {
        showLayer()
        compose.runOnIdle { overlay.showFullScreen { Box(Modifier.fillMaxSize().testTag("editor").pointerInput(Unit) { detectTapGestures {} }) } }
        compose.onNodeWithTag("overlay_scrim").assertDoesNotExist()
        val bounds = compose.onNodeWithTag("editor").getUnclippedBoundsInRoot()
        assertThat(bounds.left.value).isEqualTo(0f)
        assertThat(bounds.top.value).isEqualTo(0f)
        assertThat((bounds.right - bounds.left).value).isWithin(0.5f).of(1280f)
        assertThat((bounds.bottom - bounds.top).value).isWithin(0.5f).of(800f)
        compose.onRoot().performTouchInput { click(Offset(10.dp.toPx(), 400.dp.toPx())) }
        assertThat(overlay.isShowing).isTrue()
        compose.assertClickablesHaveRoleAndLabel()
    }

    @Test
    fun showAndDismissResetTheFullScreenMark() {
        overlay.showFullScreen { Text("Editor") }
        assertThat(overlay.fullScreen).isTrue()
        overlay.show { Text("Sheet") }
        assertThat(overlay.fullScreen).isFalse()
        overlay.showFullScreen { Text("Editor") }
        overlay.dismiss()
        assertThat(overlay.fullScreen).isFalse()
    }

    @Test
    fun thePinPadCoversTheWholeScreenOverAFullScreenOverlay() {
        assertThat(pinOverSheet(overlay)).isFalse()
        overlay.show { Text("Sheet") }
        assertThat(pinOverSheet(overlay)).isTrue()
        overlay.showFullScreen { Text("Editor") }
        assertThat(pinOverSheet(overlay)).isFalse()
    }

    private fun showShell() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CulveryTheme(dark = true) {
                ShellLayers(
                    overlay = overlay, toast = null, onToastHidden = {}, pinShowing = false, pinPad = {},
                    activity = activity, onTouch = activity::touch, nowMillis = { compose.mainClock.currentTime },
                ) { Text("Home") }
            }
        }
    }

    private fun settle() {
        repeat(2) {
            compose.runOnIdle { Snapshot.sendApplyNotifications() }
            compose.mainClock.advanceTimeByFrame()
        }
    }

    private fun after(millis: Long) {
        compose.mainClock.advanceTimeBy(millis)
        compose.mainClock.advanceTimeByFrame()
    }

    // One frame of the test clock, as advanceTimeByFrame steps it.
    private val FRAME_MS get() = 16L

    private fun showEditor(edited: Boolean): Long {
        val at = compose.mainClock.currentTime
        compose.runOnIdle {
            overlay.showFullScreen { Box(Modifier.fillMaxSize().testTag("editor")) }
            if (edited) overlay.markEdited(true)
        }
        settle()
        return at
    }

    /** Runs the clock to [millis] after [from], then draws a frame. */
    private fun until(from: Long, millis: Long) {
        compose.mainClock.advanceTimeBy(from + millis - compose.mainClock.currentTime)
        compose.mainClock.advanceTimeByFrame()
    }

    private fun open(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** pin: the idle close is the sheet's, unchanged. */
    @Test
    fun aFullScreenOverlayStillClosesWhenIdle() {
        showShell()
        val shownAt = showEditor(edited = false)
        until(shownAt, OVERLAY_IDLE_MS - FRAME_MS)
        assertThat(open("editor")).isTrue()
        until(shownAt, OVERLAY_IDLE_MS + FRAME_MS)
        assertThat(open("editor")).isFalse()
    }

    /** Fails if a kept-open overlay closes while it is kept, or doesn't start its idle wait once let go. */
    @Test
    fun aKeptOpenOverlayWaitsThenClosesOnceLetGo() {
        showShell()
        val shownAt = showEditor(edited = false)
        compose.runOnIdle { overlay.keepOpen(true) }
        settle()
        until(shownAt, OVERLAY_IDLE_MS + 1_000)
        assertThat(open("editor")).isTrue()

        val letGoAt = compose.mainClock.currentTime
        compose.runOnIdle { overlay.keepOpen(false) }
        settle()
        until(letGoAt, OVERLAY_IDLE_MS - FRAME_MS)
        assertThat(open("editor")).isTrue()
        until(letGoAt, OVERLAY_IDLE_MS + FRAME_MS)
        assertThat(open("editor")).isFalse()
    }

    /** Fails if the keep-open mark outlives the overlay it was set for. */
    @Test
    fun theNextOverlayClosesWhenIdle() {
        showShell()
        showEditor(edited = false)
        compose.runOnIdle {
            overlay.keepOpen(true)
            overlay.dismiss()
        }
        settle()
        val shownAt = showEditor(edited = false)
        until(shownAt, OVERLAY_IDLE_MS - FRAME_MS)
        assertThat(open("editor")).isTrue()
        until(shownAt, OVERLAY_IDLE_MS + FRAME_MS)
        assertThat(open("editor")).isFalse()
    }

    /** pin: the edited hold and its warning are the sheet's, unchanged. */
    @Test
    fun anEditedFullScreenOverlayWarnsAt580SecondsAndClosesAt600() {
        showShell()
        val shownAt = showEditor(edited = true)
        until(shownAt, EDIT_HOLD_MS - CLOSING_WARNING_MS - FRAME_MS)
        assertThat(open("sheet_warning")).isFalse()
        until(shownAt, EDIT_HOLD_MS - CLOSING_WARNING_MS + FRAME_MS)
        assertThat(open("sheet_warning")).isTrue()
        until(shownAt, EDIT_HOLD_MS - FRAME_MS)
        assertThat(open("editor")).isTrue()
        until(shownAt, EDIT_HOLD_MS + FRAME_MS)
        assertThat(open("editor")).isFalse()
    }

    @Test
    fun aToastActionsOwnTimeIsKept() {
        showToasts()
        post(ToastMessage(1, "Ticked Milk", "info", action = ToastAction("Undo", showMillis = 6_000) {}))
        assertThat(shownAt(5_984, "Ticked Milk")).isTrue()
        assertThat(shownAt(32, "Ticked Milk")).isFalse()
    }

    /** Regression guard: an action toast that names no time of its own still lasts eight seconds. */
    @Test
    fun anotherActionToastStillLastsEightSeconds() {
        showToasts()
        post(ToastMessage(1, "Added Piano.", "info", action = ToastAction("Undo") {}))
        assertThat(shownAt(7_984, "Added Piano.")).isTrue()
        assertThat(shownAt(32, "Added Piano.")).isFalse()
    }

    @Test
    fun aToastWithAnActionStaysEightSeconds() {
        showToasts()
        post(ToastMessage(1, "Added Piano.", "info", action = ToastAction("Undo") {}))
        assertThat(shownAt(7_984, "Added Piano.")).isTrue()
        assertThat(shownAt(32, "Added Piano.")).isFalse()
        // Whatever its length: 40 words would read for 10 s as a plain toast.
        val long = List(40) { "word" }.joinToString(" ")
        post(ToastMessage(2, long, "info", action = ToastAction("Undo") {}))
        assertThat(shownAt(7_984, long)).isTrue()
        assertThat(shownAt(32, long)).isFalse()
    }

    @Test
    fun anUrgentToastWithAnActionSpeaksAssertivelyAndKeepsItsButton() {
        showToasts()
        post(ToastMessage(1, "Couldn’t undo.", "info", urgent = true, action = ToastAction("Undo") {}))
        compose.onNodeWithText("Couldn’t undo.").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
        compose.onNodeWithTag("toast_action").assertTextEquals("Undo")
        assertThat(shownAt(7_984, "Couldn’t undo.")).isTrue()
        assertThat(shownAt(32, "Couldn’t undo.")).isFalse()
    }

    @Test
    fun tappingTheActionRunsItAndHidesTheToast() {
        showToasts()
        var undone = 0
        post(ToastMessage(1, "Added Piano.", "info", action = ToastAction("Undo") { undone++ }))
        compose.onNodeWithTag("toast_action")
            .assertTextEquals("Undo")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsEqualTo(48.dp)
            .performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        assertThat(undone).isEqualTo(1)
        compose.onNodeWithTag("toast").assertDoesNotExist()
        compose.assertClickablesHaveRoleAndLabel()
    }

    /** Fails if typing into a field, on the shell or in a sheet, doesn't count as a touch, or a field's text set in code does. */
    @Test
    fun typingCountsAsATouchAndTextSetInCodeDoesNot() {
        var box by mutableStateOf("")
        var note by mutableStateOf("")
        compose.setContent {
            CulveryTheme(dark = true) {
                ShellLayers(
                    overlay = overlay, toast = null, onToastHidden = {}, pinShowing = false, pinPad = {},
                    activity = activity, onTouch = activity::touch,
                ) { HhTextField(box, { box = it }, "Add", "Add", "box") }
            }
        }
        compose.onNodeWithTag("box").performTextInput("Milk")
        compose.waitForIdle()
        val afterTyping = activity.touches.value
        assertThat(afterTyping).isGreaterThan(0L)

        compose.runOnIdle { box = "" }
        compose.waitForIdle()
        assertThat(activity.touches.value).isEqualTo(afterTyping)

        compose.runOnIdle { overlay.show { HhTextField(note, { note = it }, "Note", "Note", "note") } }
        compose.onNodeWithTag("note").performTextInput("Bread")
        compose.waitForIdle()
        assertThat(activity.touches.value).isGreaterThan(afterTyping)
        assertThat(note).isEqualTo("Bread")
    }
}
