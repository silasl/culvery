package uk.co.siland.culvery.provider.shopping_google_tasks

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import uk.co.siland.culvery.capability.shopping.AccountGoneException
import uk.co.siland.culvery.capability.shopping.ItemGoneException
import uk.co.siland.culvery.capability.shopping.ListGoneException
import uk.co.siland.culvery.capability.shopping.ProviderAccounts
import uk.co.siland.culvery.capability.shopping.SHOPPING_CONFIG_ACCOUNT
import uk.co.siland.culvery.capability.shopping.ShoppingItem
import uk.co.siland.culvery.capability.shopping.ShoppingProvider
import uk.co.siland.culvery.capability.shopping.ShoppingRejectedException
import uk.co.siland.culvery.capability.shopping.recipes.RecipeSource
import uk.co.siland.culvery.capability.shopping.recipes.RecipeTask
import uk.co.siland.culvery.capability.shopping.recipes.RecipesRead
import uk.co.siland.culvery.core.google.Authorizer
import uk.co.siland.culvery.core.google.GoogleAccounts
import uk.co.siland.culvery.core.google.GoogleAnswer
import uk.co.siland.culvery.core.google.GoogleConnectHost
import uk.co.siland.culvery.core.google.GoogleJson
import uk.co.siland.culvery.core.google.PlayServicesCheck
import uk.co.siland.culvery.core.plugin.Connection
import uk.co.siland.culvery.core.plugin.Feature
import uk.co.siland.culvery.core.plugin.ProviderDescriptor
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.plugin.UnreachableException
import uk.co.siland.culvery.core.ui.Icons

private const val OPEN_FIELDS = "items(id,title,status,updated,parent,position),nextPageToken"
private const val RECIPE_FIELDS = "items(id,title,notes,updated,position,parent),nextPageToken"
private const val HISTORY_FIELDS = "items(id,title,status,completed),nextPageToken"
private const val NO_ACCOUNTS_LINE = "Connect Google Calendar first. Shopping uses the same account."

/** Tick and untick bodies, by hand: the untick's explicit null is what clears the completed time. */
private val TICK_BODY: JsonObject = buildJsonObject { put("status", "completed") }
private val UNTICK_BODY: JsonObject = buildJsonObject {
    put("status", "needsAction")
    put("completed", JsonNull)
}

/**
 * The shopping list in a Google Tasks list called "Shopping", and the recipes in one called "Recipes". The connection's
 * config holds the account's email and the two lists' ids; every call takes a fresh token from Play services. Nothing
 * is ever deleted.
 */
@Singleton
class GoogleTasksProvider @Inject constructor(
    private val api: TasksApi,
    private val authorizer: Authorizer,
    private val googleAccounts: GoogleAccounts,
    private val playServices: PlayServicesCheck,
    private val toaster: Toaster,
) : ShoppingProvider, RecipeSource {
    override val descriptor = ProviderDescriptor(
        TASKS_PROVIDER_ID,
        TASKS_DISPLAY_NAME,
        Icons.SHOPPING_CART,
        setOf(Feature.READ, Feature.WRITE),
        connectHint = "Allow Google Tasks for the family’s Google account.",
    )

    override val providerId: String get() = TASKS_PROVIDER_ID

    override val accounts: Flow<ProviderAccounts> = googleAccounts.connected.map { connected ->
        if (connected.isEmpty()) ProviderAccounts.Blocked(NO_ACCOUNTS_LINE) else ProviderAccounts.Ready(connected)
    }

    override val accountGoneLine = "Shopping’s Google account was disconnected. Connect it again in Settings › Calendars."

    @Composable
    override fun ConnectScreen(account: String?, existing: Connection?, onConnected: (Connection) -> Unit, onCancel: () -> Unit) {
        val flow = remember { TasksConnectFlow(authorizer, api, toaster, playServices) }
        GoogleConnectHost(
            key = account to existing,
            onConnected = onConnected,
            onCancel = onCancel,
            start = { flow.start(account, existing) },
            afterScreens = { flow.afterScreens(account, existing, it) },
        )
    }

    override suspend fun remakeList(conn: Connection): Connection {
        val account = accountOf(conn)
        val list = api.findOrMakeList(account, SHOPPING_LIST_TITLE)
        return conn.copy(config = conn.config + (CONFIG_LIST to list))
    }

    override suspend fun items(conn: Connection): List<ShoppingItem> {
        val account = accountOf(conn)
        val query = mapOf("showCompleted" to "false", "showHidden" to "false", "maxResults" to PAGE_SIZE, "fields" to OPEN_FIELDS)
        val open = readTasks(account, storedList(conn, CONFIG_LIST, SHOPPING_LIST_TITLE), SHOPPING_LIST_TITLE, TasksCall.TASKS_LIST, query)
        return inGoogleOrder(open).mapNotNull { task -> task.toItem(task.updated) }
    }

    override suspend fun history(conn: Connection, since: Instant): List<ShoppingItem> {
        val account = accountOf(conn)
        val query = mapOf(
            "showCompleted" to "true",
            "showHidden" to "true",
            "completedMin" to since.truncatedTo(ChronoUnit.SECONDS).toString(),
            "maxResults" to PAGE_SIZE,
            "fields" to HISTORY_FIELDS,
        )
        return readTasks(account, storedList(conn, CONFIG_LIST, SHOPPING_LIST_TITLE), SHOPPING_LIST_TITLE, TasksCall.TASKS_HISTORY, query)
            .filter { it.status == "completed" }
            .mapNotNull { task -> task.toItem(task.completed) }
    }

    override suspend fun add(conn: Connection, text: String, clientKey: String): ShoppingItem {
        val account = accountOf(conn)
        val body = GoogleJson.encodeToJsonElement(NewTask.serializer(), NewTask(text))
        val task = insert(account, storedList(conn, CONFIG_LIST, SHOPPING_LIST_TITLE), SHOPPING_LIST_TITLE, TasksCall.TASKS_INSERT, body)
        return ShoppingItem(task.id, text, instantOf(task.updated))
    }

    override suspend fun tick(conn: Connection, id: String) {
        patch(accountOf(conn), storedList(conn, CONFIG_LIST, SHOPPING_LIST_TITLE), id, TasksCall.TASKS_PATCH, TICK_BODY)
    }

    override suspend fun untick(conn: Connection, id: String) {
        patch(accountOf(conn), storedList(conn, CONFIG_LIST, SHOPPING_LIST_TITLE), id, TasksCall.TASKS_PATCH, UNTICK_BODY)
    }

    override suspend fun recipes(conn: Connection): RecipesRead {
        val account = accountOf(conn)
        val stored = conn.config[CONFIG_RECIPES]
        val list = stored ?: api.findOrMakeList(account, RECIPES_LIST_TITLE)
        val query = mapOf("showCompleted" to "false", "showHidden" to "false", "maxResults" to PAGE_SIZE, "fields" to RECIPE_FIELDS)
        val open = readTasks(account, list, RECIPES_LIST_TITLE, TasksCall.RECIPES_LIST, query)
        val config = if (stored == null) mapOf(CONFIG_RECIPES to list) else emptyMap()
        return RecipesRead(config, inGoogleOrder(open).map { it.toRecipe() })
    }

    override suspend fun writeRecipe(conn: Connection, id: String, title: String, note: String, readAt: Instant): RecipeTask? {
        val account = accountOf(conn)
        val list = storedList(conn, CONFIG_RECIPES, RECIPES_LIST_TITLE)
        val current = api.send(account, "GET", api.url("lists", list, "tasks", id), TasksCall.RECIPE_GET)
        if (current.code == 404 || current.code == 410) {
            logAnswer(TasksCall.RECIPE_GET, current)
            throw ItemGoneException("The recipe is gone")
        }
        val task = current.readOrUnreachable(TasksCall.RECIPE_GET).decode(TaskDto.serializer(), TasksCall.RECIPE_GET)
        if (instantOf(task.updated) != readAt) return null
        val body = GoogleJson.encodeToJsonElement(TaskNote.serializer(), TaskNote(title, note))
        return patch(account, list, id, TasksCall.RECIPE_PATCH, body).decode(TaskDto.serializer(), TasksCall.RECIPE_PATCH).toRecipe()
    }

    override suspend fun addRecipe(conn: Connection, title: String, note: String): RecipeTask {
        val account = accountOf(conn)
        val list = storedList(conn, CONFIG_RECIPES, RECIPES_LIST_TITLE)
        val body = GoogleJson.encodeToJsonElement(TaskNote.serializer(), TaskNote(title, note))
        return insert(account, list, RECIPES_LIST_TITLE, TasksCall.RECIPE_INSERT, body).toRecipe()
    }

    override suspend fun remakeRecipes(conn: Connection): Map<String, String> =
        mapOf(CONFIG_RECIPES to api.findOrMakeList(accountOf(conn), RECIPES_LIST_TITLE))

    private suspend fun insert(account: String, list: String, listName: String, what: TasksCall, body: JsonElement): TaskDto {
        val answer = api.send(account, "POST", api.url("lists", list, "tasks"), what, body)
        if (answer.code == 404) {
            logAnswer(what, answer)
            throw ListGoneException("The $listName list is gone")
        }
        if (answer.code == 400) {
            logAnswer(what, answer)
            throw ShoppingRejectedException("Google Tasks refused the item")
        }
        return answer.readOrUnreachable(what).decode(TaskDto.serializer(), what)
    }

    /** The answer to a successful patch. */
    private suspend fun patch(account: String, list: String, id: String, what: TasksCall, body: JsonElement): GoogleAnswer {
        val answer = api.send(account, "PATCH", api.url("lists", list, "tasks", id), what, body)
        if (answer.isSuccessful) return answer
        logAnswer(what, answer)
        when (answer.code) {
            404, 410 -> throw ItemGoneException("The item is gone")
            400 -> throw ShoppingRejectedException("Google Tasks refused the change")
            else -> throw UnreachableException("Google Tasks answered ${answer.code}", reason = answer.reason)
        }
    }

    /** Every page of the list's tasks under [query]; a 404 is the list gone. */
    private suspend fun readTasks(account: String, list: String, listName: String, what: TasksCall, query: Map<String, String>): List<TaskDto> {
        val tasks = mutableListOf<TaskDto>()
        var pageToken: String? = null
        do {
            val url = api.url("lists", list, "tasks", query = query + ("pageToken" to pageToken))
            val answer = api.send(account, "GET", url, what)
            if (answer.code == 404) {
                logAnswer(what, answer)
                throw ListGoneException("The $listName list is gone")
            }
            val page = answer.readOrUnreachable(what).decode(TasksPage.serializer(), what)
            tasks += page.items
            pageToken = page.nextPageToken
        } while (pageToken != null)
        return tasks
    }

    private fun logAnswer(what: TasksCall, answer: GoogleAnswer) {
        if (!what.isRead) Log.w(TAG, "${what.label}: Google Tasks answered ${answer.code} (${answer.reason})")
    }

    /** The list's id from the connection's own config, never "@default"; a connection without one has none to read. */
    private fun storedList(conn: Connection, key: String, name: String): String =
        conn.config[key] ?: throw ListGoneException("No $name list is stored")

    /** The connection's account, if it is still one of the connected ones. */
    private suspend fun accountOf(conn: Connection): String {
        val account = conn.config[SHOPPING_CONFIG_ACCOUNT]
        if (account == null || googleAccounts.connected.first().none { it.equals(account, ignoreCase = true) }) {
            throw AccountGoneException("The Google account is no longer connected")
        }
        return account
    }
}

/** Google's order: top-level tasks by position, each followed by its subtasks by position; an orphaned subtask counts as top-level. */
private fun inGoogleOrder(open: List<TaskDto>): List<TaskDto> {
    val ids = open.map { it.id }.toSet()
    val (subtasks, top) = open.partition { it.parent != null && it.parent in ids }
    val byParent = subtasks.groupBy { it.parent }
    return top.sortedBy { it.position.orEmpty() }.flatMap { parent ->
        listOf(parent) + byParent[parent.id].orEmpty().sortedBy { it.position.orEmpty() }
    }
}

private fun TaskDto.toItem(changedAt: String?): ShoppingItem? {
    val text = title.orEmpty()
    if (text.isBlank()) return null
    return ShoppingItem(id, text, instantOf(changedAt))
}

private fun instantOf(text: String?): Instant = text?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.EPOCH

private fun TaskDto.toRecipe() = RecipeTask(id, title.orEmpty(), notes.orEmpty(), instantOf(updated))
