package uk.co.siland.culvery.capability.shopping.recipes

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import uk.co.siland.culvery.capability.shopping.ShoppingView
import uk.co.siland.culvery.core.plugin.textKey

enum class RecipeStatus { READY, READING, UNREADABLE, CANT_REACH, EMPTY }

data class RecipeRow(val id: String, val title: String, val status: RecipeStatus) {
    override fun toString() = "RecipeRow(id=$id, status=$status)"
}

data class RecipesState(val rows: List<RecipeRow>, val listGone: Boolean)

/** One ingredient as a recipe's screen shows it; [onList] when it is open on the shopping list already. */
data class RecipeLine(val name: String, val amount: String, val onList: Boolean) {
    override fun toString() = "RecipeLine(onList=$onList)"
}

/** [serves] is the note's "Serves" line; [site] is the link's site, for the can't-reach line. */
data class RecipeDetail(
    val id: String,
    val title: String,
    val serves: String?,
    val site: String?,
    val status: RecipeStatus,
    val toBuy: List<RecipeLine>,
    val cupboard: List<RecipeLine>,
) {
    override fun toString() = "RecipeDetail(id=$id, status=$status, toBuy=${toBuy.size}, cupboard=${cupboard.size})"
}

/** The tablet's copy of the recipes as the list and a recipe's screen show them (24 §5.6). */
@Singleton
class RecipesView @Inject constructor(
    private val recipes: RecipeStore,
    private val intake: RecipeIntake,
    private val shopping: ShoppingView,
) {
    val state: Flow<RecipesState> = combine(recipes.recipes, recipes.failures, intake.reading, recipes.listGone) { tasks, failures, reading, gone ->
        RecipesState(
            tasks.map { task ->
                val note = parseNote(task.title, task.note)
                RecipeRow(task.id, titleOf(task, note), statusOf(task.id, note, failures[task.id], reading))
            },
            gone,
        )
    }.distinctUntilChanged()

    /** [id]'s screen; null once the recipe is gone. */
    fun detail(id: String): Flow<RecipeDetail?> = combine(recipes.recipes, recipes.failures, intake.reading, shopping.state) { tasks, failures, reading, list ->
        val task = tasks.firstOrNull { it.id == id } ?: return@combine null
        val note = parseNote(task.title, task.note)
        val open = list?.items.orEmpty().filter { !it.ticked }.mapTo(HashSet()) { textKey(it.text) }
        val (cupboard, toBuy) = note.ingredients.map { it to RecipeLine(it.name, it.amount, textKey(it.name) in open) }.partition { it.first.cupboard }
        RecipeDetail(
            id = task.id,
            title = titleOf(task, note),
            serves = note.serves,
            site = note.link?.let(::siteOf),
            status = statusOf(task.id, note, failures[task.id], reading),
            toBuy = toBuy.map { it.second },
            cupboard = cupboard.map { it.second },
        )
    }.distinctUntilChanged()
}

/** The task's title, or its link's site when the title is blank or is the link. */
private fun titleOf(task: RecipeTask, note: RecipeNote): String {
    val typed = task.title.trim()
    val isLink = typed.isEmpty() || linkIn(typed) == typed
    return if (isLink) note.link?.let(::siteOf) ?: typed else typed
}

private fun statusOf(id: String, note: RecipeNote, failure: RecipeFailure?, reading: Set<String>): RecipeStatus = when {
    note.ingredients.isNotEmpty() -> RecipeStatus.READY
    note.link == null -> RecipeStatus.EMPTY
    id in reading || failure == null -> RecipeStatus.READING
    failure.why == PageFailure.CANT_REACH -> RecipeStatus.CANT_REACH
    else -> RecipeStatus.UNREADABLE
}
