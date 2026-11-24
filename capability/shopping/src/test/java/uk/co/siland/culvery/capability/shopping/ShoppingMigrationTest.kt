package uk.co.siland.culvery.capability.shopping

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.co.siland.culvery.capability.shopping.db.ALL_MIGRATIONS
import uk.co.siland.culvery.capability.shopping.db.SHOPPING_MIGRATION_1_2
import uk.co.siland.culvery.capability.shopping.db.SHOPPING_MIGRATION_2_3
import uk.co.siland.culvery.capability.shopping.db.SHOPPING_MIGRATION_3_4
import uk.co.siland.culvery.capability.shopping.db.SHOPPING_MIGRATION_4_5
import uk.co.siland.culvery.capability.shopping.db.ShoppingDatabase
import uk.co.siland.culvery.capability.shopping.recipes.RecipePhoto
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStore
import uk.co.siland.culvery.core.plugin.Connection

/** Drives MigrationTestHelper with the framework SQLite driver, for the Windows path reason `CalendarMigrationTest` gives. */
@RunWith(AndroidJUnit4::class)
class ShoppingMigrationTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val file get() = context.getDatabasePath("shopping-migration-test.db")

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), file, AndroidSQLiteDriver(), ShoppingDatabase::class)

    @Test
    fun oneToTwoKeepsTheListAndAddsTheRecipeTables() = runTest {
        file.parentFile?.mkdirs()
        file.delete()

        val v1 = helper.createDatabase(1)
        v1.execSQL(
            "INSERT INTO shopping_connection (slot, id, providerId, label, configJson, health, lastReadMillis, lastHistoryMillis) " +
                "VALUES (0, 'c1', 'shopping.test', 'The list', '{\"list\":\"a\"}', 'OK', 1234, 99)",
        )
        v1.execSQL("INSERT INTO shopping_item (id, text, position, changedAtMillis) VALUES ('i1', 'Milk', 0, 500)")
        v1.execSQL(
            "INSERT INTO shopping_queue (kind, clientKey, itemId, text, madeAtMillis, attempts, nextAtMillis, excludeIds) " +
                "VALUES ('ADD', 'k1', NULL, 'Eggs', 600, 2, 700, NULL)",
        )
        v1.execSQL("INSERT INTO shopping_learned (`key`, text, `count`, lastMillis, countedMillis) VALUES ('bread', 'Bread', 3, 800, 800)")
        v1.close()

        helper.runMigrationsAndValidate(2, listOf(SHOPPING_MIGRATION_1_2)).close()

        val db = Room.databaseBuilder(context, ShoppingDatabase::class.java, file.path)
            .addMigrations(*ALL_MIGRATIONS)
            .setDriver(AndroidSQLiteDriver())
            .allowMainThreadQueries()
            .build()
        try {
            val store = ShoppingStore(db)
            assertThat(store.connectionNow()).isEqualTo(
                StoredShopping(Connection("c1", "shopping.test", "The list", mapOf("list" to "a")), ShoppingHealth.OK, 1234, 99),
            )
            assertThat(store.itemsNow().map { it.id to it.text }).containsExactly("i1" to "Milk")
            assertThat(store.queueNow().map { Triple(it.kind, it.text, it.attempts) }).containsExactly(Triple("ADD", "Eggs", 2))
            assertThat(store.learned.first().map { it.text to it.count }).containsExactly("Bread" to 3)

            val recipes = RecipeStore(db)
            assertThat(recipes.recipesNow()).isEmpty()
            assertThat(recipes.failuresNow()).isEmpty()
            assertThat(recipes.listGone.first()).isFalse()
        } finally {
            db.close()
        }
    }

    @Test
    fun migrates2To3AddsThePhotoTableAndKeepsTheRecipes() = runTest {
        file.parentFile?.mkdirs()
        file.delete()

        val v2 = helper.createDatabase(2)
        v2.execSQL("INSERT INTO recipe (id, title, note, position, changedAtMillis) VALUES ('r1', 'Soup', 'n', 0, 5)")
        v2.close()

        helper.runMigrationsAndValidate(3, listOf(SHOPPING_MIGRATION_2_3)).close()

        val db = Room.databaseBuilder(context, ShoppingDatabase::class.java, file.path)
            .addMigrations(*ALL_MIGRATIONS)
            .setDriver(AndroidSQLiteDriver())
            .allowMainThreadQueries()
            .build()
        try {
            val recipes = RecipeStore(db)
            assertThat(recipes.recipesNow().map { it.id }).containsExactly("r1")
            assertThat(recipes.photosNow()).isEmpty()
            recipes.putPhoto("r1", "l", kept = true, atMillis = 7)
            assertThat(recipes.photosNow().keys).containsExactly("r1")
        } finally {
            db.close()
        }
    }

    @Test
    fun migrates3To4AddsTheUncheckedTableAndKeepsThePhotos() = runTest {
        file.parentFile?.mkdirs()
        file.delete()

        val v3 = helper.createDatabase(3)
        v3.execSQL("INSERT INTO recipe (id, title, note, position, changedAtMillis) VALUES ('r1', 'Soup', 'n', 0, 5)")
        v3.execSQL("INSERT INTO recipe_photo (id, link, kept, atMillis) VALUES ('r1', 'l', 1, 7)")
        v3.close()

        helper.runMigrationsAndValidate(4, listOf(SHOPPING_MIGRATION_3_4)).close()

        val db = Room.databaseBuilder(context, ShoppingDatabase::class.java, file.path)
            .addMigrations(*ALL_MIGRATIONS)
            .setDriver(AndroidSQLiteDriver())
            .allowMainThreadQueries()
            .build()
        try {
            val recipes = RecipeStore(db)
            assertThat(recipes.recipesNow().map { it.id }).containsExactly("r1")
            assertThat(recipes.photosNow()).containsExactly("r1", RecipePhoto("l", kept = true, atMillis = 7))
            assertThat(recipes.unchecked.first()).isEmpty()
            recipes.markUnchecked("r1", "l")
            assertThat(recipes.unchecked.first()).containsExactly("r1", "l")
        } finally {
            db.close()
        }
    }

    @Test
    fun migrates4To5AddsTheCookingTableAndKeepsThePhotosAndMarks() = runTest {
        file.parentFile?.mkdirs()
        file.delete()

        val v4 = helper.createDatabase(4)
        v4.execSQL("INSERT INTO recipe (id, title, note, position, changedAtMillis) VALUES ('r1', 'Soup', 'n', 0, 5)")
        v4.execSQL("INSERT INTO recipe_photo (id, link, kept, atMillis) VALUES ('r1', 'l', 1, 7)")
        v4.execSQL("INSERT INTO recipe_unchecked (id, link) VALUES ('r1', 'l')")
        v4.close()

        helper.runMigrationsAndValidate(5, listOf(SHOPPING_MIGRATION_4_5)).close()

        val db = Room.databaseBuilder(context, ShoppingDatabase::class.java, file.path)
            .addMigrations(*ALL_MIGRATIONS)
            .setDriver(AndroidSQLiteDriver())
            .allowMainThreadQueries()
            .build()
        try {
            val recipes = RecipeStore(db)
            assertThat(recipes.photosNow()).containsExactly("r1", RecipePhoto("l", kept = true, atMillis = 7))
            assertThat(recipes.unchecked.first()).containsExactly("r1", "l")
            assertThat(recipes.cooking.first()).isEmpty()
        } finally {
            db.close()
        }
    }

    @Test
    fun everyMigrationRunsFromVersion1ToVersion5() = runTest {
        file.parentFile?.mkdirs()
        file.delete()

        helper.createDatabase(1).close()
        helper.runMigrationsAndValidate(5, ALL_MIGRATIONS.toList()).close()
    }
}
