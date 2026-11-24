package uk.co.siland.culvery.capability.shopping

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import uk.co.siland.culvery.capability.shopping.recipes.RecipeSource
import uk.co.siland.culvery.capability.shopping.recipes.RecipeTask
import uk.co.siland.culvery.capability.shopping.recipes.RecipesRead
import uk.co.siland.culvery.core.plugin.Connection
import uk.co.siland.culvery.core.plugin.Feature
import uk.co.siland.culvery.core.plugin.ProviderDescriptor
import uk.co.siland.culvery.core.plugin.UnreachableException
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.ui.Icons

val SAMPLE_DESCRIPTOR = ProviderDescriptor(
    id = "shopping.sample",
    displayName = "the sample list",
    icon = Icons.SHOPPING_CART,
    features = setOf(Feature.READ, Feature.WRITE),
    userConnectable = false,
)

/**
 * An in-memory list with a history, and a Recipes list, for tests and the debug build. Ids run "g1", "g2"… in the
 * order made; recipes run "r1", "r2"…. The failure switches are checked after the call is recorded in [calls].
 */
class SampleShoppingProvider(
    open: List<String> = emptyList(),
    ticked: List<String> = emptyList(),
    private val clock: WallClock,
    override val descriptor: ProviderDescriptor = SAMPLE_DESCRIPTOR,
    override val accounts: Flow<ProviderAccounts> = flowOf(ProviderAccounts.Ready(emptyList())),
    override val accountGoneLine: String = "The sample account was disconnected.",
) : ShoppingProvider, RecipeSource {
    override val providerId: String get() = descriptor.id

    /** The next call fails with this, once. */
    var failNext: Exception? = null

    /** Every call fails with this until [remakeList]. */
    var failAll: Exception? = null

    /** The next add, tick or untick applies, then throws [UnreachableException]. */
    var failAfterWrite: Boolean = false

    /** A tick suspends on this before applying. */
    var tickGate: CompletableDeferred<Unit>? = null

    /** A read of the open items takes its answer, then suspends on this before giving it. */
    var itemsGate: CompletableDeferred<Unit>? = null

    /** An add of this text is refused with [ShoppingRejectedException]. */
    var refusing: String? = null

    /** An add of a recipe with this title is refused with [ShoppingRejectedException]. */
    var refusingRecipe: String? = null

    /** Every recipe call fails with [ListGoneException] until [remakeRecipes]. */
    var recipesGone: Boolean = false

    /** The config entries a read of the recipes hands back. */
    var recipesConfig: Map<String, String> = emptyMap()

    /** A write or add of a recipe fails with [ListGoneException] unless the connection's config holds [recipesConfig], as Google's does. */
    var recipesNeedConfig: Boolean = false

    /** A write of a recipe applies, then runs this before answering. */
    var duringWriteRecipe: suspend () -> Unit = {}

    /** A read of the recipes takes its answer, then runs this before giving it. */
    var duringRecipes: suspend () -> Unit = {}

    private val _calls = mutableListOf<String>()

    /** What was called, such as "items", "add", "tick g1", "history". */
    val calls: List<String> get() = _calls

    private var composed = 0

    /** How many times [ConnectScreen] has entered a composition. */
    val connectScreensComposed: Int get() = composed

    private var made = 0
    private val openItems = mutableListOf<ShoppingItem>()
    private val history = mutableListOf<ShoppingItem>()
    private var madeRecipes = 0
    private val openRecipes = mutableListOf<RecipeTask>()

    init {
        open.forEach { openItems += make(it, now()) }
        ticked.forEach { history += make(it, now()) }
    }

    private fun now(): Instant = Instant.ofEpochMilli(clock.nowMillis())

    private fun make(text: String, at: Instant) = ShoppingItem("g${++made}", text, at)

    /** An item already ticked at [at], as if ticked on a phone. */
    fun tickedOn(text: String, at: Instant) {
        history += make(text, at)
    }

    /** An item added on a phone: first on the list, with no call recorded. */
    fun addFromAPhone(text: String) {
        openItems.add(0, make(text, now()))
    }

    /** A recipe added on a phone: last on the list, with no call recorded. */
    fun recipeFromAPhone(title: String, note: String): RecipeTask = RecipeTask("r${++madeRecipes}", title, note, now()).also { openRecipes += it }

    /** The note of a recipe changed on a phone: the task's time moves to now. */
    fun editRecipeOnAPhone(id: String, note: String) {
        val at = openRecipes.indexOfFirst { it.id == id }
        openRecipes[at] = openRecipes[at].copy(note = note, changedAt = now())
    }

    /** A recipe ticked off on a phone: it leaves the open list. */
    fun recipeDoneOnAPhone(id: String) {
        openRecipes.removeAll { it.id == id }
    }

    private fun begin(call: String) {
        _calls += call
        failAll?.let { throw it }
        failNext?.let {
            failNext = null
            throw it
        }
    }

    private fun afterWrite() {
        if (failAfterWrite) {
            failAfterWrite = false
            throw UnreachableException("the sample write was cut off")
        }
    }

    @Composable
    override fun ConnectScreen(account: String?, existing: Connection?, onConnected: (Connection) -> Unit, onCancel: () -> Unit) {
        remember { composed++ }
        LaunchedEffect(Unit) {
            val config = if (account != null) mapOf(SHOPPING_CONFIG_ACCOUNT to account) else emptyMap()
            onConnected(Connection("c1", descriptor.id, descriptor.displayName, config))
        }
    }

    override suspend fun remakeList(conn: Connection): Connection {
        _calls += "remakeList"
        failAll = null
        openItems.clear()
        history.clear()
        return conn.copy(config = conn.config + ("list" to "new"))
    }

    override suspend fun items(conn: Connection): List<ShoppingItem> {
        begin("items")
        val answer = openItems.toList()
        itemsGate?.await()
        return answer
    }

    override suspend fun add(conn: Connection, text: String, clientKey: String): ShoppingItem {
        begin("add")
        if (text == refusing) throw ShoppingRejectedException()
        val item = make(text, now())
        openItems.add(0, item)
        afterWrite()
        return item
    }

    override suspend fun tick(conn: Connection, id: String) {
        begin("tick $id")
        tickGate?.await()
        val item = openItems.firstOrNull { it.id == id } ?: throw ItemGoneException()
        openItems.remove(item)
        history += item.copy(changedAt = now())
        afterWrite()
    }

    override suspend fun untick(conn: Connection, id: String) {
        begin("untick $id")
        val item = history.firstOrNull { it.id == id } ?: throw ItemGoneException()
        history.remove(item)
        openItems.add(0, item.copy(changedAt = now()))
        afterWrite()
    }

    override suspend fun history(conn: Connection, since: Instant): List<ShoppingItem> {
        begin("history")
        return history.filter { it.changedAt >= since }
    }

    override suspend fun recipes(conn: Connection): RecipesRead {
        beginRecipes("recipes")
        val answer = RecipesRead(recipesConfig, openRecipes.toList())
        duringRecipes()
        return answer
    }

    override suspend fun writeRecipe(conn: Connection, id: String, title: String, note: String, readAt: Instant): RecipeTask? {
        beginRecipes("write $id")
        needConfig(conn)
        val at = openRecipes.indexOfFirst { it.id == id }
        if (at < 0) throw ItemGoneException()
        if (openRecipes[at].changedAt != readAt) return null
        return openRecipes[at].copy(title = title, note = note, changedAt = now()).also {
            openRecipes[at] = it
            duringWriteRecipe()
        }
    }

    override suspend fun addRecipe(conn: Connection, title: String, note: String): RecipeTask {
        beginRecipes("addRecipe")
        needConfig(conn)
        if (title == refusingRecipe) throw ShoppingRejectedException()
        return recipeFromAPhone(title, note)
    }

    private fun needConfig(conn: Connection) {
        if (recipesNeedConfig && !conn.config.entries.containsAll(recipesConfig.entries)) throw ListGoneException()
    }

    override suspend fun remakeRecipes(conn: Connection): Map<String, String> {
        _calls += "remakeRecipes"
        recipesGone = false
        openRecipes.clear()
        return mapOf("recipes" to "new")
    }

    private fun beginRecipes(call: String) {
        begin(call)
        if (recipesGone) throw ListGoneException()
    }
}
