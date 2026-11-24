package uk.co.siland.culvery.capability.shopping.recipes

import androidx.room.withTransaction
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import uk.co.siland.culvery.capability.shopping.db.RecipeEntity
import uk.co.siland.culvery.capability.shopping.db.RecipeFailureEntity
import uk.co.siland.culvery.capability.shopping.db.RecipePhotoEntity
import uk.co.siland.culvery.capability.shopping.db.RecipeStateEntity
import uk.co.siland.culvery.capability.shopping.db.RecipeUncheckedEntity
import uk.co.siland.culvery.capability.shopping.db.ShoppingDatabase

/** A recipe's page that could not be read, and the task's change it was tried at. */
data class RecipeFailure(val why: PageFailure, val atMillis: Long, val changedAtMillis: Long)

/** The photo tried for a recipe's [link], whether a file was [kept], and when. */
data class RecipePhoto(val link: String, val kept: Boolean, val atMillis: Long) {
    override fun toString() = "RecipePhoto(kept=$kept, atMillis=$atMillis)"

    /** Whether a file is kept for a recipe whose link is now [link]; a photo tried for another link counts as none. */
    fun keptFor(link: String?): Boolean = kept && this.link == link
}

/** The tablet's copy of the Recipes list, in shopping.db. As with `ShoppingStore`, its callers hold `ShoppingLock`. */
@Singleton
class RecipeStore @Inject constructor(private val db: ShoppingDatabase) {
    private val dao = db.recipeDao()

    val recipes: Flow<List<RecipeTask>> = dao.recipes().map { rows -> rows.map { it.toTask() } }

    suspend fun recipesNow(): List<RecipeTask> = dao.recipesNow().map { it.toTask() }

    /** Replaces the copy only when it differs (as `ShoppingStore.saveRead`), clears listGone, drops failures whose task is gone or has changed, and the photos and marks of tasks gone. */
    suspend fun saveRead(recipes: List<RecipeTask>) = db.withTransaction {
        if (recipesNow() != recipes) {
            dao.deleteRecipes()
            dao.insertRecipes(
                recipes.mapIndexed { position, task -> RecipeEntity(task.id, task.title, task.note, position, task.changedAt.toEpochMilli()) },
            )
        }
        val changedAt = recipes.associate { it.id to it.changedAt.toEpochMilli() }
        for (failure in dao.failuresNow()) {
            if (changedAt[failure.id] != failure.changedAtMillis) dao.deleteFailure(failure.id)
        }
        dao.deletePhotosOfGoneRecipes()
        dao.deleteUncheckedOfGoneRecipes()
        if (dao.stateNow()?.listGone == true) dao.putState(RecipeStateEntity(listGone = false))
    }

    /** One task written or added by the wall: kept in place, or put last. */
    suspend fun put(recipe: RecipeTask) = db.withTransaction {
        val changedAt = recipe.changedAt.toEpochMilli()
        if (dao.updateRecipe(recipe.id, recipe.title, recipe.note, changedAt) == 0) {
            dao.insertRecipeLast(recipe.id, recipe.title, recipe.note, changedAt)
        }
    }

    val failures: Flow<Map<String, RecipeFailure>> = dao.failures().map { rows -> rows.toFailures() }

    suspend fun failuresNow(): Map<String, RecipeFailure> = dao.failuresNow().toFailures()

    suspend fun failed(id: String, why: PageFailure, changedAtMillis: Long, atMillis: Long) =
        dao.putFailure(RecipeFailureEntity(id, why.name, atMillis, changedAtMillis))

    suspend fun clearFailure(id: String) = dao.deleteFailure(id)

    val photos: Flow<Map<String, RecipePhoto>> = dao.photos().map { rows -> rows.toPhotos() }

    suspend fun photosNow(): Map<String, RecipePhoto> = dao.photosNow().toPhotos()

    suspend fun putPhoto(id: String, link: String, kept: Boolean, atMillis: Long) = dao.putPhoto(RecipePhotoEntity(id, link, kept, atMillis))

    /** The recipes read from a page's text and not yet checked, by id, with the link each was read from. */
    val unchecked: Flow<Map<String, String>> = dao.unchecked().map { rows -> rows.associate { it.id to it.link } }

    suspend fun markUnchecked(id: String, link: String) = dao.putUnchecked(RecipeUncheckedEntity(id, link))

    suspend fun markChecked(id: String) = dao.deleteUnchecked(id)

    val listGone: Flow<Boolean> = dao.state().map { it?.listGone ?: false }.distinctUntilChanged()

    /** Marks the Recipes list gone; true if it wasn't already. */
    suspend fun setListGone(): Boolean = db.withTransaction {
        val newly = dao.stateNow()?.listGone != true
        if (newly) dao.putState(RecipeStateEntity(listGone = true))
        newly
    }
}

private fun RecipeEntity.toTask() = RecipeTask(id, title, note, Instant.ofEpochMilli(changedAtMillis))

private fun List<RecipePhotoEntity>.toPhotos() = associate { it.id to RecipePhoto(it.link, it.kept, it.atMillis) }

private fun List<RecipeFailureEntity>.toFailures() =
    associate { it.id to RecipeFailure(PageFailure.valueOf(it.why), it.atMillis, it.changedAtMillis) }
