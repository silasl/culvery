package uk.co.siland.culvery.capability.shopping.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** The one connection (10 §4.5); [slot] is always 0. [health] is a `ShoppingHealth` name. */
@Entity(tableName = "shopping_connection")
data class ConnectionEntity(
    @PrimaryKey val slot: Int = 0,
    val id: String,
    val providerId: String,
    val label: String,
    val configJson: String,
    val health: String,
    val lastReadMillis: Long?,
    val lastHistoryMillis: Long?,
) {
    // The config holds the account's email, which shows on Settings only.
    override fun toString() = "ConnectionEntity(id=$id, providerId=$providerId, health=$health)"
}

/** An open item as last read; [position] is the order the provider gave, [changedAtMillis] when it last changed. */
@Entity(tableName = "shopping_item")
data class ItemEntity(
    @PrimaryKey val id: String,
    val text: String,
    val position: Int,
    val changedAtMillis: Long,
) {
    override fun toString() = "ItemEntity(id=$id, position=$position)"
}

/**
 * An unsent change, oldest first by [seq]. [kind] is a `QueuedKind` name. [itemId] is null for an add until it is
 * sent. [excludeIds] holds the ids (as text) an ADD must never match when it is looked for after an uncertain send.
 */
@Entity(tableName = "shopping_queue")
data class QueuedEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val kind: String,
    val clientKey: String,
    val itemId: String?,
    val text: String,
    val madeAtMillis: Long,
    val attempts: Int,
    val nextAtMillis: Long,
    val excludeIds: String? = null,
) {
    override fun toString() = "QueuedEntity(seq=$seq, kind=$kind, attempts=$attempts)"
}

/** What has been added before, by text key; kept when sharing stops. */
@Entity(tableName = "shopping_learned")
data class LearnedEntity(
    @PrimaryKey val key: String,
    val text: String,
    val count: Int,
    val lastMillis: Long,
    val countedMillis: Long,
) {
    override fun toString() = "LearnedEntity(count=$count, lastMillis=$lastMillis)"
}

/** An item id already counted for suggestions. */
@Entity(tableName = "shopping_seen")
data class SeenEntity(
    @PrimaryKey val id: String,
    val atMillis: Long,
)

/** A task of the Recipes list as last read; [position] is the order the source gave. */
@Entity(tableName = "recipe")
data class RecipeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val note: String,
    val position: Int,
    val changedAtMillis: Long,
) {
    override fun toString() = "RecipeEntity(id=$id, position=$position)"
}

/** A recipe whose page could not be read; [why] is a `PageFailure` name, [changedAtMillis] the task's change it was tried at. */
@Entity(tableName = "recipe_failure")
data class RecipeFailureEntity(
    @PrimaryKey val id: String,
    val why: String,
    val atMillis: Long,
    val changedAtMillis: Long,
)

/** A recipe's photo as tried: [link] is the recipe's link it was tried for, [kept] whether the file exists, [atMillis] when. */
@Entity(tableName = "recipe_photo")
data class RecipePhotoEntity(
    @PrimaryKey val id: String,
    val link: String,
    val kept: Boolean,
    val atMillis: Long,
) {
    override fun toString() = "RecipePhotoEntity(id=$id, kept=$kept, atMillis=$atMillis)"
}

/** A recipe read from its page's text and not yet checked by someone; [link] is the recipe's link it was read from. */
@Entity(tableName = "recipe_unchecked")
data class RecipeUncheckedEntity(
    @PrimaryKey val id: String,
    val link: String,
) {
    override fun toString() = "RecipeUncheckedEntity(id=$id)"
}

/** A recipe the house is cooking: the [link] it had when it joined and the needed `textKey`s in [keys], joined by `\n`. */
@Entity(tableName = "recipe_cooking")
data class RecipeCookingEntity(
    @PrimaryKey val id: String,
    val link: String?,
    val joinedAtMillis: Long,
    val keys: String,
) {
    override fun toString() = "RecipeCookingEntity(id=$id)"
}

/** How the Recipes list stands; [slot] is always 0. */
@Entity(tableName = "recipe_state")
data class RecipeStateEntity(
    @PrimaryKey val slot: Int = 0,
    val listGone: Boolean,
)

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipe ORDER BY position")
    fun recipes(): Flow<List<RecipeEntity>>

    @Query("SELECT * FROM recipe ORDER BY position")
    suspend fun recipesNow(): List<RecipeEntity>

    @Query("DELETE FROM recipe")
    suspend fun deleteRecipes()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipes(rows: List<RecipeEntity>)

    /** Keeps the row's place; the count is 0 when [id] is not there. */
    @Query("UPDATE recipe SET title = :title, note = :note, changedAtMillis = :changedAtMillis WHERE id = :id")
    suspend fun updateRecipe(id: String, title: String, note: String, changedAtMillis: Long): Int

    @Query(
        "INSERT INTO recipe (id, title, note, position, changedAtMillis) " +
            "SELECT :id, :title, :note, COALESCE(MAX(position), -1) + 1, :changedAtMillis FROM recipe",
    )
    suspend fun insertRecipeLast(id: String, title: String, note: String, changedAtMillis: Long)

    @Query("SELECT * FROM recipe_failure")
    fun failures(): Flow<List<RecipeFailureEntity>>

    @Query("SELECT * FROM recipe_failure")
    suspend fun failuresNow(): List<RecipeFailureEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putFailure(row: RecipeFailureEntity)

    @Query("DELETE FROM recipe_failure WHERE id = :id")
    suspend fun deleteFailure(id: String)

    @Query("DELETE FROM recipe_failure")
    suspend fun deleteFailures()

    @Query("SELECT * FROM recipe_photo")
    fun photos(): Flow<List<RecipePhotoEntity>>

    @Query("SELECT * FROM recipe_photo")
    suspend fun photosNow(): List<RecipePhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPhoto(row: RecipePhotoEntity)

    @Query("DELETE FROM recipe_photo")
    suspend fun deletePhotos()

    @Query("DELETE FROM recipe_photo WHERE id NOT IN (SELECT id FROM recipe)")
    suspend fun deletePhotosOfGoneRecipes()

    @Query("SELECT * FROM recipe_unchecked")
    fun unchecked(): Flow<List<RecipeUncheckedEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putUnchecked(row: RecipeUncheckedEntity)

    @Query("DELETE FROM recipe_unchecked WHERE id = :id")
    suspend fun deleteUnchecked(id: String)

    @Query("DELETE FROM recipe_unchecked")
    suspend fun deleteAllUnchecked()

    @Query("DELETE FROM recipe_unchecked WHERE id NOT IN (SELECT id FROM recipe)")
    suspend fun deleteUncheckedOfGoneRecipes()

    @Query("SELECT * FROM recipe_cooking ORDER BY joinedAtMillis, id")
    fun cooking(): Flow<List<RecipeCookingEntity>>

    @Query("SELECT * FROM recipe_cooking WHERE id = :id")
    suspend fun cookingRow(id: String): RecipeCookingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCooking(row: RecipeCookingEntity)

    @Query("DELETE FROM recipe_cooking WHERE id = :id")
    suspend fun deleteCooking(id: String)

    @Query("DELETE FROM recipe_cooking")
    suspend fun deleteAllCooking()

    @Query("DELETE FROM recipe_cooking WHERE id NOT IN (SELECT id FROM recipe)")
    suspend fun deleteCookingOfGoneRecipes()

    @Query("SELECT COUNT(*) FROM recipe WHERE id = :id")
    suspend fun recipeCount(id: String): Int

    @Query("SELECT * FROM recipe_state WHERE slot = 0")
    fun state(): Flow<RecipeStateEntity?>

    @Query("SELECT * FROM recipe_state WHERE slot = 0")
    suspend fun stateNow(): RecipeStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putState(row: RecipeStateEntity)

    @Query("DELETE FROM recipe_state")
    suspend fun deleteState()
}

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM shopping_connection WHERE slot = 0")
    fun connection(): Flow<ConnectionEntity?>

    @Query("SELECT * FROM shopping_connection WHERE slot = 0")
    suspend fun connectionNow(): ConnectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putConnection(row: ConnectionEntity)

    @Query("DELETE FROM shopping_connection")
    suspend fun deleteConnection()

    @Query("UPDATE shopping_connection SET providerId = :providerId, label = :label, configJson = :configJson WHERE id = :id")
    suspend fun updateConnection(id: String, providerId: String, label: String, configJson: String): Int

    @Query("UPDATE shopping_connection SET health = :health")
    suspend fun setHealth(health: String)

    @Query("UPDATE shopping_connection SET health = :health, lastReadMillis = :atMillis")
    suspend fun setRead(health: String, atMillis: Long)

    @Query("UPDATE shopping_connection SET lastHistoryMillis = :atMillis")
    suspend fun setHistoryRead(atMillis: Long)

    @Query("SELECT * FROM shopping_item ORDER BY position")
    fun items(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM shopping_item ORDER BY position")
    suspend fun itemsNow(): List<ItemEntity>

    @Query("DELETE FROM shopping_item")
    suspend fun deleteItems()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(rows: List<ItemEntity>)

    @Query("DELETE FROM shopping_item WHERE id = :id")
    suspend fun deleteItem(id: String)

    /** Above every other row; nothing when [id] is already there. */
    @Query(
        "INSERT OR IGNORE INTO shopping_item (id, text, position, changedAtMillis) " +
            "SELECT :id, :text, COALESCE(MIN(position), 0) - 1, :changedAtMillis FROM shopping_item",
    )
    suspend fun insertItemOnTop(id: String, text: String, changedAtMillis: Long)

    @Query("SELECT * FROM shopping_queue ORDER BY seq")
    fun queue(): Flow<List<QueuedEntity>>

    @Query("SELECT * FROM shopping_queue ORDER BY seq")
    suspend fun queueNow(): List<QueuedEntity>

    @Query("SELECT * FROM shopping_queue WHERE seq = :seq")
    suspend fun queued(seq: Long): QueuedEntity?

    @Insert
    suspend fun insertQueued(row: QueuedEntity): Long

    @Query("DELETE FROM shopping_queue WHERE seq = :seq")
    suspend fun deleteQueued(seq: Long)

    @Query("DELETE FROM shopping_queue")
    suspend fun deleteQueue()

    @Query("UPDATE shopping_queue SET itemId = :itemId WHERE clientKey = :clientKey AND seq > :after")
    suspend fun setItemIdAfter(clientKey: String, after: Long, itemId: String)

    @Query("UPDATE shopping_queue SET excludeIds = :excludeIds WHERE seq = :seq")
    suspend fun setExcluded(seq: Long, excludeIds: String?)

    @Query("UPDATE shopping_queue SET nextAtMillis = 0")
    suspend fun makeAllDue()

    @Query("UPDATE shopping_queue SET attempts = attempts + 1, nextAtMillis = :nextAtMillis WHERE seq = :seq")
    suspend fun markFailed(seq: Long, nextAtMillis: Long)

    @Query("SELECT * FROM shopping_learned")
    suspend fun allLearned(): List<LearnedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLearned(row: LearnedEntity)

    @Query("SELECT * FROM shopping_learned")
    fun learned(): Flow<List<LearnedEntity>>

    @Query("SELECT * FROM shopping_learned WHERE `key` = :key")
    suspend fun learnedRow(key: String): LearnedEntity?

    @Query("UPDATE shopping_learned SET lastMillis = MAX(lastMillis, :atMillis) WHERE `key` = :key")
    suspend fun touchLearned(key: String, atMillis: Long)

    @Query("DELETE FROM shopping_learned WHERE `key` = :key")
    suspend fun deleteLearned(key: String)

    @Query("DELETE FROM shopping_learned")
    suspend fun deleteAllLearned()

    /** Keeps the [max] best rows: highest count, then latest use, then key. */
    @Query(
        "DELETE FROM shopping_learned WHERE `key` NOT IN " +
            "(SELECT `key` FROM shopping_learned ORDER BY `count` DESC, lastMillis DESC, `key` ASC LIMIT :max)",
    )
    suspend fun trimLearned(max: Int)

    @Query("DELETE FROM shopping_learned WHERE lastMillis < :cutoffMillis")
    suspend fun pruneLearned(cutoffMillis: Long)

    @Query("DELETE FROM shopping_seen WHERE atMillis < :cutoffMillis")
    suspend fun pruneSeen(cutoffMillis: Long)

    /** Returns -1 when the id was already seen. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeenIfNew(row: SeenEntity): Long

    @Query("SELECT * FROM shopping_seen")
    suspend fun allSeen(): List<SeenEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeen(row: SeenEntity)
}

/** v2 adds the recipe tables, v3 the photo table, v4 the not-checked table and v5 the cooking table, by the hand-written migrations in Migrations.kt, as the calendar's migrations are. */
@Database(
    entities = [
        ConnectionEntity::class, ItemEntity::class, QueuedEntity::class, LearnedEntity::class, SeenEntity::class,
        RecipeEntity::class, RecipeFailureEntity::class, RecipeStateEntity::class, RecipePhotoEntity::class, RecipeUncheckedEntity::class,
        RecipeCookingEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class ShoppingDatabase : RoomDatabase() {
    abstract fun shoppingDao(): ShoppingDao

    abstract fun recipeDao(): RecipeDao
}
