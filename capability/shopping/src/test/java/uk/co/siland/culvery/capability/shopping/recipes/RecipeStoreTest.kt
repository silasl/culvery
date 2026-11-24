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
        store.saveRead(listOf(task("a"), task("b"), task("c")))
        assertThat(store.recipesNow().map { it.id }).containsExactly("a", "b", "c").inOrder()

        store.saveRead(listOf(task("c"), task("d")))
        assertThat(store.recipesNow().map { it.id }).containsExactly("c", "d").inOrder()
        assertThat(store.recipes.first()).isEqualTo(store.recipesNow())
    }

    @Test
    fun theSameReadAgainEmitsNothingNew() = runTest {
        val read = listOf(task("a"), task("b"))
        store.saveRead(read)
        store.recipes.test {
            assertThat(awaitItem()).isEqualTo(read)
            store.saveRead(read)
            expectNoEvents()
        }
    }

    @Test
    fun aReadDropsAFailureWhoseTaskChanged() = runTest {
        store.saveRead(listOf(task("a"), task("b"), task("c")))
        store.failed("a", PageFailure.NO_RECIPE, 1_000, 11)
        store.failed("b", PageFailure.CANT_REACH, 1_000, 11)
        store.failed("c", PageFailure.REFUSED, 1_000, 11)

        store.saveRead(listOf(task("a", changed = 2_000), task("b")))

        assertThat(store.failuresNow().keys).containsExactly("b")
    }

    @Test
    fun aReadKeepsAFailureWhoseTaskIsTheSame() = runTest {
        store.saveRead(listOf(task("a")))
        store.failed("a", PageFailure.CANT_REACH, 1_000, 11)

        store.saveRead(listOf(task("a")))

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
        store.saveRead(listOf(task("a")))
        assertThat(store.listGone.first()).isFalse()
    }

    @Test
    fun putKeepsATaskInPlaceOrAddsItLast() = runTest {
        store.saveRead(listOf(task("a"), task("b")))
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

    @Test
    fun aPhotoRowIsReadBack() = runTest {
        store.putPhoto("a", "https://example.test/a", kept = true, atMillis = 5)
        store.putPhoto("b", "https://example.test/b", kept = false, atMillis = 6)
        assertThat(store.photosNow()).containsExactly(
            "a", RecipePhoto("https://example.test/a", true, 5),
            "b", RecipePhoto("https://example.test/b", false, 6),
        )
        assertThat(store.photos.first()).isEqualTo(store.photosNow())
        store.putPhoto("a", "https://example.test/a2", kept = false, atMillis = 9)
        assertThat(store.photosNow()["a"]).isEqualTo(RecipePhoto("https://example.test/a2", false, 9))
        assertThat(RecipePhoto("https://example.test/a", true, 5).toString()).doesNotContain("example")
    }

    @Test
    fun saveReadDropsThePhotoRowOfARecipeGone() = runTest {
        store.saveRead(listOf(task("a"), task("b")))
        store.putPhoto("a", "l", kept = true, atMillis = 1)
        store.putPhoto("b", "l", kept = true, atMillis = 1)
        store.saveRead(listOf(task("b")))
        assertThat(store.photosNow().keys).containsExactly("b")
    }

    @Test
    fun stopDeletesThePhotoRows() = runTest {
        shopping.connect(Connection("c1", "shopping.sample", "list", emptyMap()))
        store.putPhoto("a", "l", kept = true, atMillis = 1)
        shopping.stop()
        assertThat(store.photosNow()).isEmpty()
    }

    @Test
    fun reconnectingDeletesThePhotoRows() = runTest {
        shopping.connect(Connection("c1", "shopping.sample", "list", emptyMap()))
        store.putPhoto("a", "l", kept = true, atMillis = 1)
        shopping.connect(Connection("c2", "shopping.sample", "list", emptyMap()))
        assertThat(store.photosNow()).isEmpty()
    }

    @Test
    fun aPhotoIsKeptOnlyForTheLinkItWasTriedFor() {
        val kept = RecipePhoto("https://example.com/a", kept = true, atMillis = 1)
        assertThat(kept.keptFor("https://example.com/a")).isTrue()
        assertThat(kept.keptFor("https://example.com/b")).isFalse()
        assertThat(kept.keptFor(null)).isFalse()
        assertThat(kept.copy(kept = false).keptFor("https://example.com/a")).isFalse()
    }

    @Test
    fun aRecipeIsMarkedNotCheckedForItsLinkThenChecked() = runTest {
        store.markUnchecked("a", "https://example.test/a")
        store.markUnchecked("b", "https://example.test/b")
        store.markUnchecked("a", "https://example.test/a2")
        assertThat(store.unchecked.first()).containsExactly("a", "https://example.test/a2", "b", "https://example.test/b")

        store.markChecked("a")
        store.markChecked("z")

        assertThat(store.unchecked.first()).containsExactly("b", "https://example.test/b")
    }

    @Test
    fun saveReadDropsTheMarkOfARecipeGone() = runTest {
        store.saveRead(listOf(task("a"), task("b")))
        store.markUnchecked("a", "l")
        store.markUnchecked("b", "l")
        store.saveRead(listOf(task("b")))
        assertThat(store.unchecked.first().keys).containsExactly("b")
    }

    @Test
    fun stopAndReconnectDeleteTheMarks() = runTest {
        shopping.connect(Connection("c1", "shopping.sample", "list", emptyMap()))
        store.markUnchecked("a", "l")
        shopping.stop()
        assertThat(store.unchecked.first()).isEmpty()

        shopping.connect(Connection("c1", "shopping.sample", "list", emptyMap()))
        store.markUnchecked("a", "l")
        shopping.connect(Connection("c2", "shopping.sample", "list", emptyMap()))
        assertThat(store.unchecked.first()).isEmpty()
    }

    private suspend fun fill() {
        store.saveRead(listOf(task("a")))
        store.failed("a", PageFailure.CANT_REACH, 1_000, 11)
        store.setListGone()
    }

    private suspend fun assertEmpty() {
        assertThat(store.recipesNow()).isEmpty()
        assertThat(store.failuresNow()).isEmpty()
        assertThat(store.listGone.first()).isFalse()
    }
}
