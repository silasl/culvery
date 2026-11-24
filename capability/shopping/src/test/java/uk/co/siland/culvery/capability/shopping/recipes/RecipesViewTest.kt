package uk.co.siland.culvery.capability.shopping.recipes

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import uk.co.siland.culvery.capability.shopping.ShoppingActions
import uk.co.siland.culvery.capability.shopping.ShoppingHealth
import uk.co.siland.culvery.capability.shopping.ShoppingItem
import uk.co.siland.culvery.capability.shopping.ShoppingRig
import uk.co.siland.culvery.capability.shopping.ShoppingTestBase
import uk.co.siland.culvery.capability.shopping.ShoppingView
import uk.co.siland.culvery.capability.shopping.ShownItem
import uk.co.siland.culvery.core.plugin.textKey

/** 24 §5.6: what the list and a recipe's screen show of the tablet's copy. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class RecipesViewTest : ShoppingTestBase() {
    private val changed = Instant.ofEpochMilli(1_000)

    private fun task(id: String, title: String, note: String) = RecipeTask(id, title, note, changed)

    private class Wired(val rig: ShoppingRig, val view: RecipesView, val actions: ShoppingActions)

    private suspend fun TestScope.wired(): Wired {
        val rig = rig()
        rig.connect()
        val actions = rig.actions()
        val shopping = ShoppingView(rig.store, actions, setOf(rig.provider), backgroundScope)
        return Wired(rig, RecipesView(rig.recipes, rig.intake, shopping, rig.photoFiles, rig.lock, rig.clock), actions)
    }

    private suspend fun ShoppingRig.onTheList(vararg texts: String) =
        store.saveRead(texts.mapIndexed { i, text -> ShoppingItem("g$i", text, changed) }, ShoppingHealth.OK, clock.nowMillis())

    @Test
    fun eachStatusIsWorkedOut() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(
            listOf(
                task("r1", "Bean stew", "Butter beans (2 tins)"),
                task("r2", "Lentil soup", "https://example.com/lentil-soup"),
                task("r3", "Fish pie", "https://example.com/fish-pie"),
                task("r4", "Flapjack", "https://example.com/flapjack"),
                task("r5", "Toast", ""),
            ),
        )
        w.rig.recipes.failed("r3", PageFailure.CANT_REACH, changed.toEpochMilli(), 0)
        w.rig.recipes.failed("r4", PageFailure.NO_RECIPE, changed.toEpochMilli(), 0)

        val state = w.view.state.first { it.rows.size == 5 && it.rows[3].status != RecipeStatus.READING }

        assertThat(state.rows.map { it.status }).containsExactly(
            RecipeStatus.READY,
            RecipeStatus.READING,
            RecipeStatus.CANT_REACH,
            RecipeStatus.UNREADABLE,
            RecipeStatus.EMPTY,
        ).inOrder()
        assertThat(state.listGone).isFalse()
        val chilli = w.view.detail("r1").first()!!
        assertThat(chilli.status).isEqualTo(RecipeStatus.READY)
        assertThat(w.view.detail("r3").first()!!.site).isEqualTo("example.com")
    }

    @Test
    fun aLinkTitleShowsItsSite() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(
            listOf(
                task("r1", "https://www.example.com/bean-stew", ""),
                task("r2", " ", "https://www.example.com/lentil-soup"),
                task("r3", "Fish pie", "https://www.example.com/fish-pie"),
            ),
        )

        val rows = w.view.state.first { it.rows.size == 3 }.rows

        assertThat(rows.map { it.title }).containsExactly("example.com", "example.com", "Fish pie").inOrder()
        assertThat(rows.toString()).doesNotContain("Fish")
    }

    @Test
    fun anIngredientOpenOnTheListIsOnList() = runTest {
        val w = wired()
        w.rig.onTheList("CRÈME FRAÎCHE")
        w.rig.recipes.saveRead(
            listOf(task("r1", "Bean stew", "https://example.com/bean-stew\nServes 4\n\nButter beans (2 tins)\nCrème fraîche (200ml)\n\nCupboard:\nOlive oil")),
        )

        val detail = w.view.detail("r1").first { it?.toBuy?.any { line -> line.onList } == true }!!

        assertThat(detail.toBuy.map { it.name to it.onList }).containsExactly("Butter beans" to false, "Crème fraîche" to true).inOrder()
        assertThat(detail.toBuy.map { it.amount }).containsExactly("2 tins", "200ml").inOrder()
        assertThat(detail.cupboard.map { it.name to it.onList }).containsExactly("Olive oil" to false)
        assertThat(detail.serves).isEqualTo("Serves 4")
        assertThat(detail.title).isEqualTo("Bean stew")
        assertThat(detail.toString()).doesNotContain("Bean")
        assertThat(detail.toBuy.toString()).doesNotContain("Butter")
    }

    @Test
    fun aTickedOffItemIsNotOnList() = runTest {
        val w = wired()
        w.rig.onTheList("Butter beans")
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)")))
        w.view.detail("r1").first { it?.toBuy?.single()?.onList == true }

        w.actions.tick(w.rig.store.itemsNow().single().let { ShownItem(it.id, it.text, ticked = false, queued = false) })

        assertThat(w.view.detail("r1").first { it?.toBuy?.single()?.onList == false }).isNotNull()
    }

    @Test
    fun neededIsTheTickedLinesAndTheToBuyLinesAlreadyOnTheList() {
        fun line(name: String, onList: Boolean = false) = RecipeLine(name, "", onList, name.lowercase())
        val detail = RecipeDetail(
            "r1", "Bean stew", null, null, RecipeStatus.READY,
            toBuy = listOf(line("Butter beans"), line("Leeks", onList = true), line("Crème fraîche")),
            cupboard = listOf(line("Olive oil"), line("Salt", onList = true)),
            unchecked = false,
            cooking = false,
        )

        assertThat(detail.needed(setOf("butter beans", "olive oil", "salt"))).containsExactly("butter beans", "olive oil", "leeks")
    }

    @Test
    fun tickedIsTheChosenLinesNotOnTheListInTheRecipesOrder() {
        fun line(name: String, onList: Boolean = false) = RecipeLine(name, "", onList, name.lowercase())
        val detail = RecipeDetail(
            "r1", "Bean stew", null, null, RecipeStatus.READY,
            toBuy = listOf(line("Butter beans"), line("Leeks", onList = true), line("Crème fraîche")),
            cupboard = listOf(line("Olive oil"), line("Salt")),
            unchecked = false,
            cooking = false,
        )

        val ticked = detail.ticked(setOf("salt", "leeks", "butter beans", "thyme"))

        assertThat(ticked.map { it.name }).containsExactly("Butter beans", "Salt").inOrder()
        assertThat(detail.ticked(emptySet())).isEmpty()
    }

    @Test
    fun theDetailGoesNullWhenTheRecipeGoes() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)")))
        assertThat(w.view.detail("r1").first()).isNotNull()

        w.rig.recipes.saveRead(emptyList())

        assertThat(w.view.detail("r1").first()).isNull()
    }

    private val link = "https://www.example.com/bean-stew"

    @Test
    fun aRowCarriesItsDetails() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nServes 4\n\nButter beans (2 tins)\nLeeks (2)\n\nCupboard:\nOlive oil")))

        val row = w.view.state.first { it.rows.size == 1 }.rows.single()

        assertThat(row.serves).isEqualTo("Serves 4")
        assertThat(row.toBuy).isEqualTo(2)
        assertThat(row.site).isEqualTo("example.com")
    }

    @Test
    fun aRowsPhotoIsItsFileOnlyWhenKept() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nButter beans (2 tins)"), task("r2", "Lentil soup", "$link-2\nLentils (1 bag)")))
        w.rig.recipes.putPhoto("r1", link, kept = true, atMillis = 5)
        w.rig.recipes.putPhoto("r2", "$link-2", kept = false, atMillis = 5)

        val rows = w.view.state.first { it.rows.size == 2 && it.rows[0].photo != null }.rows

        assertThat(rows[0].photo).isEqualTo(w.rig.photoFiles.file("r1"))
        assertThat(rows[1].photo).isNull()
        assertThat(rows.toString()).doesNotContain("photo")
    }

    @Test
    fun aRowWhoseLinkChangedHasNoPhoto() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nButter beans (2 tins)")))
        w.rig.recipes.putPhoto("r1", "https://www.example.com/old-link", kept = true, atMillis = 5)

        assertThat(w.view.state.first { it.rows.size == 1 }.rows.single().photo).isNull()
    }

    @Test
    fun aRecipeIsNotCheckedOnlyForTheLinkItWasReadFrom() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(
            listOf(
                task("r1", "Bean stew", "$link\nButter beans (2 tins)"),
                task("r2", "Lentil soup", "$link-2\nLentils (1 bag)"),
                task("r3", "Fish pie", "Cod (2)"),
            ),
        )
        w.rig.recipes.markUnchecked("r1", link)
        w.rig.recipes.markUnchecked("r2", "https://www.example.com/old-link")
        w.rig.recipes.markUnchecked("r3", link)

        val rows = w.view.state.first { it.rows.size == 3 && it.rows[0].unchecked }.rows

        assertThat(rows.map { it.unchecked }).containsExactly(true, false, false).inOrder()
        assertThat(w.view.detail("r1").first()!!.unchecked).isTrue()
        assertThat(w.view.detail("r2").first()!!.unchecked).isFalse()
        assertThat(rows.toString()).doesNotContain("unchecked")
    }

    @Test
    fun markCheckedClearsTheMark() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nButter beans (2 tins)")))
        w.rig.recipes.markUnchecked("r1", link)
        w.view.detail("r1").first { it?.unchecked == true }

        w.view.markChecked("r1")

        assertThat(w.view.detail("r1").first()!!.unchecked).isFalse()
        assertThat(w.view.state.first().rows.single().unchecked).isFalse()
        assertThat(w.rig.recipes.unchecked.first()).isEmpty()
    }

    @Test
    fun aTypedRecipeHasNoSite() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)")))

        val row = w.view.state.first { it.rows.size == 1 }.rows.single()

        assertThat(row.site).isNull()
        assertThat(row.serves).isNull()
        assertThat(row.toBuy).isEqualTo(1)
    }

    @Test
    fun aRecipeNamedByItsSiteHasNoSiteLine() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "$link", ""), task("r2", "Bean stew", link)))

        val rows = w.view.state.first { it.rows.size == 2 }.rows

        assertThat(rows[0].title).isEqualTo("example.com")
        assertThat(rows[0].site).isNull()
        assertThat(rows[1].site).isEqualTo("example.com")
    }

    private suspend fun Wired.awaitStillToBuy(n: Int?) {
        view.state.first { it.rows.single().stillToBuy == n }
    }

    private suspend fun Wired.stew(needs: Set<String> = setOf("butter beans", "leeks")) {
        rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nButter beans (2 tins)\nLeeks (2)")))
        view.cook("r1", needs)
    }

    @Test
    fun aCookingRowCountsItsNeededItemsOpenOnTheList() = runTest {
        val w = wired()
        w.rig.onTheList("Leeks")
        w.stew()

        w.awaitStillToBuy(1)
        w.rig.onTheList("Leeks", "Butter beans")
        w.awaitStillToBuy(2)
    }

    @Test
    fun aCookingRowCountsEverythingItNeedsUntilTheListIsKnown() = runTest {
        val rig = rig()
        val actions = rig.actions()
        val shopping = ShoppingView(rig.store, actions, setOf(rig.provider), backgroundScope)
        val w = Wired(rig, RecipesView(rig.recipes, rig.intake, shopping, rig.photoFiles, rig.lock, rig.clock), actions)
        assertThat(shopping.state.value).isNull()
        w.stew()

        w.awaitStillToBuy(2)
    }

    @Test
    fun aCookingRowCountsItemsWhoseAddIsStillQueued() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nLeeks (2)")))
        w.actions.addFromRecipe(listOf("Leeks"))
        w.view.cook("r1", setOf(textKey("Leeks")))

        w.awaitStillToBuy(1)
    }

    @Test
    fun aSharedItemCountsForBothRecipesAndTickingItDropsBoth() = runTest {
        val w = wired()
        w.rig.onTheList("Leeks")
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nLeeks (2)"), task("r2", "Lentil soup", "$link-2\nLeeks (1)")))
        w.view.cook("r1", setOf("leeks"))
        w.view.cook("r2", setOf("leeks"))
        w.view.state.first { s -> s.rows.size == 2 && s.rows.all { it.stillToBuy == 1 } }

        w.actions.tick(w.rig.store.itemsNow().single().let { ShownItem(it.id, it.text, ticked = false, queued = false) })

        assertThat(w.view.state.first { s -> s.rows.all { it.stillToBuy == 0 } }.rows).hasSize(2)
    }

    @Test
    fun anItemDeletedNoLongerCounts() = runTest {
        val w = wired()
        w.rig.onTheList("Leeks", "Butter beans")
        w.stew()
        w.view.state.first { it.rows.single().stillToBuy == 2 }

        w.rig.onTheList("Leeks")

        w.awaitStillToBuy(1)
    }

    @Test
    fun aSameNamedItemPutBackCountsAgain() = runTest {
        val w = wired()
        w.rig.onTheList("Leeks")
        w.stew(setOf("leeks"))
        w.rig.onTheList()
        w.view.state.first { it.rows.single().stillToBuy == 0 }

        w.rig.onTheList("LEEKS")

        w.awaitStillToBuy(1)
    }

    @Test
    fun cookingRowsComeFirstOldestFirst() = runTest {
        val w = wired()
        w.rig.onTheList("Cod", "Lentils")
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)"), task("r2", "Lentil soup", "Lentils (1 bag)"), task("r3", "Fish pie", "Cod (2)")))
        w.view.cook("r3", setOf("cod"))
        testScheduler.advanceTimeBy(10)
        w.view.cook("r2", setOf("lentils"))

        val rows = w.view.state.first { s -> s.rows.count { it.stillToBuy != null } == 2 }.rows

        assertThat(rows.map { it.id }).containsExactly("r3", "r2", "r1").inOrder()
        assertThat(rows.map { it.stillToBuy }).containsExactly(1, 1, null).inOrder()
    }

    @Test
    fun aRecipeWhoseLinkChangedIsNotCooking() = runTest {
        val w = wired()
        w.stew()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link-2\nButter beans (2 tins)")))

        w.view.state.first { it.rows.single().toBuy == 1 }
        w.awaitStillToBuy(null)
        assertThat(w.view.detail("r1").first()!!.cooking).isFalse()
    }

    @Test
    fun aCookingRecipeThatIsNotReadyHasNoCountAndKeepsItsPlace() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)"), task("r2", "Fish pie", "Cod (2)")))
        w.view.cook("r2", setOf("cod"))
        w.view.state.first { s -> s.rows.map { it.id } == listOf("r2", "r1") }
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)"), task("r2", "Fish pie", "")))

        val rows = w.view.state.first { s -> s.rows.last().status == RecipeStatus.EMPTY }.rows

        assertThat(rows.map { it.id }).containsExactly("r1", "r2").inOrder()
        assertThat(rows.map { it.stillToBuy }).containsExactly(null, null).inOrder()
    }

    @Test
    fun aTypedRecipeCanCook() = runTest {
        val w = wired()
        w.rig.onTheList("Butter beans")
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)")))

        w.view.cook("r1", setOf("butter beans"))

        assertThat(w.rig.recipes.cooking.first().single().link).isNull()
        w.awaitStillToBuy(1)
    }

    @Test
    fun cookedThenRestoreBringsItBack() = runTest {
        val w = wired()
        w.rig.onTheList("Butter beans", "Leeks")
        w.stew()

        val row = w.view.cooked("r1")!!
        assertThat(w.view.state.first { it.rows.single().stillToBuy == null }.rows).hasSize(1)
        w.view.restoreCooking(row)

        w.awaitStillToBuy(2)
        assertThat(w.rig.recipes.cooking.first().single()).isEqualTo(row)
    }

    @Test
    fun restoreAfterTheRecipeWentDoesNothing() = runTest {
        val w = wired()
        w.stew()
        val row = w.view.cooked("r1")!!
        w.rig.recipes.saveRead(emptyList())

        w.view.restoreCooking(row)

        assertThat(w.rig.recipes.cooking.first()).isEmpty()
    }

    @Test
    fun cookingARecipeThatIsGoneDoesNothing() = runTest {
        val w = wired()

        w.view.cook("r1", setOf("leeks"))

        assertThat(w.rig.recipes.cooking.first()).isEmpty()
    }

    @Test
    fun theDetailSaysWhetherItIsCooking() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nButter beans (2 tins)")))
        assertThat(w.view.detail("r1").first()!!.cooking).isFalse()

        w.view.cook("r1", setOf("butter beans"))

        assertThat(w.view.detail("r1").first { it?.cooking == true }).isNotNull()
    }

    @Test
    fun aRowNotCookingHasNoCount() = runTest {
        val w = wired()
        w.rig.onTheList("Butter beans")
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "$link\nButter beans (2 tins)")))

        assertThat(w.view.state.first { it.rows.size == 1 }.rows.single().stillToBuy).isNull()
    }
}
