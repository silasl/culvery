package uk.co.siland.culvery.provider.shopping_recipes_web

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.co.siland.culvery.capability.shopping.recipes.PageFailure
import uk.co.siland.culvery.capability.shopping.recipes.PageRead
import uk.co.siland.culvery.capability.shopping.recipes.PageRecipe
import uk.co.siland.culvery.capability.shopping.recipes.RecipePageReader

/** Holds the app's one [SafeFetch], so one fetch at a time holds across every link. */
@Singleton
class WebRecipeReader internal constructor(makeFetch: () -> SafeFetch) : RecipePageReader {
    internal constructor(fetch: SafeFetch) : this({ fetch })

    @Inject
    constructor() : this({ SafeFetch() })

    // Built at the first read rather than with the Hilt graph.
    private val fetch by lazy(makeFetch)

    override suspend fun read(link: String): PageRead {
        val slug = goustoSlug(link)
        val fetched: Fetched
        val parse: (String) -> List<PageRecipe>
        if (slug != null) {
            fetched = fetch.get(GOUSTO_RECIPE_URL + slug, setOf("application/json"))
            parse = { listOfNotNull(goustoRecipe(it)) }
        } else {
            fetched = fetch.get(link)
            parse = ::recipesIn
        }
        return when (fetched) {
            Fetched.Unreachable -> PageRead.Failed(PageFailure.CANT_REACH)
            is Fetched.Refused -> PageRead.Failed(PageFailure.REFUSED)
            is Fetched.Page -> {
                val recipes = withContext(Dispatchers.Default) { parse(fetched.text) }
                if (recipes.isEmpty()) PageRead.Failed(PageFailure.NO_RECIPE) else PageRead.Found(recipes)
            }
        }
    }

    override suspend fun photo(address: String): ByteArray? =
        (fetch.get(address, PHOTO_TYPES, PHOTO_MAX_BYTES) as? Fetched.Page)?.bytes
}
