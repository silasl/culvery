package uk.co.siland.culvery.capability.shopping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import uk.co.siland.culvery.capability.shopping.Learned
import uk.co.siland.culvery.capability.shopping.recipes.RecipeDetail
import uk.co.siland.culvery.capability.shopping.recipes.RecipeLine
import uk.co.siland.culvery.capability.shopping.recipes.RecipeRow
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStatus
import uk.co.siland.culvery.capability.shopping.recipes.RecipesState
import uk.co.siland.culvery.core.plugin.textKey
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.CulveryTheme
import uk.co.siland.culvery.core.ui.WithFontScale

private const val SERVICE = "Google Tasks"

/** 24 §5.6, §8: the Recipes button, the list and a recipe's screen in the tab's area, light and dark. Invented recipes only. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipesScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(name: String, dark: Boolean, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            CulveryTheme(dark = dark) {
                WithFontScale(fontScale) {
                    Box(Modifier.size(TAB_WIDTH, TAB_HEIGHT).background(Culvery.colors.bg)) { content() }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png")
    }

    private fun addCard(dark: Boolean) = snap("add_card_recipes", dark) {
        val favourites = listOf("Bananas", "Butter", "Tea bags").mapIndexed { i, text -> Learned(text.lowercase(), text, 9 - i, 0) }
        ShoppingTab(
            stateOf(listOf(row(1, "Milk"), row(2, "Bread"), row(3, "Eggs"))), "", {}, {}, emptyList(), favourites, {}, {}, {},
            onRecipes = {}, focusAdd = false, nowMillis = NOW,
        )
    }

    private fun list(name: String, dark: Boolean, state: RecipesState) = snap(name, dark) {
        RecipesList(state, SERVICE, onOpen = {}, onMakeList = {}, onClose = {})
    }

    private val few = RecipesState(
        listOf(
            RecipeRow("r1", "Easy chilli con carne", RecipeStatus.READY),
            RecipeRow("r2", "Bean stew", RecipeStatus.READY),
            RecipeRow("r3", "example.com", RecipeStatus.READING),
            RecipeRow("r4", "Fish pie", RecipeStatus.UNREADABLE),
            RecipeRow("r5", "Lentil soup", RecipeStatus.READY),
            RecipeRow("r6", "Flapjack", RecipeStatus.CANT_REACH),
            RecipeRow("r7", "Cheese on toast", RecipeStatus.EMPTY),
        ),
        listGone = false,
    )

    private fun line(name: String, amount: String, onList: Boolean = false) = RecipeLine(name, amount, onList, textKey(name))

    private val chilli = RecipeDetail(
        "r1", "Easy chilli con carne", "Serves 6", "example.com", RecipeStatus.READY,
        toBuy = listOf(
            line("Lean beef mince", "1kg"), line("Onions", "2"), line("Red chillies", "2"),
            line("Chopped tomatoes", "2 x 400g tins"), line("Red kidney beans", "2 x 400g tins"), line("Fresh coriander", "1 large bunch"),
        ),
        cupboard = listOf(
            line("Olive oil", "2 tbsp"), line("Garlic cloves", "2"), line("Tomato purée", "3 tbsp"),
            line("Beef stock cube", ""), line("Red wine", "250ml, optional"),
        ),
    )

    private val seventeen = RecipeDetail(
        "r2", "Big Sunday stew for the whole family", "Serves 8", "example.com", RecipeStatus.READY,
        toBuy = listOf(
            "Chuck steak" to "1.2kg", "Smoked bacon lardons" to "200g", "Carrots" to "4", "Celery sticks" to "3", "Leeks" to "2",
            "Chestnut mushrooms" to "250g", "Baby potatoes" to "750g", "Pearl barley" to "100g", "Fresh thyme" to "1 bunch",
            "Crusty bread" to "1 loaf, to serve",
        ).map { (n, a) -> line(n, a) },
        cupboard = listOf(
            "Plain flour" to "2 tbsp", "Olive oil" to "3 tbsp", "Tomato purée" to "2 tbsp", "Worcestershire sauce" to "1 tbsp",
            "Bay leaves" to "2", "Beef stock cubes" to "2", "Black pepper" to "",
        ).map { (n, a) -> line(n, a) },
    )

    private val onList = chilli.copy(
        toBuy = chilli.toBuy.mapIndexed { i, l -> if (i == 1 || i == 3) l.copy(onList = true) else l },
        cupboard = chilli.cupboard.mapIndexed { i, l -> if (i == 0) l.copy(onList = true) else l },
    )

    private fun recipe(name: String, dark: Boolean, detail: RecipeDetail, chosen: Set<String> = detail.toBuy.map { textKey(it.name) }.toSet(), fontScale: Float = 1f) =
        snap(name, dark, fontScale) {
            RecipeScreen(detail, SERVICE, chosen, onFlip = {}, adding = false, onAdd = {}, onTryAgain = {}, onClose = {})
        }

    private val unreadable = RecipeDetail("r4", "Fish pie", null, "example.com", RecipeStatus.UNREADABLE, emptyList(), emptyList())
    private val noIngredients = RecipeDetail("r7", "Cheese on toast", null, null, RecipeStatus.EMPTY, emptyList(), emptyList())

    @Test fun addCardRecipesDark() = addCard(true)
    @Test fun addCardRecipesLight() = addCard(false)
    @Test fun recipesEmptyDark() = list("recipes_empty", true, RecipesState(emptyList(), listGone = false))
    @Test fun recipesEmptyLight() = list("recipes_empty", false, RecipesState(emptyList(), listGone = false))
    @Test fun recipesFewDark() = list("recipes_few", true, few)
    @Test fun recipesFewLight() = list("recipes_few", false, few)
    @Test fun recipesGoneDark() = list("recipes_gone", true, few.copy(listGone = true))
    @Test fun recipesGoneLight() = list("recipes_gone", false, few.copy(listGone = true))
    @Test fun recipeShortDark() = recipe("recipe_short", true, chilli)
    @Test fun recipeShortLight() = recipe("recipe_short", false, chilli)
    @Test fun recipe17LinesDark() = recipe("recipe_17_lines", true, seventeen)
    @Test fun recipe17LinesLight() = recipe("recipe_17_lines", false, seventeen)
    @Test fun recipeOnListDark() = recipe("recipe_on_list", true, onList)
    @Test fun recipeOnListLight() = recipe("recipe_on_list", false, onList)
    @Test fun recipeNoneTickedDark() = recipe("recipe_none_ticked", true, chilli, chosen = emptySet())
    @Test fun recipeNoneTickedLight() = recipe("recipe_none_ticked", false, chilli, chosen = emptySet())
    @Test fun recipeUnreadableDark() = recipe("recipe_unreadable", true, unreadable)
    @Test fun recipeUnreadableLight() = recipe("recipe_unreadable", false, unreadable)
    @Test fun recipeNoIngredientsDark() = recipe("recipe_no_ingredients", true, noIngredients)
    @Test fun recipeNoIngredientsLight() = recipe("recipe_no_ingredients", false, noIngredients)
    @Test fun recipe17LinesFont13Dark() = recipe("recipe_17_lines_font13", true, seventeen, fontScale = 1.3f)
}
