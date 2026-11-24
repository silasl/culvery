package uk.co.siland.culvery.capability.shopping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.height
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import uk.co.siland.culvery.capability.shopping.QUEUE_MAX
import uk.co.siland.culvery.capability.shopping.QueuedKind
import uk.co.siland.culvery.capability.shopping.ShoppingHealth
import uk.co.siland.culvery.capability.shopping.ShoppingItem
import uk.co.siland.culvery.capability.shopping.recipes.PageFailure
import uk.co.siland.culvery.capability.shopping.recipes.RecipeDetail
import uk.co.siland.culvery.capability.shopping.recipes.RecipeLine
import uk.co.siland.culvery.capability.shopping.recipes.RecipeRow
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStatus
import uk.co.siland.culvery.capability.shopping.recipes.RecipesState
import uk.co.siland.culvery.core.access.CorePermissions
import uk.co.siland.culvery.core.plugin.LocalOverlayHost
import uk.co.siland.culvery.core.plugin.LocalShellNavigator
import uk.co.siland.culvery.core.plugin.test.RecordingNavigator
import uk.co.siland.culvery.core.plugin.test.TestOverlay
import uk.co.siland.culvery.core.plugin.textKey
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.CulveryTheme
import uk.co.siland.culvery.core.ui.WithFontScale
import uk.co.siland.culvery.core.ui.test.AfterTheScreen
import uk.co.siland.culvery.core.ui.test.TouchModeRule
import uk.co.siland.culvery.core.ui.test.assertClickablesHaveRoleAndLabel
import uk.co.siland.culvery.core.ui.test.waitFor

private const val SERVICE = "the sample list"
private const val CHILLI = "https://example.com/chilli\nServes 4\n\nBeef mince (500g)\nOnions (2)\n\nCupboard:\nOlive oil (1 tbsp)"

/** 24 §5.6, §5.8: the Recipes button, the list and a recipe's screen, over the real shopping classes. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipesTest {
    @get:Rule(order = 0) val touchMode = TouchModeRule()
    @get:Rule(order = 1) val closing = AfterTheScreen { rigs.forEach { it.close() } }
    @get:Rule(order = 2) val compose = createComposeRule()
    private val rigs = mutableListOf<UiRig>()

    private fun rig(readsRecipes: Boolean = true) = UiRig(readsRecipes).also { rigs += it }

    private fun show(rig: UiRig, fontScale: Float = 1f) = showAny(fontScale) { rig }

    private fun showAny(fontScale: Float = 1f, rig: () -> UiRig) = compose.setContent {
        CulveryTheme(dark = true) {
            CompositionLocalProvider(LocalShellNavigator provides RecordingNavigator(), LocalOverlayHost provides TestOverlay()) {
                WithFontScale(fontScale) {
                    Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT).background(Culvery.colors.bg)) {
                        val current = rig()
                        key(current) { current.Host() }
                    }
                }
            }
        }
    }

    private fun exists(tag: String) = compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    private fun waitForTag(tag: String) = compose.waitFor { exists(tag) }

    /** A recipe on the phone's Recipes list, taken into the tablet's copy. */
    private fun UiRig.recipe(title: String, note: String) = runBlocking {
        provider.recipeFromAPhone(title, note)
        intake.check()
    }

    private fun UiRig.onTheList(vararg texts: String) = runBlocking {
        store.saveRead(texts.mapIndexed { i, text -> ShoppingItem("g$i", text, Instant.EPOCH) }, ShoppingHealth.OK, clock.nowMillis())
    }

    private fun openList() {
        waitForTag("shopping_recipes")
        compose.onNodeWithTag("shopping_recipes").performClick()
        waitForTag("recipes_list")
    }

    private fun openRecipe(index: Int = 0) {
        openList()
        waitForTag("recipe_row_$index")
        compose.onNodeWithTag("recipe_row_$index").performClick()
        waitForTag("recipe_screen")
    }

    private fun toggle(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.ToggleableState]

    private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.first()
    }

    @Test
    fun theButtonShowsOnlyWithARecipeSource() {
        val without = rig(readsRecipes = false)
        val with = rig()
        var shown by mutableStateOf(without)
        showAny { shown }
        waitForTag("shopping_field")
        assertThat(exists("shopping_recipes")).isFalse()

        shown = with
        waitForTag("shopping_recipes")
        compose.onNodeWithTag("shopping_recipes").assertTextEquals("Recipes")
        compose.assertClickablesHaveRoleAndLabel()
    }

    @Test
    fun theButtonOpensTheListAndCloseReturns() {
        val rig = rig()
        show(rig)
        openList()
        // Opening the list reads the Recipes list at once.
        compose.waitFor { "recipes" in rig.provider.calls }
        compose.onNodeWithTag("recipes_empty").assertTextEquals("No recipes yet. Add one from your phone: put a recipe’s link in the Recipes list in $SERVICE.")
        compose.assertClickablesHaveRoleAndLabel()

        compose.onNodeWithTag("recipes_close").performClick()
        waitForTag("shopping_field")
        assertThat(exists("recipes_list")).isFalse()
    }

    @Test
    fun closeOnARecipeReturnsToTheList() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()

        compose.onNodeWithTag("recipe_close").performClick()
        waitForTag("recipes_list")
        assertThat(exists("recipe_screen")).isFalse()
        assertThat(exists("shopping_field")).isFalse()
        assertThat(rig.toasts.messages).isEmpty()
    }

    @Test
    fun anAddThatEndsAfterCloseLeavesTheNextRecipeShowing() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        rig.recipe("Bean stew", "Beans (2 tins)")
        show(rig)
        openRecipe(0)
        // The add waits at the lock while its screen is closed and another recipe opened.
        val held = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        rig.scope.launch { rig.lock.withLock { held.complete(Unit); release.await() } }
        runBlocking { held.await() }
        compose.onNodeWithTag("recipe_add").performClick()
        compose.onNodeWithTag("recipe_close").performClick()
        waitForTag("recipe_row_1")
        compose.onNodeWithTag("recipe_row_1").performClick()
        waitForTag("recipe_screen")

        release.complete(Unit)
        compose.waitFor { rig.toasts.messages.isNotEmpty() }
        compose.waitForIdle()

        assertThat(exists("recipe_screen")).isTrue()
        assertThat(exists("shopping_field")).isFalse()
    }

    @Test
    fun toBuyStartsTickedAndCupboardUnticked() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()
        compose.onNodeWithTag("recipe_title").assertTextEquals("Chilli")
        compose.onNodeWithTag("recipe_serves").assertTextEquals("Serves 4")
        assertThat(toggle("recipe_buy_0")).isEqualTo(ToggleableState.On)
        assertThat(toggle("recipe_buy_1")).isEqualTo(ToggleableState.On)
        assertThat(toggle("recipe_cupboard_0")).isEqualTo(ToggleableState.Off)
        compose.onNodeWithTag("recipe_buy_0")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "ticked"))
            .assertTextEquals("Beef mince", "500g")
        compose.onNodeWithTag("recipe_cupboard_0").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "not ticked"))
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 2 to the list")
        compose.assertClickablesHaveRoleAndLabel()
    }

    @Test
    fun aTapFlipsARowAndTheCount() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()
        compose.onNodeWithTag("recipe_buy_0").performClick()
        assertThat(toggle("recipe_buy_0")).isEqualTo(ToggleableState.Off)
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 1 to the list")
        compose.onNodeWithTag("recipe_cupboard_0").performClick()
        assertThat(toggle("recipe_cupboard_0")).isEqualTo(ToggleableState.On)
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 2 to the list")
    }

    @Test
    fun addIsDisabledAtNothing() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()
        compose.onNodeWithTag("recipe_buy_0").performClick()
        compose.onNodeWithTag("recipe_buy_1").performClick()
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 0 to the list").assertIsNotEnabled()
        compose.onNodeWithTag("recipe_add").performClick()
        assertThat(rig.queuedAdds()).isEmpty()
    }

    @Test
    fun anOnListRowCantBeTicked() {
        val rig = rig()
        rig.onTheList("onions")
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()
        compose.onNodeWithTag("recipe_buy_1")
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "On the list"))
        assertThat(toggle("recipe_buy_1")).isEqualTo(ToggleableState.Off)
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 1 to the list")
        compose.onNodeWithTag("recipe_buy_1").performClick()
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 1 to the list")
        compose.assertClickablesHaveRoleAndLabel()
    }

    @Test
    fun addPutsTheNamesOnTheListAndCloses() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()
        compose.onNodeWithTag("recipe_cupboard_0").performClick()
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 3 to the list").assertIsEnabled().performClick()

        waitForTag("shopping_field")
        compose.waitFor { rig.view.state.value?.items?.size == 3 }
        assertThat(rig.view.state.value!!.items.map { it.text }).containsExactly("Beef mince", "Onions", "Olive oil").inOrder()
        assertThat(rig.toasts.messages).containsExactly("Added 3 from Chilli.")
        assertThat(runBlocking { rig.store.learned.first() }).isEmpty()
    }

    @Test
    fun addClosesOnceOnADoubleTap() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()
        // The first add is held at the lock while Add is tapped again, so a second one really could be in flight beside it.
        val held = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        rig.scope.launch { rig.lock.withLock { held.complete(Unit); release.await() } }
        runBlocking { held.await() }
        compose.onNodeWithTag("recipe_add").performClick()
        compose.onNodeWithTag("recipe_add").performClick()
        release.complete(Unit)
        // Adds take the lock in turn, so an empty one returns after the taps' adds have.
        runBlocking { rig.actions.add(" ") }

        waitForTag("shopping_field")
        assertThat(rig.queuedAdds()).containsExactly("Onions", "Beef mince").inOrder()
        compose.waitFor { rig.toasts.messages.isNotEmpty() }
        assertThat(rig.toasts.messages).containsExactly("Added 2 from Chilli.")
    }

    @Test
    fun anUnreadableRecipeOffersTryAgainAndNoAdd() {
        val rig = rig()
        rig.recipe("Fish pie", "https://example.com/fish-pie")
        val task = runBlocking { rig.recipes.recipesNow().single() }
        runBlocking { rig.recipes.failed(task.id, PageFailure.NO_RECIPE, task.changedAt.toEpochMilli(), rig.clock.nowMillis()) }
        show(rig)
        openRecipe()
        compose.waitFor { exists("recipe_try_again") }
        compose.onNodeWithTag("recipe_problem")
            .assertTextEquals("Couldn’t read this page. Add the ingredients to its note in the Recipes list in $SERVICE.")
        assertThat(exists("recipe_add")).isFalse()
        assertThat(exists("recipe_buy_0")).isFalse()
        compose.assertClickablesHaveRoleAndLabel()

        compose.onNodeWithTag("recipe_try_again").performClick()
        compose.waitFor { rig.reader.reads == 1 }
    }

    @Test
    fun aFullQueueKeepsTheScreenAndSaysSo() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        runBlocking { rig.store.inTransaction { repeat(QUEUE_MAX) { rig.store.enqueue(QueuedKind.ADD, "k$it", null, "Item $it", 0) } } }
        show(rig)
        openRecipe()
        compose.onNodeWithTag("recipe_add").performClick()

        compose.waitFor { rig.toasts.messages.isNotEmpty() }
        assertThat(rig.toasts.messages).containsExactly("The list can’t take any more until it reaches $SERVICE.")
        compose.onNodeWithTag("recipe_screen").assertExists()
        compose.onNodeWithTag("recipe_add").assertIsEnabled()
        assertThat(rig.queuedAdds()).hasSize(QUEUE_MAX)
    }

    @Test
    fun makingANewRecipesListAsksForAPinAndClearsTheLine() {
        val rig = rig()
        rig.provider.recipesGone = true
        show(rig)
        openList()
        waitForTag("recipes_gone")
        compose.onNodeWithTag("recipes_gone").assertTextEquals("The Recipes list was deleted in $SERVICE.")
        compose.assertClickablesHaveRoleAndLabel()

        compose.onNodeWithTag("recipes_make_list").assertTextEquals("Make a new Recipes list").performClick()

        compose.waitFor { !exists("recipes_gone") }
        assertThat(rig.access.asked).containsExactly(listOf(CorePermissions.CONNECTIONS_MANAGE))
        assertThat(rig.provider.calls).contains("remakeRecipes")
        assertThat(exists("recipes_make_list")).isFalse()
    }

    @Test
    fun anUncheckedRecipesScreenSaysSoUntilMarkedAsChecked() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        runBlocking { rig.recipes.markUnchecked(rig.recipes.recipesNow().single().id, "https://example.com/chilli") }
        show(rig)
        openRecipe()
        waitForTag("recipe_not_checked")
        compose.onNodeWithTag("recipe_not_checked")
            .assertTextEquals("Read from the page’s text, so it may be wrong. Check it against the recipe; change it in $SERVICE if it’s wrong.")
        compose.onNodeWithTag("recipe_mark_checked").assertTextEquals("Mark as checked")
        compose.assertClickablesHaveRoleAndLabel()

        compose.onNodeWithTag("recipe_mark_checked").performClick()

        compose.waitFor { !exists("recipe_not_checked") }
        assertThat(exists("recipe_mark_checked")).isFalse()
        compose.waitFor { rig.toasts.messages.isNotEmpty() }
        assertThat(rig.toasts.messages).containsExactly("Marked as checked")
        assertThat(runBlocking { rig.recipes.unchecked.first() }).isEmpty()
        compose.onNodeWithTag("recipe_screen").assertExists()
    }

    @Test
    fun aCheckedRecipesScreenHasNoNotCheckedLine() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        show(rig)
        openRecipe()

        assertThat(exists("recipe_not_checked")).isFalse()
        assertThat(exists("recipe_mark_checked")).isFalse()
    }

    @Test
    fun anUncheckedCardReadsNameThenNotChecked() {
        var mute = Color.Unspecified
        val rows = listOf(
            card("r1", "Tomato gnocchi bake", serves = "Serves 4", toBuy = 4, site = "example.com", unchecked = true),
            card("r2", "Toast", RecipeStatus.EMPTY, unchecked = true),
            card("r3", "Fish pie", RecipeStatus.UNREADABLE, unchecked = true),
        )
        compose.setContent {
            CulveryTheme(dark = true) {
                mute = Culvery.colors.mute
                Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT)) { RecipesList(RecipesState(rows, listGone = false), SERVICE, {}, {}, {}) }
            }
        }

        compose.onNodeWithTag("recipe_row_0").assertTextEquals("Tomato gnocchi bake", "Not checked · 4 to buy")
        compose.onNodeWithTag("recipe_row_1").assertTextEquals("Toast", "Not checked")
        compose.onNodeWithTag("recipe_row_2").assertTextEquals("Fish pie", "Couldn’t read")
        val input = textLayout(compose.onNode(hasText("Not checked · 4 to buy"), useUnmergedTree = true)).layoutInput
        assertThat(input.style.color).isEqualTo(mute)
        assertThat(input.maxLines).isEqualTo(2)
    }

    @Test
    fun anUncheckedCardsDetailsWrapRatherThanCutAtFontScale13() {
        // Enough cards for three columns, as the recipe_cards baseline has.
        val rows = listOf(
            card("r1", "Easy chilli con carne", serves = "Serves 6", toBuy = 9, site = "example.com"),
            card("r2", "Tomato gnocchi bake", serves = "Serves 4", toBuy = 4, site = "example.com", unchecked = true),
        ) + (3..10).map { card("r$it", "Dish $it", serves = "Serves 2", toBuy = 1, site = "example.com") }
        compose.setContent {
            CulveryTheme(dark = true) {
                WithFontScale(1.3f) {
                    Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT)) { RecipesList(RecipesState(rows, listGone = false), SERVICE, {}, {}, {}) }
                }
            }
        }

        val unchecked = textLayout(compose.onNode(hasText("Not checked · 4 to buy"), useUnmergedTree = true))
        // An ellipsis fits its box, so overflow alone can't show a cut.
        assertThat((0 until unchecked.lineCount).none { unchecked.isLineEllipsized(it) }).isTrue()
        assertThat(unchecked.hasVisualOverflow).isFalse()
        assertThat(unchecked.layoutInput.maxLines).isEqualTo(2)
        assertThat(textLayout(compose.onNode(hasText("Serves 6 · 9 to buy"), useUnmergedTree = true)).layoutInput.maxLines).isEqualTo(1)
    }

    private fun card(
        id: String, title: String, status: RecipeStatus = RecipeStatus.READY, serves: String? = null, toBuy: Int = 0, site: String? = null,
        photo: File? = null, unchecked: Boolean = false,
    ) = RecipeRow(id, title, status, serves, toBuy, site, photo, unchecked, stillToBuy = null)

    private fun showRows(rows: List<RecipeRow>, fontScale: Float = 1f) {
        compose.setContent {
            CulveryTheme(dark = true) {
                WithFontScale(fontScale) {
                    Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT)) { RecipesList(RecipesState(rows, listGone = false), SERVICE, {}, {}, {}) }
                }
            }
        }
    }

    private fun unmerged(tag: String) = compose.onNode(hasTestTag(tag), useUnmergedTree = true)

    @Test
    fun aCookingCardShowsItsTagAndCountAndNoSite() {
        showRows(listOf(card("r1", "Bean stew", serves = "Serves 4", toBuy = 5, site = "example.com").copy(stillToBuy = 3)))

        unmerged("recipe_cooking_0").assertTextEquals("Cooking")
        unmerged("recipe_state_0").assertTextEquals("3 still to buy")
        compose.onNodeWithTag("recipe_row_0").assertTextEquals("Cooking", "Bean stew", "3 still to buy")
        assertThat(compose.onAllNodes(hasText("example.com"), useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()
    }

    @Test
    fun aReadyCookingCardSaysReadyToCook() {
        var accent = Color.Unspecified
        val rows = listOf(card("r1", "Bean stew").copy(stillToBuy = 0), card("r2", "Fish pie", unchecked = true).copy(stillToBuy = 0))
        compose.setContent {
            CulveryTheme(dark = true) {
                accent = Culvery.colors.accent
                Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT)) { RecipesList(RecipesState(rows, listGone = false), SERVICE, {}, {}, {}) }
            }
        }

        unmerged("recipe_state_0").assertTextEquals("Ready to cook")
        assertThat(textLayout(unmerged("recipe_state_0")).layoutInput.style.color).isEqualTo(accent)
        unmerged("recipe_state_1").assertTextEquals("Not checked · Ready to cook")
    }

    @Test
    fun aCardNotCookingHasNoTag() {
        showRows(listOf(card("r1", "Bean stew", serves = "Serves 4", toBuy = 2, site = "example.com")))

        assertThat(exists("recipe_cooking_0")).isFalse()
        assertThat(compose.onAllNodes(hasTestTag("recipe_state_0"), useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()
        compose.onNodeWithTag("recipe_row_0").assertTextEquals("Bean stew", "Serves 4 · 2 to buy")
    }

    @Test
    fun aCookingTagKeepsItsCardWholeAtFontScale13WithATwoLineName() {
        showRows(listOf(card("r1", "One pot spiced chickpea, sweet potato and spinach stew with coconut and lime").copy(stillToBuy = 12)), fontScale = 1.3f)

        val card = compose.onNodeWithTag("recipe_row_0").getUnclippedBoundsInRoot()
        val tag = unmerged("recipe_cooking_0").getUnclippedBoundsInRoot()
        val state = unmerged("recipe_state_0").getUnclippedBoundsInRoot()
        assertThat(tag.top).isAtLeast(card.top)
        assertThat(state.bottom).isAtMost(card.bottom)
        val stateText = textLayout(unmerged("recipe_state_0"))
        assertThat(stateText.lineCount).isEqualTo(1)
        assertThat(stateText.isLineEllipsized(0)).isFalse()
    }

    private fun screen(cooking: Boolean) {
        val detail = RecipeDetail(
            "r1", "Chilli", null, null, RecipeStatus.READY, toBuy = listOf(RecipeLine("Onions", "2", false, textKey("Onions"))),
            cupboard = emptyList(), unchecked = false, cooking = cooking,
        )
        compose.setContent {
            CulveryTheme(dark = true) {
                Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT)) {
                    RecipeScreen(detail, SERVICE, emptySet(), onFlip = {}, adding = false, onAdd = {}, onTryAgain = {}, onMarkChecked = {}, onCooked = {}, onClose = {})
                }
            }
        }
    }

    @Test
    fun cookedShowsOnlyWhileCooking() {
        screen(cooking = true)
        compose.onNodeWithTag("recipe_cooked").assertTextEquals("Cooked")
    }

    @Test
    fun cookedIsAbsentWhenNotCooking() {
        screen(cooking = false)
        assertThat(exists("recipe_cooked")).isFalse()
    }

    @Test
    fun tappingCookedTakesItOffAndUndoPutsItBack() {
        val rig = rig()
        rig.recipe("Chilli", CHILLI)
        val id = runBlocking { rig.recipes.recipesNow().single().id }
        runBlocking { rig.recipesView.cook(id, setOf(textKey("Onions"))) }
        show(rig)
        openRecipe()
        waitForTag("recipe_cooked")

        compose.onNodeWithTag("recipe_cooked").performClick()

        compose.waitFor { runBlocking { rig.recipes.cooking.first() }.isEmpty() }
        compose.waitFor { rig.toasts.messages.isNotEmpty() }
        assertThat(rig.toasts.messages).containsExactly("Taken off Cooking")
        assertThat(exists("recipe_screen")).isTrue()
        compose.waitFor { !exists("recipe_cooked") }

        rig.toasts.actions.single()!!.also { assertThat(it.label).isEqualTo("Undo") }.onClick()
        compose.waitFor { runBlocking { rig.recipes.cooking.first() }.size == 1 }
        compose.waitFor { exists("recipe_cooked") }
    }

    @Test
    fun addJoinsWithTheTickedLinesAndTheOnesAlreadyOnTheList() {
        val rig = rig()
        rig.onTheList("onions")
        rig.recipe("Stew", "https://example.com/stew\n\nBeef mince (500g)\nOnions (2)\nCarrots (3)")
        show(rig)
        openRecipe()
        // Beef mince is left off; Onions is on the list already; Carrots is ticked.
        compose.onNodeWithTag("recipe_buy_0").performClick()
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 1 to the list").performClick()

        waitForTag("shopping_field")
        compose.waitFor { runBlocking { rig.recipes.cooking.first() }.isNotEmpty() }
        assertThat(runBlocking { rig.recipes.cooking.first() }.single().needs).containsExactly(textKey("Carrots"), textKey("Onions"))
    }

    private fun showList(rows: List<RecipeRow>, onOpen: (RecipeRow) -> Unit = {}, source: RecipePhotoSource = RecipePhotoSource { null }) {
        compose.setContent {
            CulveryTheme(dark = true) {
                CompositionLocalProvider(LocalRecipePhotoSource provides source) {
                    Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT)) { RecipesList(RecipesState(rows, listGone = false), SERVICE, onOpen, {}, {}) }
                }
            }
        }
    }

    @Test
    fun aCardOpensItsRecipe() {
        val opened = mutableListOf<String>()
        showList(listOf(card("r1", "Fish pie"), card("r2", "Flapjack")), onOpen = { opened += it.id })

        compose.onNodeWithTag("recipe_row_1").performClick()

        assertThat(opened).containsExactly("r2")
    }

    @Test
    fun aMissingFileDrawsTheBowl() {
        val source = RecipePhotoSource { file -> if (file.name == "gone") null else ImageBitmap(8, 8) }
        showList(listOf(card("r1", "Fish pie", photo = File("gone")), card("r2", "Flapjack", photo = File("here"))), source = source)

        // The card merges its parts into one node, so the picture is found in the unmerged tree.
        fun drawn(index: Int) = compose.onAllNodes(hasTestTag("recipe_photo_$index"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        compose.waitFor { drawn(1) }
        assertThat(drawn(0)).isFalse()
        compose.onNodeWithTag("recipe_row_0").assertTextEquals("Fish pie")
    }

    @Test
    fun aPhotoCardIsAsTallAsABowlCard() {
        showList(listOf(card("r1", "Fish pie", photo = File("here")), card("r2", "Flapjack")), source = { ImageBitmap(640, 480) })
        compose.waitFor { compose.onAllNodes(hasTestTag("recipe_photo_0"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

        val photo = compose.onNodeWithTag("recipe_row_0").getUnclippedBoundsInRoot().height
        val bowl = compose.onNodeWithTag("recipe_row_1").getUnclippedBoundsInRoot().height
        assertThat(photo).isEqualTo(bowl)
        assertThat(photo.value).isWithin(0.01f).of(ShoppingDimens.recipeCardHeight.value)
    }

    @Test
    fun talkBackReadsNameThenDetails() {
        showList(listOf(card("r1", "Bean stew", serves = "Serves 4", toBuy = 2, site = "example.com"), card("r2", "Lentil soup", site = "example.com")))

        compose.onNodeWithTag("recipe_row_0").assertTextEquals("Bean stew", "Serves 4 · 2 to buy")
        compose.onNodeWithTag("recipe_row_1").assertTextEquals("Lentil soup")
        compose.onNodeWithTag("recipe_row_0").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
    }

    @Test
    fun anUnreadableCardReadsCouldntRead() {
        var danger = Color.Unspecified
        val rows = listOf(card("r1", "Fish pie", RecipeStatus.UNREADABLE, site = "example.com"), card("r2", "Flapjack", RecipeStatus.CANT_REACH, site = "example.com"))
        compose.setContent {
            CulveryTheme(dark = true) {
                danger = Culvery.colors.danger
                Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT)) { RecipesList(RecipesState(rows, listGone = false), SERVICE, {}, {}, {}) }
            }
        }

        // TalkBack reads the name, then the words; the mark and the site add nothing.
        compose.onNodeWithTag("recipe_row_0").assertTextEquals("Fish pie", "Couldn’t read")
        compose.onNodeWithTag("recipe_row_1").assertTextEquals("Flapjack", "Can’t reach")
        for (words in listOf("Couldn’t read", "Can’t reach")) {
            val input = textLayout(compose.onNode(hasText(words), useUnmergedTree = true)).layoutInput
            assertThat(input.style.color).isEqualTo(danger)
            assertThat(input.maxLines).isEqualTo(1)
            assertThat(input.overflow).isEqualTo(TextOverflow.Ellipsis)
        }
    }

    @Test
    fun theButtonIsNotClippedAtFontScale13() {
        val rig = rig()
        val lines = (1..10).joinToString("\n") { "Thing $it (${it}00g)" } + "\n\nCupboard:\n" + (11..17).joinToString("\n") { "Spice $it (1 tsp)" }
        rig.recipe("Easy chilli con carne", "Serves 6\n$lines")
        show(rig, fontScale = 1.3f)
        val root = compose.onRoot().getUnclippedBoundsInRoot()

        waitForTag("shopping_recipes")
        val recipes = compose.onNodeWithTag("shopping_recipes").getUnclippedBoundsInRoot()
        assertThat(recipes.right).isAtMost(root.right)

        openRecipe()
        val add = compose.onNodeWithTag("recipe_add").getUnclippedBoundsInRoot()
        assertThat(add.bottom).isAtMost(root.bottom)
        assertThat(add.right).isAtMost(root.right)
        compose.onNodeWithTag("recipe_add").assertTextEquals("Add 10 to the list")
        val layout = textLayout(compose.onNode(hasText("Add 10 to the list") and hasAnyAncestor(hasTestTag("recipe_add")), useUnmergedTree = true))
        assertThat(layout.lineCount).isEqualTo(1)
        assertThat(layout.isLineEllipsized(0)).isFalse()
    }
}
