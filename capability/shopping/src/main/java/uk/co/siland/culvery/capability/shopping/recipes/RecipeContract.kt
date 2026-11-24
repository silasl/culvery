package uk.co.siland.culvery.capability.shopping.recipes

import java.time.Instant
import uk.co.siland.culvery.core.plugin.Connection

/** Where a page puts an ingredient that is not plainly to buy. */
enum class Aside { OPTIONAL, TO_SERVE, BASIC }

data class ReadIngredient(val name: String, val amount: String, val aside: Aside? = null) {
    override fun toString() = "ReadIngredient"
}

/** [guessed] when its ingredients were read from the page's text, as its data had none. */
data class PageRecipe(val name: String, val serves: String?, val ingredients: List<ReadIngredient>, val photo: String?, val guessed: Boolean) {
    override fun toString() = "PageRecipe"
}

enum class PageFailure { NO_RECIPE, CANT_REACH, REFUSED }

sealed interface PageRead {
    data class Found(val recipes: List<PageRecipe>) : PageRead
    data class Failed(val why: PageFailure) : PageRead
}

/** Reads recipes from a web page. [read] is main-safe and throws only cancellation. */
interface RecipePageReader {
    suspend fun read(link: String): PageRead

    /** The picture at [address] as its site sent it; null when it can't be had. Main-safe; throws only cancellation. */
    suspend fun photo(address: String): ByteArray?
}

/** An open task in the Recipes list. [changedAt] is when it last changed where it lives. */
data class RecipeTask(val id: String, val title: String, val note: String, val changedAt: Instant) {
    override fun toString() = "RecipeTask(id=$id, changedAt=$changedAt)"
}

data class RecipesRead(val config: Map<String, String>, val recipes: List<RecipeTask>) {
    override fun toString() = "RecipesRead(config=${config.size}, recipes=${recipes.size})"
}

/**
 * Where the house's recipes are kept. Throws what [uk.co.siland.culvery.capability.shopping.ShoppingProvider] throws;
 * [uk.co.siland.culvery.capability.shopping.ListGoneException] means the Recipes list.
 */
interface RecipeSource {
    val providerId: String

    /** The open recipes in the source's order. [RecipesRead.config] holds entries to add to the connection's config: the list just found or made, else nothing. */
    suspend fun recipes(conn: Connection): RecipesRead

    /** Writes only if the task's changed time is still [readAt]; null when it has changed. */
    suspend fun writeRecipe(conn: Connection, id: String, title: String, note: String, readAt: Instant): RecipeTask?

    suspend fun addRecipe(conn: Connection, title: String, note: String): RecipeTask

    /** Finds or makes the list again; the entries to add to the connection's config. */
    suspend fun remakeRecipes(conn: Connection): Map<String, String>
}

/** The bound source for [connection]'s provider; null when none is bound. */
internal fun Iterable<RecipeSource>.forConnection(connection: Connection): RecipeSource? =
    firstOrNull { it.providerId == connection.providerId }
