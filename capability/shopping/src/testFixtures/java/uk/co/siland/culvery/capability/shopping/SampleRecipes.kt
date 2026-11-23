package uk.co.siland.culvery.capability.shopping

import uk.co.siland.culvery.capability.shopping.recipes.PageFailure
import uk.co.siland.culvery.capability.shopping.recipes.PageRead
import uk.co.siland.culvery.capability.shopping.recipes.RecipePageReader

/** Hand-made pages by link, for tests and the debug build; an unknown link has no recipe. */
class SampleRecipeReader(val pages: MutableMap<String, PageRead> = mutableMapOf()) : RecipePageReader {
    /** How many pages were read. */
    var reads = 0
        private set

    /** Runs as each read answers, after its answer is taken. */
    var onRead: suspend (link: String) -> Unit = {}

    override suspend fun read(link: String): PageRead {
        reads++
        val answer = pages[link] ?: PageRead.Failed(PageFailure.NO_RECIPE)
        onRead(link)
        return answer
    }
}
