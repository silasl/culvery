package uk.co.siland.culvery.capability.shopping.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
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

    /** Flat colours by file name, larger than a card as a kept photo is; a name it doesn't know is a file that can't be drawn. */
    private val pictures = RecipePhotoSource { file ->
        val colour = mapOf("green" to Color(0xFF6B8F4E), "orange" to Color(0xFFD9893B), "red" to Color(0xFFB5483A))[file.name] ?: return@RecipePhotoSource null
        ImageBitmap(640, 480).also { Canvas(it).drawRect(Rect(0f, 0f, 640f, 480f), Paint().apply { this.color = colour }) }
    }

    private fun list(name: String, dark: Boolean, state: RecipesState, fontScale: Float = 1f) = snap(name, dark, fontScale) {
        CompositionLocalProvider(LocalRecipePhotoSource provides pictures) {
            RecipesList(state, SERVICE, onOpen = {}, onMakeList = {}, onClose = {})
        }
    }

    private fun card(
        id: String, title: String, status: RecipeStatus = RecipeStatus.READY, serves: String? = null, toBuy: Int = 0, site: String? = null,
        photo: String? = null, unchecked: Boolean = false,
    ) = RecipeRow(id, title, status, serves, toBuy, site, photo?.let(::File), unchecked, stillToBuy = null)

    private val cards = listOf(
        card("r1", "Easy chilli con carne", serves = "Serves 6", toBuy = 9, site = "example.com", photo = "green"),
        card("r2", "Bean stew", serves = "Serves 4", toBuy = 5, site = "example.com"),
        card("r10", "Tomato gnocchi bake", serves = "Serves 4", toBuy = 4, site = "example.com", photo = "orange", unchecked = true),
        card("r3", "Cheese on toast", toBuy = 3),
        card("r4", "example.com", RecipeStatus.READING),
        card("r5", "Fish pie", RecipeStatus.UNREADABLE, site = "example.com", photo = "orange"),
        card("r6", "Slow cooked lamb shoulder with garlic and rosemary", serves = "Serves 8", toBuy = 12, site = "example.com", photo = "red"),
        card("r7", "Flapjack", RecipeStatus.CANT_REACH, site = "example.com"),
        card("r8", "One pot spiced chickpea, sweet potato and spinach stew with coconut and lime", serves = "Serves 4", toBuy = 1, site = "example.com", photo = "missing"),
        card("r9", "Lentil soup", serves = "Serves 2", site = "example.com", photo = "green"),
    )

    private val few = RecipesState(cards, listGone = false)

    private val cookingCards = RecipesState(
        listOf(
            card("r1", "Easy chilli con carne", serves = "Serves 6", toBuy = 9, site = "example.com", photo = "green").copy(stillToBuy = 3),
            card("r2", "Bean stew", serves = "Serves 4", toBuy = 5, site = "example.com", photo = "orange").copy(stillToBuy = 0),
            card("r10", "Tomato gnocchi bake", serves = "Serves 4", toBuy = 4, site = "example.com", photo = "red", unchecked = true).copy(stillToBuy = 2),
            card("r8", "One pot spiced chickpea, sweet potato and spinach stew with coconut and lime", serves = "Serves 4", toBuy = 1, site = "example.com")
                .copy(stillToBuy = 1),
            card("r3", "Cheese on toast", toBuy = 3),
            card("r9", "Lentil soup", serves = "Serves 2", site = "example.com", photo = "green"),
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
        unchecked = false,
        cooking = false,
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
        unchecked = false,
        cooking = false,
    )

    private val onList = chilli.copy(
        toBuy = chilli.toBuy.mapIndexed { i, l -> if (i == 1 || i == 3) l.copy(onList = true) else l },
        cupboard = chilli.cupboard.mapIndexed { i, l -> if (i == 0) l.copy(onList = true) else l },
    )

    private fun recipe(name: String, dark: Boolean, detail: RecipeDetail, chosen: Set<String> = detail.toBuy.map { textKey(it.name) }.toSet(), fontScale: Float = 1f) =
        snap(name, dark, fontScale) {
            RecipeScreen(detail, SERVICE, chosen, onFlip = {}, adding = false, onAdd = {}, onTryAgain = {}, onMarkChecked = {}, onCooked = {}, onClose = {})
        }

    private val cookingChilli = chilli.copy(cooking = true)

    private val unreadable =RecipeDetail("r4", "Fish pie", null, "example.com", RecipeStatus.UNREADABLE, emptyList(), emptyList(), unchecked = false, cooking = false)
    private val noIngredients = RecipeDetail("r7", "Cheese on toast", null, null, RecipeStatus.EMPTY, emptyList(), emptyList(), unchecked = false, cooking = false)

    private val gnocchi = RecipeDetail(
        "r10", "Tomato gnocchi bake", "Serves 4", "example.com", RecipeStatus.READY,
        toBuy = listOf(line("Cherry tomatoes", "500g"), line("Potato gnocchi", "500g"), line("Chicken stock", "½ cup")),
        cupboard = listOf(line("Garlic", "4 cloves")),
        unchecked = true,
        cooking = false,
    )

    @Test fun addCardRecipesDark() = addCard(true)
    @Test fun addCardRecipesLight() = addCard(false)
    @Test fun recipesEmptyDark() = list("recipes_empty", true, RecipesState(emptyList(), listGone = false))
    @Test fun recipesEmptyLight() = list("recipes_empty", false, RecipesState(emptyList(), listGone = false))
    @Test fun cardsDark() = list("recipe_cards", true, few)
    @Test fun cardsLight() = list("recipe_cards", false, few)
    @Test fun cardsAtFont13Dark() = list("recipe_cards_font13", true, few, fontScale = 1.3f)
    @Test fun cardsAtFont13Light() = list("recipe_cards_font13", false, few, fontScale = 1.3f)
    @Test fun cardsCookingDark() = list("recipe_cards_cooking", true, cookingCards)
    @Test fun cardsCookingLight() = list("recipe_cards_cooking", false, cookingCards)
    @Test fun cardsCookingAtFont13Dark() = list("recipe_cards_cooking_font13", true, cookingCards, fontScale = 1.3f)
    @Test fun cardsCookingAtFont13Light() = list("recipe_cards_cooking_font13", false, cookingCards, fontScale = 1.3f)
    @Test fun recipeCookingDark() = recipe("recipe_cooking", true, cookingChilli)
    @Test fun recipeCookingLight() = recipe("recipe_cooking", false, cookingChilli)
    @Test fun oneCardDark()= list("recipe_card_one", true, RecipesState(few.rows.take(1), listGone = false))
    @Test fun oneCardLight() = list("recipe_card_one", false, RecipesState(few.rows.take(1), listGone = false))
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
    @Test fun recipeNotCheckedDark() = recipe("recipe_not_checked", true, gnocchi)
    @Test fun recipeNotCheckedLight() = recipe("recipe_not_checked", false, gnocchi)
    @Test fun recipe17LinesFont13Dark() = recipe("recipe_17_lines_font13", true, seventeen, fontScale = 1.3f)
}
