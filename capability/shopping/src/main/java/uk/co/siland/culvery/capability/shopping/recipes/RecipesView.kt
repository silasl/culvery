package uk.co.siland.culvery.capability.shopping.recipes

import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import uk.co.siland.culvery.capability.shopping.ShoppingLock
import uk.co.siland.culvery.capability.shopping.ShoppingView
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.textKey

enum class RecipeStatus { READY, READING, UNREADABLE, CANT_REACH, EMPTY }

/** A card on the list: [serves] is the note's Serves line, [toBuy] the lines to buy, [photo] the kept picture's file when there is one, [unchecked] when it was read from its page's text and no one has checked it, [stillToBuy] how many of the items it is cooking for are open on the list now (null when it is not cooking). */
data class RecipeRow(
    val id: String,
    val title: String,
    val status: RecipeStatus,
    val serves: String?,
    val toBuy: Int,
    val site: String?,
    val photo: File?,
    val unchecked: Boolean,
    val stillToBuy: Int?,
) {
    override fun toString() = "RecipeRow(id=$id, status=$status)"
}

data class RecipesState(val rows: List<RecipeRow>, val listGone: Boolean)

/** One ingredient as a recipe's screen shows it; [onList] when it is open on the shopping list already, [key] its name's `textKey`. */
data class RecipeLine(val name: String, val amount: String, val onList: Boolean, val key: String) {
    override fun toString() = "RecipeLine(onList=$onList)"
}

/** [serves] is the note's "Serves" line; [site] is the link's site, for the can't-reach line; [unchecked] as [RecipeRow.unchecked], [cooking] when the house is cooking it. */
data class RecipeDetail(
    val id: String,
    val title: String,
    val serves: String?,
    val site: String?,
    val status: RecipeStatus,
    val toBuy: List<RecipeLine>,
    val cupboard: List<RecipeLine>,
    val unchecked: Boolean,
    val cooking: Boolean,
) {
    override fun toString() = "RecipeDetail(id=$id, status=$status, toBuy=${toBuy.size}, cupboard=${cupboard.size})"
}

/** The lines [chosen] ticks and Add would add, in the recipe's order: a line open on the list already is never one. */
internal fun RecipeDetail.ticked(chosen: Set<String>): List<RecipeLine> = (toBuy + cupboard).filter { !it.onList && it.key in chosen }

/** The tablet's copy of the recipes as the list and a recipe's screen show them (24 §5.6). */
@Singleton
class RecipesView @Inject constructor(
    private val recipes: RecipeStore,
    private val intake: RecipeIntake,
    private val shopping: ShoppingView,
    private val photoFiles: RecipePhotoFiles,
    private val lock: ShoppingLock,
    private val clock: WallClock,
) {
    // Only the kept rows, so a miss written during a pass re-derives nothing.
    private val keptPhotos: Flow<Map<String, RecipePhoto>> = recipes.photos.map { rows -> rows.filterValues { it.kept } }.distinctUntilChanged()

    // The keys of the open items, so a change elsewhere on the list doesn't re-parse the note.
    private val openKeys: Flow<Set<String>> = shopping.state
        .map { list -> list?.items.orEmpty().filter { !it.ticked }.mapTo(HashSet()) { textKey(it.text) } }
        .distinctUntilChanged()

    private val marks: Flow<Triple<Map<String, String>, List<Cooking>, Set<String>>> = combine(recipes.unchecked, recipes.cooking, openKeys, ::Triple)

    private val tasksAndMarks: Flow<Pair<List<RecipeTask>, Triple<Map<String, String>, List<Cooking>, Set<String>>>> = combine(recipes.recipes, marks, ::Pair)

    val state: Flow<RecipesState> = combine(tasksAndMarks, recipes.failures, intake.reading, recipes.listGone, keptPhotos) { (tasks, marks), failures, reading, gone, photos ->
        val (unchecked, cooking, open) = marks
        val joined = cooking.associateBy { it.id }
        val rows = tasks.map { task ->
            val note = parseNote(task.title, task.note)
            val site = note.site()
            val title = titleOf(task, site)
            RecipeRow(
                task.id, title, statusOf(task.id, note, failures[task.id], reading),
                serves = note.serves, toBuy = note.ingredients.count { !it.cupboard }, site = site?.takeIf { it != title },
                photo = if (photos[task.id]?.keptFor(note.link) == true) photoFiles.file(task.id) else null,
                unchecked = isUnchecked(task.id, note, unchecked),
                stillToBuy = joined[task.id]?.takeIf { it.link == note.link }?.needs?.count { it in open },
            )
        }
        val (cookingRows, rest) = rows.partition { it.stillToBuy != null }
        RecipesState(cookingRows.sortedBy { joined.getValue(it.id).joinedAtMillis } + rest, gone)
    }.distinctUntilChanged()

    /** [id]'s screen; null once the recipe is gone. */
    fun detail(id: String): Flow<RecipeDetail?> = combine(recipes.recipes, recipes.failures, intake.reading, openKeys, combine(recipes.unchecked, recipes.cooking, ::Pair)) { tasks, failures, reading, open, (unchecked, cooking) ->
        val task = tasks.firstOrNull { it.id == id } ?: return@combine null
        val note = parseNote(task.title, task.note)
        val cupboard = note.ingredients.filter { it.cupboard }
        val site = note.site()
        RecipeDetail(
            id = task.id,
            title = titleOf(task, site),
            serves = note.serves,
            site = site,
            status = statusOf(task.id, note, failures[task.id], reading),
            toBuy = note.toBuy().map { it.lineFor(open) },
            cupboard = cupboard.map { it.lineFor(open) },
            unchecked = isUnchecked(task.id, note, unchecked),
            cooking = cooking.any { it.id == task.id && it.link == note.link },
        )
    }.distinctUntilChanged()

    /** Clears [id]'s not-checked mark. */
    suspend fun markChecked(id: String) = lock.withLock { recipes.markChecked(id) }

    /** Joins [id] to Cooking with the link its note has now; does nothing once the recipe is gone. */
    suspend fun cook(id: String, needs: Set<String>) = lock.withLock {
        val task = recipes.recipesNow().firstOrNull { it.id == id } ?: return@withLock
        recipes.cook(id, parseNote(task.title, task.note).link, needs, clock.nowMillis())
    }

    /** Takes [id] off Cooking and returns what it was, for [restoreCooking]. */
    suspend fun cooked(id: String): Cooking? = lock.withLock { recipes.cooked(id) }

    suspend fun restoreCooking(row: Cooking) = lock.withLock { recipes.restoreCooking(row) }
}

/** A mark counts only for the link the recipe was read from. */
private fun isUnchecked(id: String, note: RecipeNote, unchecked: Map<String, String>): Boolean = note.link != null && unchecked[id] == note.link

private fun RecipeNote.toBuy() = ingredients.filter { !it.cupboard }

private fun RecipeNote.site() = link?.let(::siteOf)

private fun Ingredient.lineFor(open: Set<String>): RecipeLine {
    val key = textKey(name)
    return RecipeLine(name, amount, key in open, key)
}

/** The task's title, or its link's site when the title is blank or is the link. */
private fun titleOf(task: RecipeTask, site: String?): String {
    val typed = task.title.trim()
    return if (isBlankOrLink(typed)) site ?: typed else typed
}

private fun statusOf(id: String, note: RecipeNote, failure: RecipeFailure?, reading: Set<String>): RecipeStatus = when {
    note.ingredients.isNotEmpty() -> RecipeStatus.READY
    note.link == null -> RecipeStatus.EMPTY
    id in reading || failure == null -> RecipeStatus.READING
    failure.why == PageFailure.CANT_REACH -> RecipeStatus.CANT_REACH
    else -> RecipeStatus.UNREADABLE
}
