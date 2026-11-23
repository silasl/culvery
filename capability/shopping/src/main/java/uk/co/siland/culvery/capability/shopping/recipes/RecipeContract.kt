package uk.co.siland.culvery.capability.shopping.recipes

/** Where a page puts an ingredient that is not plainly to buy. */
enum class Aside { OPTIONAL, TO_SERVE, BASIC }

data class ReadIngredient(val name: String, val amount: String, val aside: Aside? = null) {
    override fun toString() = "ReadIngredient"
}

data class PageRecipe(val name: String, val serves: String?, val ingredients: List<ReadIngredient>) {
    override fun toString() = "PageRecipe"
}

enum class PageFailure { NO_RECIPE, CANT_REACH, REFUSED }

sealed interface PageRead {
    data class Found(val recipes: List<PageRecipe>) : PageRead
    data class Failed(val why: PageFailure) : PageRead
}

/** Main-safe; throws only cancellation. */
interface RecipePageReader {
    suspend fun read(link: String): PageRead
}
