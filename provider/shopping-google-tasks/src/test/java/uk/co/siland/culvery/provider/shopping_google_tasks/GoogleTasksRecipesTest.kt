package uk.co.siland.culvery.provider.shopping_google_tasks

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import java.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog
import uk.co.siland.culvery.capability.shopping.ItemGoneException
import uk.co.siland.culvery.capability.shopping.ListGoneException
import uk.co.siland.culvery.capability.shopping.recipes.RecipeTask
import uk.co.siland.culvery.core.google.PlayServicesCheck
import uk.co.siland.culvery.core.google.test.FakeAuthorizer
import uk.co.siland.culvery.core.google.test.FakeGoogleAccounts
import uk.co.siland.culvery.core.google.test.FakeTokenSource
import uk.co.siland.culvery.core.google.test.assertLogsHoldNoPersonalData
import uk.co.siland.culvery.core.google.test.failureOf
import uk.co.siland.culvery.core.plugin.Connection
import uk.co.siland.culvery.core.plugin.test.RecordingToaster

private const val RECIPES_PATH = "/tasks/v1/lists/R1/tasks"
private const val RECIPE_PATH = "/tasks/v1/lists/R1/tasks/r1"
private const val LISTS_PATH = "/tasks/v1/users/@me/lists"
private val READ_AT = Instant.parse("2026-11-21T09:30:00Z")

@RunWith(AndroidJUnit4::class)
class GoogleTasksRecipesTest {
    private val google = FakeTasksServer()
    private lateinit var provider: GoogleTasksProvider
    private val stored = Connection(CONNECTION.id, TASKS_PROVIDER_ID, "Google Tasks", CONNECTION.config + (CONFIG_RECIPES to "R1"))

    @Before
    fun setUp() {
        ShadowLog.clear()
        val api = TasksApi(google.start(), FakeTokenSource(), OkHttpClient())
        provider = GoogleTasksProvider(api, FakeAuthorizer(), FakeGoogleAccounts(listOf(ACCOUNT)), PlayServicesCheck { true }, RecordingToaster())
    }

    @After
    fun tearDown() = google.stop()

    private fun serveRecipes() = google.on("GET", RECIPES_PATH, google.json(resource("recipes_page.json")))

    private fun bodyOf(method: String) = Json.parseToJsonElement(google.seen.single { it.method == method }.body).jsonObject

    @Test
    fun theFirstReadFindsOrMakesTheListAndReturnsItsConfigEntry() = runTest {
        google.on("GET", LISTS_PATH, google.json("""{"items":[{"id":"G1","title":"Groceries"}]}"""))
        google.on("POST", LISTS_PATH, google.json("""{"id":"R1","title":"Recipes"}"""))
        serveRecipes()
        val read = provider.recipes(CONNECTION)
        assertThat(read.config).containsExactly(CONFIG_RECIPES, "R1")
        assertThat(read.recipes).hasSize(3)
        assertThat(bodyOf("POST")["title"]!!.jsonPrimitive.content).isEqualTo("Recipes")
    }

    @Test
    fun aLaterReadUsesTheStoredList() = runTest {
        serveRecipes()
        val read = provider.recipes(stored)
        assertThat(read.config).isEmpty()
        assertThat(google.seen.map { it.path }).containsExactly(RECIPES_PATH)
    }

    @Test
    fun recipesComeInGooglesOrderWithTheirNotes() = runTest {
        serveRecipes()
        val read = provider.recipes(stored)
        assertThat(read.recipes.map { it.id }).containsExactly("r1", "r2", "r3").inOrder()
        val pancakes = read.recipes.first()
        assertThat(pancakes.title).isEqualTo("Pancakes")
        assertThat(pancakes.note).isEqualTo("https://example.com/pancakes")
        assertThat(pancakes.changedAt).isEqualTo(READ_AT)
        assertThat(read.recipes.last().title).isEmpty()
        val query = google.seen.single().query
        assertThat(query.queryParameter("showCompleted")).isEqualTo("false")
        assertThat(query.queryParameter("fields")).isEqualTo("items(id,title,notes,updated,position,parent),nextPageToken")
    }

    @Test
    fun aDeletedListIsListGone() = runTest {
        assertThat(failureOf { provider.recipes(stored) }).isInstanceOf(ListGoneException::class.java)
    }

    @Test
    fun aTaskUnchangedSinceTheReadIsWritten() = runTest {
        google.on("GET", RECIPE_PATH, google.json(resource("recipe_task.json")))
        google.on("PATCH", RECIPE_PATH, google.json("""{"id":"r1","title":"Banana pancakes","notes":"Eggs","updated":"2026-11-23T10:00:00.000Z"}"""))
        val written = provider.writeRecipe(stored, "r1", "Banana pancakes", "Eggs", READ_AT)
        assertThat(written!!.changedAt).isEqualTo(Instant.parse("2026-11-23T10:00:00Z"))
        assertThat(written.title).isEqualTo("Banana pancakes")
        val body = bodyOf("PATCH")
        assertThat(body.keys).containsExactly("title", "notes")
        assertThat(body["title"]!!.jsonPrimitive.content).isEqualTo("Banana pancakes")
        assertThat(body["notes"]!!.jsonPrimitive.content).isEqualTo("Eggs")
    }

    @Test
    fun aTaskChangedSinceTheReadIsNotWritten() = runTest {
        google.on("GET", RECIPE_PATH, google.json(resource("recipe_task.json")))
        val written = provider.writeRecipe(stored, "r1", "Banana pancakes", "Eggs", READ_AT.minusSeconds(60))
        assertThat(written).isNull()
        assertThat(google.seen.map { it.method }).containsExactly("GET")
    }

    @Test
    fun aTaskGoneIsItemGone() = runTest {
        assertThat(failureOf { provider.writeRecipe(stored, "r1", "T", "N", READ_AT) }).isInstanceOf(ItemGoneException::class.java)
        google.on("GET", RECIPE_PATH, google.json(resource("recipe_task.json")))
        assertThat(failureOf { provider.writeRecipe(stored, "r1", "T", "N", READ_AT) }).isInstanceOf(ItemGoneException::class.java)
    }

    @Test
    fun aNewRecipeIsInserted() = runTest {
        google.on("POST", RECIPES_PATH, google.json("""{"id":"r9","title":"Dal","notes":"Lentils","updated":"2026-11-23T10:00:00.000Z"}"""))
        val added = provider.addRecipe(stored, "Dal", "Lentils")
        assertThat(added.id).isEqualTo("r9")
        assertThat(added.changedAt).isEqualTo(Instant.parse("2026-11-23T10:00:00Z"))
        val body = bodyOf("POST")
        assertThat(body["title"]!!.jsonPrimitive.content).isEqualTo("Dal")
        assertThat(body["notes"]!!.jsonPrimitive.content).isEqualTo("Lentils")
    }

    @Test
    fun remakingTheListGivesItsConfigEntry() = runTest {
        google.on("GET", LISTS_PATH, google.json("""{"items":[{"id":"R7","title":"recipes"}]}"""))
        assertThat(provider.remakeRecipes(stored)).containsExactly(CONFIG_RECIPES, "R7")
    }

    @Test
    fun noLogLineCarriesATitleOrANote() = runTest {
        google.on("GET", RECIPES_PATH, google.json("""{"items":[{"id":"r1","title":"Pancakes" BROKEN"""))
        google.on("GET", RECIPE_PATH, google.json(resource("recipe_task.json")))
        google.on("PATCH", RECIPE_PATH, google.json("""{"error":{"code":400,"message":"Invalid notes: Whisk the eggs","errors":[{"reason":"invalid"}]}}""", 400))
        google.on("POST", RECIPES_PATH, google.json("""{"error":{"code":400,"message":"Invalid title: Dal","errors":[{"reason":"invalid"}]}}""", 400))
        failureOf { provider.recipes(stored) }
        failureOf { provider.writeRecipe(stored, "r1", "Banana pancakes", "Whisk the eggs", READ_AT) }
        failureOf { provider.addRecipe(stored, "Dal", "Whisk the eggs") }
        failureOf { provider.writeRecipe(stored, "r2", "Lentil soup", "Whisk the eggs", READ_AT) }

        assertLogsHoldNoPersonalData("Pancakes", "Banana pancakes", "Whisk the eggs", "Dal", "Lentil soup", minLines = 3)
        assertThat(ShadowLog.getLogs().map { it.tag }.toSet()).containsExactly("GoogleTasks")
    }

    @Test
    fun aRecipeTaskHidesItsTitleAndNote() {
        val text = RecipeTask("r1", "Pancakes", "Whisk the eggs", READ_AT).toString()
        assertThat(text).doesNotContain("Pancakes")
        assertThat(text).doesNotContain("Whisk")
    }
}
