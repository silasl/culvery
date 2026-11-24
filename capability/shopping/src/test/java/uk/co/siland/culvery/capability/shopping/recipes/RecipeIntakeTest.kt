package uk.co.siland.culvery.capability.shopping.recipes

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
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

/** 24 §5.2: a link sent from a phone is read once it has settled, written back only if no one changed it, and kept on the tablet. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class RecipeIntakeTest : ShoppingTestBase() {
    @Before
    fun clearLogs() = ShadowLog.clear()

    private fun recipe(name: String, vararg ingredients: Pair<String, String>) =
        PageRecipe(name, "4", ingredients.map { (n, amount) -> ReadIngredient(n, amount) }, null)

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
        assertThat(logs()).containsExactly("read 1", "taken in 1").inOrder()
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

        assertThat(rig.reader.reads).isEqualTo(0)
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
            var reads = 0

            override suspend fun read(link: String): PageRead {
                reads++
                return PageRead.Failed(PageFailure.CANT_REACH)
            }

            override suspend fun photo(address: String): ByteArray? = null
        }
        val intake = RecipeIntake(rig.store, rig.recipes, setOf(rig.provider), setOf(web, SampleRecipeReader(sampleHouseholdPages())), rig.lock, rig.clock)
        SAMPLE_RECIPES.forEach { (title, note) -> rig.provider.recipeFromAPhone(title, note) }
        advanceTimeBy(RECIPE_SETTLE_MS)

        intake.check()

        assertThat(web.reads).isEqualTo(0)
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
}
