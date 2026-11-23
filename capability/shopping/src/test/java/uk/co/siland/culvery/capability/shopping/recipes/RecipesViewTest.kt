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
        return Wired(rig, RecipesView(rig.recipes, rig.intake, shopping), actions)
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
            0,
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
            0,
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
            0,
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
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)")), 0)
        w.view.detail("r1").first { it?.toBuy?.single()?.onList == true }

        w.actions.tick(w.rig.store.itemsNow().single().let { ShownItem(it.id, it.text, ticked = false, queued = false) })

        assertThat(w.view.detail("r1").first { it?.toBuy?.single()?.onList == false }).isNotNull()
    }

    @Test
    fun tickedIsTheChosenLinesNotOnTheListInTheRecipesOrder() {
        fun line(name: String, onList: Boolean = false) = RecipeLine(name, "", onList, name.lowercase())
        val detail = RecipeDetail(
            "r1", "Bean stew", null, null, RecipeStatus.READY,
            toBuy = listOf(line("Butter beans"), line("Leeks", onList = true), line("Crème fraîche")),
            cupboard = listOf(line("Olive oil"), line("Salt")),
        )

        val ticked = detail.ticked(setOf("salt", "leeks", "butter beans", "thyme"))

        assertThat(ticked.map { it.name }).containsExactly("Butter beans", "Salt").inOrder()
        assertThat(detail.ticked(emptySet())).isEmpty()
    }

    @Test
    fun theDetailGoesNullWhenTheRecipeGoes() = runTest {
        val w = wired()
        w.rig.recipes.saveRead(listOf(task("r1", "Bean stew", "Butter beans (2 tins)")), 0)
        assertThat(w.view.detail("r1").first()).isNotNull()

        w.rig.recipes.saveRead(emptyList(), 0)

        assertThat(w.view.detail("r1").first()).isNull()
    }
}
