package uk.co.siland.culvery.capability.shopping.recipes

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import uk.co.siland.culvery.capability.shopping.ConnectionsRig
import uk.co.siland.culvery.capability.shopping.ItemGoneException
import uk.co.siland.culvery.capability.shopping.ListGoneException
import uk.co.siland.culvery.capability.shopping.SAMPLE_RECIPES
import uk.co.siland.culvery.capability.shopping.SampleRecipeReader
import uk.co.siland.culvery.capability.shopping.ShoppingRejectedException
import uk.co.siland.culvery.capability.shopping.ShoppingRig
import uk.co.siland.culvery.capability.shopping.ShoppingTestBase
import uk.co.siland.culvery.capability.shopping.checkListAndRecipes
import uk.co.siland.culvery.capability.shopping.sampleHouseholdPages
import uk.co.siland.culvery.core.plugin.UnreachableException

private const val LINK = "https://www.example.com/bean-stew"
private const val OTHER_LINK = "https://www.example.com/lentil-soup"
private const val HOUR_MS = 60 * 60_000L
private const val PHOTO = "https://www.example.com/bean-stew.jpg"
private const val OTHER_PHOTO = "https://www.example.com/lentil-soup.jpg"

/** 24 §5.2: a link sent from a phone is read once it has settled, written back only if no one changed it, and kept on the tablet. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipeIntakeTest : ShoppingTestBase() {
    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun clearLogs() = ShadowLog.clear()

    private fun recipe(name: String, vararg ingredients: Pair<String, String>) =
        PageRecipe(name, "4", ingredients.map { (n, amount) -> ReadIngredient(n, amount) }, null, guessed = false)

    private fun found(vararg recipes: PageRecipe) = PageRead.Found(recipes.toList())

    private val beanStew = recipe("Bean stew", "Butter beans" to "2 tins", "Olive oil" to "2 tbsp")
    private val beanStewNote = "$LINK\nServes 4\n\nButter beans (2 tins)\n\nCupboard:\nOlive oil (2 tbsp)"

    private suspend fun TestScope.connected(): ShoppingRig = rig().also { it.connect() }

    private suspend fun ShoppingRig.onPhone(): List<RecipeTask> = provider.recipes(conn).recipes

    private fun logs(): List<String> = ShadowLog.getLogsForTag("Recipes").map { it.msg }

    @Test
    fun aLinkInTheNotesIsReadAndItsNoteWritten() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        val task = rig.onPhone().single()
        assertThat(task.title).isEqualTo("Bean stew")
        assertThat(task.note).isEqualTo(beanStewNote)
        assertThat(rig.recipes.recipesNow()).containsExactly(task)
        assertThat(logs()).containsExactly("read 1", "photo missed (NO_ADDRESS)", "taken in 1").inOrder()
    }

    @Test
    fun aLinkAsTheTitleTakesTheRecipesName() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone(LINK, "")
        rig.provider.recipeFromAPhone("example.com", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.onPhone().map { it.title to it.note }).containsExactly("Bean stew" to beanStewNote, "Bean stew" to beanStewNote)
    }

    @Test
    fun aPersonsTitleIsKept() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("Gran’s stew", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.onPhone().map { it.title to it.note }).containsExactly("Gran’s stew" to beanStewNote)
    }

    @Test
    fun aTaskChangedInTheLastMinuteIsLeft() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS - 1)

        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(0)
        assertThat(rig.onPhone().single().note).isEqualTo(LINK)

        advanceTimeBy(1)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.onPhone().single().note).isEqualTo(beanStewNote)
    }

    @Test
    fun aTaskWithAnIngredientLineIsNeverWritten() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", "$LINK\nButter beans")
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        // The one read is for its photo.
        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.provider.calls.filter { it.startsWith("write") || it == "addRecipe" }).isEmpty()
        assertThat(rig.onPhone().single().note).isEqualTo("$LINK\nButter beans")
    }

    @Test
    fun aTaskEditedOnAPhoneDuringTheReadIsNotWritten() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        val task = rig.provider.recipeFromAPhone("", LINK)
        var readingDuringTheRead = emptySet<String>()
        rig.reader.onRead = {
            readingDuringTheRead = rig.intake.reading.value
            rig.provider.editRecipeOnAPhone(task.id, "$LINK\nButter beans (1 tin)")
        }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(readingDuringTheRead).containsExactly(task.id)
        assertThat(rig.intake.reading.value).isEmpty()
        assertThat(rig.onPhone().single().note).isEqualTo("$LINK\nButter beans (1 tin)")
        assertThat(rig.recipes.recipesNow().single().note).isEqualTo(LINK)
        assertThat(logs()).contains("write skipped, changed")
        assertThat(logs()).doesNotContain("taken in 1")
    }

    @Test
    fun twoRecipesOnAPageMakeTwoTasks() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"), recipe("Flatbread", "Strong flour" to "500g"))
        rig.provider.recipeFromAPhone(LINK, "")
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        val tasks = rig.onPhone()
        assertThat(tasks.map { it.title to it.note }).containsExactly(
            "Lentil soup" to "$LINK\nServes 4\n\nRed lentils (250g)",
            "Flatbread" to "$LINK\nServes 4\n\nCupboard:\nStrong flour (500g)",
        ).inOrder()
        assertThat(rig.recipes.recipesNow()).isEqualTo(tasks)
        assertThat(logs()).contains("taken in 2")
    }

    @Test
    fun readingThatPageAgainAddsNothing() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"), recipe("Flatbread", "Strong flour" to "500g"))
        rig.provider.recipeFromAPhone(LINK, "")
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()
        val first = rig.onPhone()

        // Both lines cleared on a phone: the second is no longer the page's first recipe, so it must take its own by name.
        first.forEach { rig.provider.editRecipeOnAPhone(it.id, LINK) }
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(3)
        assertThat(rig.onPhone().map { it.title to it.note }).isEqualTo(first.map { it.title to it.note })
        assertThat(rig.provider.calls.count { it == "addRecipe" }).isEqualTo(1)
    }

    @Test
    fun aFailureIsRememberedAndNotRetriedInsideADay() = runTest {
        val rig = connected()
        val task = rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()
        advanceTimeBy(RECIPE_RETRY_MS - 1)
        rig.intake.check()
        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.recipes.failuresNow()).containsExactly(
            task.id,
            RecipeFailure(PageFailure.NO_RECIPE, RECIPE_SETTLE_MS, task.changedAt.toEpochMilli()),
        )
        assertThat(rig.onPhone().single().note).isEqualTo(LINK)
        assertThat(logs()).contains("page failed (NO_RECIPE)")

        advanceTimeBy(1)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(2)
    }

    @Test
    fun aRecipeWithNoIngredientsIsAFailureAndNotRewritten() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(recipe("Bean stew"), recipe("Flatbread"))
        val task = rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        repeat(3) {
            rig.intake.check()
            advanceTimeBy(RECIPE_SETTLE_MS)
        }

        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.provider.calls.filter { it.startsWith("write") || it == "addRecipe" }).isEmpty()
        assertThat(rig.recipes.failuresNow()[task.id]?.why).isEqualTo(PageFailure.NO_RECIPE)
        assertThat(rig.onPhone().single().note).isEqualTo(LINK)
    }

    @Test
    fun aRecipeWhoseOnlyLineDoesNotReadBackIsAFailureAndIsNotAdded() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(recipe("Odd dish", "Cupboard" to ""))
        rig.reader.pages[OTHER_LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"), recipe("Odd dish", "Cupboard" to ""))
        val odd = rig.provider.recipeFromAPhone("", LINK)
        rig.provider.recipeFromAPhone("", OTHER_LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.recipes.failuresNow().keys).containsExactly(odd.id)
        assertThat(rig.onPhone().map { it.title }).containsExactly("", "Lentil soup").inOrder()
        assertThat(rig.provider.calls).doesNotContain("addRecipe")
    }

    @Test
    fun tryAgainReadsAtOnce() = runTest {
        val rig = connected()
        val task = rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()
        rig.reader.pages[LINK] = found(beanStew)

        rig.intake.tryAgain(task.id)

        assertThat(rig.reader.reads).isEqualTo(2)
        assertThat(rig.recipes.failuresNow()).isEmpty()
        assertThat(rig.onPhone().single().note).isEqualTo(beanStewNote)
    }

    @Test
    fun tryAgainDoesNotWaitForTheSettleMinute() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        val task = rig.provider.recipeFromAPhone("", LINK)

        rig.intake.tryAgain(task.id)

        assertThat(rig.onPhone().single().note).isEqualTo(beanStewNote)
    }

    @Test
    fun anEditOnAPhoneClearsTheFailure() = runTest {
        val rig = connected()
        val task = rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()
        rig.reader.pages[OTHER_LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"))

        rig.provider.editRecipeOnAPhone(task.id, OTHER_LINK)
        rig.intake.check()
        assertThat(rig.recipes.failuresNow()).isEmpty()
        assertThat(rig.reader.reads).isEqualTo(1)

        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(2)
        assertThat(rig.onPhone().single().note).isEqualTo("$OTHER_LINK\nServes 4\n\nRed lentils (250g)")
    }

    @Test
    fun theEleventhPageInAnHourWaits() = runTest {
        val rig = connected()
        val links = (1..RECIPE_READS_PER_HOUR + 1).map { "https://www.example.com/dish-$it" }
        links.forEachIndexed { at, link ->
            rig.reader.pages[link] = found(recipe("Dish $at", "Butter beans" to "1 tin"))
            rig.provider.recipeFromAPhone("", link)
        }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(RECIPE_READS_PER_HOUR)
        assertThat(rig.onPhone().last().note).isEqualTo(links.last())
        assertThat(rig.recipes.failuresNow()).isEmpty()

        advanceTimeBy(HOUR_MS - 1)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(RECIPE_READS_PER_HOUR)

        advanceTimeBy(1)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(RECIPE_READS_PER_HOUR + 1)
        assertThat(rig.onPhone().last().title).isEqualTo("Dish 10")
    }

    @Test
    fun aTaskDeletedOnAPhoneBeforeItsWriteIsSkippedAndThePassGoesOn() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.reader.pages[OTHER_LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"))
        rig.provider.recipeFromAPhone("", LINK)
        rig.provider.recipeFromAPhone("", OTHER_LINK)
        rig.reader.onRead = { link -> if (link == LINK) rig.provider.failNext = ItemGoneException() }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.onPhone().map { it.title }).containsExactly("", "Lentil soup").inOrder()
        assertThat(rig.recipes.failuresNow()).isEmpty()
        assertThat(logs()).doesNotContain("A pass failed (ItemGoneException)")
    }

    @Test
    fun aRefusedWriteIsRememberedForADayAndThePassGoesOn() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.reader.pages[OTHER_LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"))
        val refused = rig.provider.recipeFromAPhone("", LINK)
        rig.provider.recipeFromAPhone("", OTHER_LINK)
        rig.reader.onRead = { link -> if (link == LINK) rig.provider.failNext = ShoppingRejectedException() }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()
        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(2)
        assertThat(rig.onPhone().map { it.title }).containsExactly("", "Lentil soup").inOrder()
        assertThat(rig.recipes.failuresNow()[refused.id]?.why).isEqualTo(PageFailure.REFUSED)
        assertThat(logs()).contains("page failed (REFUSED)")
    }

    @Test
    fun aRefusedAddOfAPagesOtherRecipeIsLeftAndThePassGoesOn() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"), recipe("Flatbread", "Strong flour" to "500g"))
        rig.reader.pages[OTHER_LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", LINK)
        rig.provider.recipeFromAPhone("", OTHER_LINK)
        rig.provider.refusingRecipe = "Flatbread"
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.onPhone().map { it.title }).containsExactly("Lentil soup", "Bean stew").inOrder()
        assertThat(rig.recipes.failuresNow()).isEmpty()
    }

    @Test
    fun aLongPageNameIsCutAtAWord() = runTest {
        val rig = connected()
        val name = "Bean stew with " + "beans ".repeat(400)
        rig.reader.pages[LINK] = found(recipe(name, "Butter beans" to "2 tins"))
        rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        val title = rig.onPhone().single().title
        assertThat(title.length).isAtMost(RECIPE_TITLE_MAX_CHARS)
        assertThat(title).endsWith(" beans")
        assertThat(name).startsWith(title)
    }

    @Test
    fun aBlankPageNameKeepsTheTasksTitle() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(recipe(" ", "Butter beans" to "2 tins"))
        rig.provider.recipeFromAPhone(LINK, "")
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.onPhone().single().title).isEqualTo(LINK)
        assertThat(rig.onPhone().single().note).startsWith(LINK)
    }

    @Test
    fun theSampleHouseholdsUnreadableRecipeAsksNoOtherReader() = runTest {
        val rig = connected()
        val web = object : RecipePageReader {
            val links = mutableListOf<String>()

            override suspend fun read(link: String): PageRead {
                links += link
                return PageRead.Failed(PageFailure.CANT_REACH)
            }

            override suspend fun photo(address: String): ByteArray? = null
        }
        val intake = RecipeIntake(rig.store, rig.recipes, rig.photoFiles, setOf(rig.provider), setOf(web, SampleRecipeReader(sampleHouseholdPages())), rig.lock, rig.clock)
        SAMPLE_RECIPES.forEach { (title, note) -> rig.provider.recipeFromAPhone(title, note) }
        advanceTimeBy(RECIPE_SETTLE_MS)

        intake.check()

        assertThat(web.links).isEmpty()
        assertThat(rig.recipes.failuresNow().values.map { it.why }).containsExactly(PageFailure.NO_RECIPE)
    }

    @Test
    fun aDeletedListSetsListGoneAndKeepsTheCopy() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Bean stew", "Butter beans")
        rig.intake.check()

        rig.provider.recipesGone = true
        rig.intake.check()

        assertThat(rig.recipes.listGone.first()).isTrue()
        assertThat(rig.recipes.recipesNow()).hasSize(1)
        assertThat(logs()).containsExactly("read 1", "list gone").inOrder()
    }

    @Test
    fun theReadIsLoggedOnlyWhenItsCountChanges() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Bean stew", "Butter beans")
        rig.intake.check()
        rig.intake.check()
        rig.provider.recipeFromAPhone("Lentil soup", "Red lentils")
        rig.intake.check()
        rig.intake.check()

        assertThat(logs()).containsExactly("read 1", "read 2").inOrder()
    }

    @Test
    fun aGoneListIsLoggedOnlyWhenItGoes() = runTest {
        val rig = connected()
        rig.provider.recipesGone = true

        repeat(3) { rig.intake.check() }

        assertThat(rig.recipes.listGone.first()).isTrue()
        assertThat(logs()).containsExactly("list gone")
    }

    @Test
    fun aListRemadeDuringAPassIsNotMarkedGoneByIt() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)
        val connections = ConnectionsRig(rig, backgroundScope).connections
        // The list is deleted on a phone and made again on the wall while the page is read; the pass's write then finds the old list gone.
        rig.reader.onRead = {
            assertThat(connections.remakeRecipes()).isTrue()
            rig.provider.failNext = ListGoneException()
        }

        rig.intake.check()

        assertThat(rig.store.connectionNow()!!.connection.config).containsEntry("recipes", "new")
        assertThat(rig.recipes.listGone.first()).isFalse()
    }

    @Test
    fun aSourceThatThrowsLeavesTheCopyAndDoesNotThrow() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Bean stew", "Butter beans")
        rig.intake.check()

        rig.provider.failNext = UnreachableException()
        rig.intake.check()
        rig.provider.failNext = IllegalStateException()
        rig.intake.check()

        assertThat(rig.recipes.recipesNow()).hasSize(1)
        assertThat(rig.recipes.listGone.first()).isFalse()
        assertThat(logs()).containsExactly(
            "read 1",
            "A pass failed (UnreachableException)",
            "A pass failed (IllegalStateException)",
        ).inOrder()
    }

    @Test
    fun shoppingStoppedDuringTheReadLeavesNoRecipes() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", LINK)
        rig.provider.recipesConfig = mapOf("recipes" to "list-r")
        rig.provider.duringRecipes = { rig.lock.withLock { rig.store.stop() } }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.store.connectionNow()).isNull()
        assertThat(rig.recipes.recipesNow()).isEmpty()
        assertThat(rig.reader.reads).isEqualTo(0)
        assertThat(rig.provider.calls).containsExactly("recipes")
    }

    @Test
    fun shoppingStoppedDuringAPageReadWritesNothing() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", LINK)
        rig.reader.onRead = { rig.lock.withLock { rig.store.stop() } }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.recipes.recipesNow()).isEmpty()
        assertThat(rig.recipes.failuresNow()).isEmpty()
        assertThat(rig.provider.calls).containsExactly("recipes")
    }

    @Test
    fun aFailureFoundAfterStoppingIsNotKept() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("", LINK)
        rig.reader.onRead = { rig.lock.withLock { rig.store.stop() } }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.recipes.failuresNow()).isEmpty()
    }

    @Test
    fun reconnectingDuringTheReadLeavesNoRecipesAndNoListOnTheNewConnection() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Bean stew", "Butter beans")
        rig.provider.recipesConfig = mapOf("recipes" to "list-r")
        rig.provider.duringRecipes = { rig.lock.withLock { rig.store.connect(rig.conn.copy(id = "c2")) } }

        rig.intake.check()

        assertThat(rig.recipes.recipesNow()).isEmpty()
        assertThat(rig.store.connectionNow()!!.connection.config).isEmpty()
    }

    @Test
    fun aShoppingListRemadeDuringTheReadKeepsItsNewList() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Bean stew", "Butter beans")
        rig.provider.recipesConfig = mapOf("recipes" to "list-r")
        rig.provider.duringRecipes = {
            rig.lock.withLock { rig.store.replaceConnection(rig.conn.copy(config = mapOf("list" to "new"))) }
        }

        rig.intake.check()

        assertThat(rig.store.connectionNow()!!.connection.config).containsExactly("list", "new", "recipes", "list-r")
        assertThat(rig.recipes.recipesNow()).hasSize(1)
    }

    @Test
    fun recipesAreReadWhenTheShoppingReadFails() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Bean stew", "Butter beans")
        rig.provider.failNext = ListGoneException()

        val thrown = runCatching { checkListAndRecipes(rig.sync, rig.intake) }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(ListGoneException::class.java)
        assertThat(rig.recipes.recipesNow()).hasSize(1)
    }

    @Test
    fun aCupboardLineInOneRecipeMovesTheSameIngredientInTheNextRead() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Falafel", "Chickpeas (1 tin)\n\nCupboard:\nTahini (2 tbsp)")
        rig.reader.pages[LINK] = found(recipe("Lamb flatbreads", "Lamb mince" to "500g", "Tahini" to "3 tbsp"))
        rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.onPhone().last().note).isEqualTo("$LINK\nServes 4\n\nLamb mince (500g)\n\nCupboard:\nTahini (3 tbsp)")
    }

    @Test
    fun anExistingNoteIsNeverMoved() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Falafel", "Chickpeas (1 tin)\n\nCupboard:\nTahini (2 tbsp)")
        rig.provider.recipeFromAPhone("Hummus", "Tahini (2 tbsp)\nOlive oil (3 tbsp)")
        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        val phone = rig.onPhone()
        assertThat(phone[0].note).isEqualTo("Chickpeas (1 tin)\n\nCupboard:\nTahini (2 tbsp)")
        assertThat(phone[1].note).isEqualTo("Tahini (2 tbsp)\nOlive oil (3 tbsp)")
        assertThat(rig.provider.calls.filter { it.startsWith("write") }).containsExactly("write ${phone[2].id}")
    }

    @Test
    fun noLogLineCarriesANameOrALink() = runTest {
        val rig = connected()
        val secret = "https://secret.example/saffron-stew"
        rig.reader.pages[secret] = found(
            recipe("Saffron stew", "Saffron" to "1 pinch", "Quince" to "2"),
            recipe("Quince tart", "Quince" to "3"),
        )
        rig.provider.recipeFromAPhone(secret, "")
        val unread = rig.provider.recipeFromAPhone("Saffron rice", "https://secret.example/rice")
        val edited = rig.provider.recipeFromAPhone("Quince jelly", "https://secret.example/jelly")
        rig.reader.pages["https://secret.example/jelly"] = found(recipe("Quince jelly", "Quince" to "1kg"))
        rig.reader.onRead = { link ->
            if (link.endsWith("jelly")) rig.provider.editRecipeOnAPhone(edited.id, "https://secret.example/jelly\nQuince")
        }
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()
        rig.intake.tryAgain(unread.id)

        for (failure in listOf(
            UnreachableException("Saffron stew https://secret.example/saffron-stew"),
            ListGoneException("Saffron stew"),
            IllegalStateException("Quince"),
        )) {
            rig.provider.failNext = failure
            rig.intake.check()
        }

        val logged = ShadowLog.getLogs().map { it.msg.orEmpty().lowercase() }
        assertThat(logs()).containsAtLeast("taken in 2", "page failed (NO_RECIPE)", "write skipped, changed", "list gone")
        assertThat(logged.filter { line -> listOf("saffron", "quince", "secret", "stew", "rice", "jelly").any { it in line } }).isEmpty()
    }

    private fun png(): ByteArray {
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF336699.toInt())
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private val beanStewWithPhoto = beanStew.copy(photo = PHOTO)

    /** A recipe already taken in: a link and its ingredients, settled. */
    private suspend fun TestScope.oldRecipe(rig: ShoppingRig, link: String = LINK): RecipeTask =
        rig.provider.recipeFromAPhone("Bean stew", "$link\nServes 4\n\nButter beans (2 tins)").also { advanceTimeBy(RECIPE_SETTLE_MS) }

    @Test
    fun aNewRecipesPhotoNeedsOnePageRead() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        val task = rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.reader.photoReads).isEqualTo(1)
        assertThat(rig.recipes.photosNow()[task.id]).isEqualTo(RecipePhoto(LINK, kept = true, atMillis = RECIPE_SETTLE_MS))
        assertThat(rig.photoFiles.file(task.id).exists()).isTrue()
    }

    @Test
    fun anOldRecipesPhotoNeedsOneMorePageReadAndLeavesItsNote() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        val task = oldRecipe(rig)

        rig.intake.check()

        assertThat(rig.onPhone()).containsExactly(task)
        assertThat(rig.provider.calls.filter { it.startsWith("write") || it == "addRecipe" }).isEmpty()
        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.recipes.photosNow()[task.id]?.kept).isTrue()
        assertThat(rig.photoFiles.file(task.id).exists()).isTrue()
    }

    @Test
    fun aRecipeWithNoLinkIsNotAskedFor() = runTest {
        val rig = connected()
        rig.provider.recipeFromAPhone("Bean stew", "Butter beans (2 tins)")
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(0)
        assertThat(rig.reader.photoReads).isEqualTo(0)
        assertThat(rig.recipes.photosNow()).isEmpty()
    }

    @Test
    fun aRecipeWithItsPhotoIsNotAskedAgain() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        val task = oldRecipe(rig)
        rig.intake.check()

        advanceTimeBy(RECIPE_PHOTO_RETRY_MS + 1)
        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.reader.photoReads).isEqualTo(1)
        assertThat(rig.photoFiles.file(task.id).exists()).isTrue()
    }

    @Test
    fun aPageWithNoPhotoIsAMissNotRetriedInsideAWeek() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew)
        val task = oldRecipe(rig)
        val day = 24 * HOUR_MS

        rig.intake.check()
        assertThat(rig.recipes.photosNow()[task.id]?.kept).isFalse()
        assertThat(logs()).contains("photo missed (NO_ADDRESS)")

        advanceTimeBy(6 * day)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(1)

        advanceTimeBy(2 * day)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(2)
        assertThat(rig.reader.photoReads).isEqualTo(0)
    }

    @Test
    fun anUnreachablePageIsTriedAgainAfterAnHour() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = PageRead.Failed(PageFailure.CANT_REACH)
        val task = oldRecipe(rig)

        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.recipes.photosNow()).isEmpty()
        assertThat(logs().filter { it.startsWith("photo missed") }).isEmpty()

        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        advanceTimeBy(RECIPE_PHOTO_UNREACHED_MS - 1)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(1)

        advanceTimeBy(1)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(2)
        assertThat(rig.recipes.photosNow()[task.id]?.kept).isTrue()
        assertThat(rig.photoFiles.file(task.id).exists()).isTrue()
    }

    @Test
    fun anUnreachablePageLeavesReadsForAWaitingRecipe() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = PageRead.Failed(PageFailure.CANT_REACH)
        rig.reader.pages[OTHER_LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"))
        oldRecipe(rig)
        repeat(RECIPE_READS_PER_HOUR) {
            rig.intake.check()
            advanceTimeBy(RECIPE_SETTLE_MS)
        }

        rig.provider.recipeFromAPhone("", OTHER_LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()

        assertThat(rig.onPhone().last().title).isEqualTo("Lentil soup")
    }

    @Test
    fun aPageWithNoRecipeIsAMissForAWeek() = runTest {
        val rig = connected()
        val task = oldRecipe(rig)
        val day = 24 * HOUR_MS

        rig.intake.check()
        assertThat(rig.recipes.photosNow()[task.id]?.kept).isFalse()
        assertThat(logs()).contains("photo missed (PAGE)")

        advanceTimeBy(6 * day)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(1)

        advanceTimeBy(2 * day)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(2)
    }

    @Test
    fun aPictureThatWontFetchIsAMiss() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        val task = oldRecipe(rig)

        rig.intake.check()

        assertThat(rig.reader.photoReads).isEqualTo(1)
        assertThat(rig.recipes.photosNow()[task.id]?.kept).isFalse()
        assertThat(rig.photoFiles.file(task.id).exists()).isFalse()
        assertThat(logs()).contains("photo missed (FETCH)")
    }

    @Test
    fun bytesThatAreNotAPictureAreAMiss() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = "<html>not a picture</html>".toByteArray()
        val task = oldRecipe(rig)

        rig.intake.check()

        assertThat(rig.recipes.photosNow()[task.id]?.kept).isFalse()
        assertThat(rig.photoFiles.file(task.id).exists()).isFalse()
        assertThat(logs()).contains("photo missed (DECODE)")
    }

    @Test
    fun aWriteThatFailsIsAMiss() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        // A file where the folder should be: nothing can be written inside it.
        val notAFolder = folder.newFile()
        val intake = RecipeIntake(rig.store, rig.recipes, RecipePhotoFiles(notAFolder), setOf(rig.provider), setOf(rig.reader), rig.lock, rig.clock)
        val task = oldRecipe(rig)

        intake.check()

        assertThat(rig.recipes.photosNow()[task.id]?.kept).isFalse()
        assertThat(logs()).contains("photo missed (WRITE)")
    }

    @Test
    fun aChangedLinkFetchesANewPhoto() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.pages[OTHER_LINK] = found(recipe("Lentil soup", "Red lentils" to "250g").copy(photo = OTHER_PHOTO))
        rig.reader.photos[PHOTO] = png()
        rig.reader.photos[OTHER_PHOTO] = png()
        val task = oldRecipe(rig)
        rig.intake.check()

        rig.provider.editRecipeOnAPhone(task.id, "$OTHER_LINK\n\nRed lentils (250g)")
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(2)
        assertThat(rig.reader.photoReads).isEqualTo(2)
        assertThat(rig.recipes.photosNow()[task.id]?.link).isEqualTo(OTHER_LINK)
        assertThat(rig.photoFiles.file(task.id).exists()).isTrue()
    }

    @Test
    fun photoReadsCountInTheTenAnHour() = runTest {
        val rig = connected()
        val waiting = (1..RECIPE_READS_PER_HOUR - RECIPE_PHOTO_READS_PER_HOUR + 1).map { "https://www.example.com/new-$it" }
        val old = (1..RECIPE_PHOTO_READS_PER_HOUR).map { "https://www.example.com/old-$it" }
        (waiting + old).forEach { rig.reader.pages[it] = found(beanStew) }
        old.forEach { rig.provider.recipeFromAPhone("Bean stew", "$it\n\nButter beans (2 tins)") }
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(RECIPE_PHOTO_READS_PER_HOUR)

        waiting.forEach { rig.provider.recipeFromAPhone("", it) }
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(RECIPE_READS_PER_HOUR)
        assertThat(rig.onPhone().last().note).isEqualTo(waiting.last())
    }

    @Test
    fun elevenRecipesDueAPhotoMakeSevenPageReadsInAPass() = runTest {
        val rig = connected()
        val links = (1..11).map { "https://www.example.com/dish-$it" }
        links.forEach { rig.reader.pages[it] = found(beanStew) }
        links.forEach { rig.provider.recipeFromAPhone("Bean stew", "$it\n\nButter beans (2 tins)") }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(7)
        assertThat(rig.recipes.photosNow()).hasSize(7)

        advanceTimeBy(HOUR_MS)
        rig.intake.check()
        assertThat(rig.reader.reads).isEqualTo(11)
        assertThat(rig.recipes.photosNow()).hasSize(11)
    }

    @Test
    fun aRecipeAddedWhilePhotosCatchUpIsReadInsideTheHour() = runTest {
        val rig = connected()
        val links = (1..11).map { "https://www.example.com/dish-$it" }
        links.forEach { rig.reader.pages[it] = found(beanStew) }
        links.forEach { rig.provider.recipeFromAPhone("Bean stew", "$it\n\nButter beans (2 tins)") }
        rig.reader.pages[OTHER_LINK] = found(recipe("Lentil soup", "Red lentils" to "250g"))
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()

        rig.provider.recipeFromAPhone("", OTHER_LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(8)
        assertThat(rig.onPhone().last().title).isEqualTo("Lentil soup")
    }

    @Test
    fun waitingRecipesAreReadBeforePhotos() = runTest {
        val rig = connected()
        val old = (1..3).map { "https://www.example.com/old-$it" }
        val waiting = (1..RECIPE_READS_PER_HOUR).map { "https://www.example.com/new-$it" }
        (old + waiting).forEach { rig.reader.pages[it] = found(beanStew) }
        old.forEach { rig.provider.recipeFromAPhone("Bean stew", "$it\n\nButter beans (2 tins)") }
        waiting.forEach { rig.provider.recipeFromAPhone("", it) }
        val read = mutableListOf<String>()
        rig.reader.onRead = { read += it }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(read).containsExactlyElementsIn(waiting).inOrder()
        assertThat(rig.onPhone().drop(old.size).map { it.title }.toSet()).containsExactly("Bean stew")
    }

    @Test
    fun aRecipeGoneLosesItsFile() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        val task = oldRecipe(rig)
        rig.intake.check()
        assertThat(rig.photoFiles.file(task.id).exists()).isTrue()

        rig.provider.recipeDoneOnAPhone(task.id)
        rig.intake.check()

        assertThat(rig.recipes.photosNow()).isEmpty()
        assertThat(rig.photoFiles.file(task.id).exists()).isFalse()
    }

    @Test
    fun aPhotoArrivingAfterShoppingStoppedIsDropped() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        val task = oldRecipe(rig)
        rig.reader.onRead = { rig.lock.withLock { rig.store.stop() } }

        rig.intake.check()

        assertThat(rig.recipes.photosNow()).isEmpty()
        assertThat(rig.photoFiles.file(task.id).exists()).isFalse()
    }

    @Test
    fun aPhotoWrittenAsShoppingStopsIsDeleted() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        val task = oldRecipe(rig)
        // Holds the lock from the page read until the file is written, then stops Shopping, as Settings would.
        rig.reader.onRead = {
            backgroundScope.launch {
                rig.lock.withLock {
                    while (!rig.photoFiles.file(task.id).exists()) yield()
                    rig.store.stop()
                }
            }
        }

        rig.intake.check()

        assertThat(rig.recipes.photosNow()).isEmpty()
        assertThat(rig.photoFiles.file(task.id).exists()).isFalse()
    }

    @Test
    fun aPagesRecipesAreAllWrittenBeforeAnyPhotoIsFetched() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto, recipe("Lentil soup", "Red lentils" to "250g").copy(photo = OTHER_PHOTO))
        rig.provider.recipeFromAPhone("", LINK)
        var atTheFirstPhoto: List<String>? = null
        rig.reader.onPhoto = {
            if (atTheFirstPhoto == null) atTheFirstPhoto = rig.recipes.recipesNow().map { it.title }
            yield()
        }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(atTheFirstPhoto).containsExactly("Bean stew", "Lentil soup").inOrder()
        assertThat(rig.reader.photoReads).isEqualTo(2)
    }

    @Test
    fun aWriteThatFailsMakesTheNextPassSweep() = runTest {
        val rig = connected()
        rig.intake.check()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        val task = oldRecipe(rig)
        rig.photoFiles.write("stray", byteArrayOf(1))
        // A folder where the photo's temporary file goes, so its write fails.
        File(rig.photoFiles.file(task.id).path + ".tmp").mkdirs()

        rig.intake.check()
        assertThat(logs()).contains("photo missed (WRITE)")
        assertThat(rig.photoFiles.file("stray").exists()).isTrue()

        rig.intake.check()
        assertThat(rig.photoFiles.file("stray").exists()).isFalse()
    }

    @Test
    fun anOldRecipeIsNotShownAsReading() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStewWithPhoto)
        rig.reader.photos[PHOTO] = png()
        oldRecipe(rig)
        var readingDuringTheRead: Set<String>? = null
        rig.reader.onRead = { readingDuringTheRead = rig.intake.reading.value }

        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(readingDuringTheRead).isEmpty()
    }

    @Test
    fun noLogLineCarriesAName() = runTest {
        val rig = connected()
        val secret = "https://secret.example/saffron-stew"
        val picture = "https://secret.example/saffron-stew.jpg"
        rig.reader.pages[secret] = found(recipe("Saffron stew", "Saffron" to "1 pinch").copy(photo = picture))
        rig.reader.photos[picture] = png()
        rig.provider.recipeFromAPhone("", secret)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(logs()).containsExactly("read 1", "taken in 1", "photos kept 1").inOrder()
        val logged = ShadowLog.getLogs().map { it.msg.orEmpty().lowercase() }
        assertThat(logged.filter { line -> listOf("saffron", "secret", "stew", ".jpg").any { it in line } }).isEmpty()
    }

    private fun guessed(recipe: PageRecipe) = recipe.copy(guessed = true)

    @Test
    fun aGuessedPageMarksItsRecipesNotChecked() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(guessed(beanStew), guessed(recipe("Flatbread", "Strong flour" to "500g")))
        val task = rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        val added = rig.onPhone().single { it.title == "Flatbread" }
        assertThat(rig.recipes.unchecked.first()).containsExactly(task.id, LINK, added.id, LINK)
    }

    @Test
    fun aDataPageMarksNothing() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(beanStew, recipe("Flatbread", "Strong flour" to "500g"))
        rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.onPhone()).hasSize(2)
        assertThat(rig.recipes.unchecked.first()).isEmpty()
    }

    @Test
    fun aRecipeReadAgainFromItsDataLosesItsMark() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(guessed(beanStew))
        val task = rig.provider.recipeFromAPhone("", LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()
        assertThat(rig.recipes.unchecked.first().keys).containsExactly(task.id)

        rig.reader.pages[LINK] = found(beanStew)
        rig.provider.editRecipeOnAPhone(task.id, LINK)
        advanceTimeBy(RECIPE_SETTLE_MS)
        rig.intake.check()

        assertThat(rig.onPhone().single().note).isEqualTo(beanStewNote)
        assertThat(rig.recipes.unchecked.first()).isEmpty()
    }

    @Test
    fun aMarkAfterShoppingStoppedIsNotKept() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(guessed(beanStew))
        rig.provider.recipeFromAPhone("", LINK)
        // Holds the lock from the page read until the note is written, then stops Shopping, as Settings would.
        rig.reader.onRead = {
            backgroundScope.launch {
                rig.lock.withLock {
                    while (rig.provider.calls.none { it.startsWith("write") }) yield()
                    rig.store.stop()
                }
            }
        }
        advanceTimeBy(RECIPE_SETTLE_MS)

        rig.intake.check()

        assertThat(rig.provider.calls.filter { it.startsWith("write") }).hasSize(1)
        assertThat(rig.recipes.unchecked.first()).isEmpty()
    }

    @Test
    fun aPhotoOnlyReadMarksNothing() = runTest {
        val rig = connected()
        rig.reader.pages[LINK] = found(guessed(beanStewWithPhoto))
        rig.reader.photos[PHOTO] = png()
        val task = oldRecipe(rig)

        rig.intake.check()

        assertThat(rig.reader.reads).isEqualTo(1)
        assertThat(rig.recipes.photosNow()[task.id]?.kept).isTrue()
        assertThat(rig.recipes.unchecked.first()).isEmpty()
    }

    @Test
    fun theSampleHouseholdsGnocchiIsNotChecked() = runTest {
        val rig = connected()
        val intake = RecipeIntake(rig.store, rig.recipes, rig.photoFiles, setOf(rig.provider), setOf(SampleRecipeReader(sampleHouseholdPages())), rig.lock, rig.clock)
        SAMPLE_RECIPES.forEach { (title, note) -> rig.provider.recipeFromAPhone(title, note) }
        advanceTimeBy(RECIPE_SETTLE_MS)

        intake.check()

        val gnocchi = rig.onPhone().single { it.title == "Tomato gnocchi bake" }
        assertThat(rig.recipes.unchecked.first()).containsExactly(gnocchi.id, "https://example.com/tomato-gnocchi-bake")
    }
}
