package uk.co.siland.culvery.capability.shopping.recipes

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import uk.co.siland.culvery.capability.shopping.ShoppingStore
import uk.co.siland.culvery.capability.shopping.db.ShoppingDatabase
import uk.co.siland.culvery.core.plugin.Connection

@RunWith(AndroidJUnit4::class)
class RecipeStoreTest {
    private lateinit var db: ShoppingDatabase
    private lateinit var store: RecipeStore
    private lateinit var shopping: ShoppingStore

    private fun task(id: String, changed: Long = 1_000) = RecipeTask(id, "Dish $id", "Note $id", Instant.ofEpochMilli(changed))

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ShoppingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = RecipeStore(db)
        shopping = ShoppingStore(db)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun aReadReplacesTheCopyInOrder() = runTest {
        store.saveRead(listOf(task("a"), task("b"), task("c")), 10)
        assertThat(store.recipesNow().map { it.id }).containsExactly("a", "b", "c").inOrder()

        store.saveRead(listOf(task("c"), task("d")), 20)
        assertThat(store.recipesNow().map { it.id }).containsExactly("c", "d").inOrder()
        assertThat(store.recipes.first()).isEqualTo(store.recipesNow())
    }

    @Test
    fun theSameReadAgainEmitsNothingNew() = runTest {
        val read = listOf(task("a"), task("b"))
        store.saveRead(read, 10)
        store.recipes.test {
            assertThat(awaitItem()).isEqualTo(read)
            store.saveRead(read, 20)
            expectNoEvents()
        }
    }

    @Test
    fun aReadDropsAFailureWhoseTaskChanged() = runTest {
        store.saveRead(listOf(task("a"), task("b"), task("c")), 10)
        store.failed("a", PageFailure.NO_RECIPE, 1_000, 11)
        store.failed("b", PageFailure.CANT_REACH, 1_000, 11)
        store.failed("c", PageFailure.REFUSED, 1_000, 11)

        store.saveRead(listOf(task("a", changed = 2_000), task("b")), 20)

        assertThat(store.failuresNow().keys).containsExactly("b")
    }

    @Test
    fun aReadKeepsAFailureWhoseTaskIsTheSame() = runTest {
        store.saveRead(listOf(task("a")), 10)
        store.failed("a", PageFailure.CANT_REACH, 1_000, 11)

        store.saveRead(listOf(task("a")), 20)

        assertThat(store.failuresNow()).containsExactly("a", RecipeFailure(PageFailure.CANT_REACH, 11, 1_000))
        assertThat(store.failures.first()).isEqualTo(store.failuresNow())
    }

    @Test
    fun aFailureCanBeClearedOrOverwritten() = runTest {
        store.failed("a", PageFailure.CANT_REACH, 1_000, 11)
        store.failed("a", PageFailure.NO_RECIPE, 1_000, 30)
        assertThat(store.failuresNow()).containsExactly("a", RecipeFailure(PageFailure.NO_RECIPE, 30, 1_000))
        store.clearFailure("a")
        assertThat(store.failuresNow()).isEmpty()
    }

    @Test
    fun aReadClearsListGone() = runTest {
        assertThat(store.listGone.first()).isFalse()
        store.setListGone()
        assertThat(store.listGone.first()).isTrue()
        store.saveRead(listOf(task("a")), 10)
        assertThat(store.listGone.first()).isFalse()
    }

    @Test
    fun putKeepsATaskInPlaceOrAddsItLast() = runTest {
        store.saveRead(listOf(task("a"), task("b")), 10)
        store.put(RecipeTask("a", "Renamed", "New note", Instant.ofEpochMilli(5_000)))
        store.put(task("z"))
        assertThat(store.recipesNow().map { it.id }).containsExactly("a", "b", "z").inOrder()
        assertThat(store.recipesNow().first().title).isEqualTo("Renamed")
        assertThat(store.recipesNow().first().changedAt).isEqualTo(Instant.ofEpochMilli(5_000))
    }

    @Test
    fun stoppingShoppingClearsTheRecipes() = runTest {
        shopping.connect(Connection("c1", "shopping.sample", "list", emptyMap()))
        fill()
        shopping.stop()
        assertEmpty()
    }

    @Test
    fun reconnectingClearsTheRecipes() = runTest {
        shopping.connect(Connection("c1", "shopping.sample", "list", emptyMap()))
        fill()
        shopping.connect(Connection("c2", "shopping.sample", "list", emptyMap()))
        assertEmpty()
    }

    private suspend fun fill() {
        store.saveRead(listOf(task("a")), 10)
        store.failed("a", PageFailure.CANT_REACH, 1_000, 11)
        store.setListGone()
    }

    private suspend fun assertEmpty() {
        assertThat(store.recipesNow()).isEmpty()
        assertThat(store.failuresNow()).isEmpty()
        assertThat(store.listGone.first()).isFalse()
    }
}
