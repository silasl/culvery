package uk.co.siland.culvery.capability.shopping

import uk.co.siland.culvery.capability.shopping.recipes.PageFailure
import uk.co.siland.culvery.capability.shopping.recipes.PageRead
import uk.co.siland.culvery.capability.shopping.recipes.PageRecipe
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient
import uk.co.siland.culvery.capability.shopping.recipes.RecipePageReader

/** Hand-made pages by link, for tests and the debug build; an unknown link has no recipe. */
class SampleRecipeReader(
    val pages: MutableMap<String, PageRead> = mutableMapOf(),
    val photos: MutableMap<String, ByteArray> = mutableMapOf(),
    private val drawn: (String) -> ByteArray? = { null },
) : RecipePageReader {
    /** How many pages were read. */
    var reads = 0
        private set

    /** How many pictures were asked for. */
    var photoReads = 0
        private set

    /** Runs as each read answers, after its answer is taken. */
    var onRead: suspend (link: String) -> Unit = {}

    override suspend fun read(link: String): PageRead {
        reads++
        val answer = pages[link] ?: PageRead.Failed(PageFailure.NO_RECIPE)
        onRead(link)
        return answer
    }

    /** Runs as each picture is asked for, before it answers. */
    var onPhoto: suspend (address: String) -> Unit = {}

    override suspend fun photo(address: String): ByteArray? {
        photoReads++
        onPhoto(address)
        return photos[address] ?: drawn(address)
    }
}

private const val MYSTERY_STEW = "https://example.com/mystery-stew"
private const val CHICKEN_TRAYBAKE = "https://example.com/chicken-traybake"
private const val TOMATO_GNOCCHI_BAKE = "https://example.com/tomato-gnocchi-bake"

/** Where the sample traybake's page says its photo is; the debug build draws the picture itself. */
const val SAMPLE_TRAYBAKE_PHOTO = "https://example.com/photos/chicken-traybake.jpg"

/** The sample household's pages: the traybake is read for its photo alone, the mystery stew is found but its one line doesn't read back, so it is unreadable and no other reader is asked, and the gnocchi is read from its page's text, so it is not checked. */
fun sampleHouseholdPages(): MutableMap<String, PageRead> = mutableMapOf(
    CHICKEN_TRAYBAKE to PageRead.Found(listOf(PageRecipe("Chicken traybake", null, listOf(ReadIngredient("Chicken thighs", "600g")), SAMPLE_TRAYBAKE_PHOTO, guessed = false))),
    MYSTERY_STEW to PageRead.Found(listOf(PageRecipe("Mystery stew", null, listOf(ReadIngredient("Cupboard", "")), null, guessed = false))),
    TOMATO_GNOCCHI_BAKE to PageRead.Found(
        listOf(
            PageRecipe(
                "Tomato gnocchi bake", null,
                listOf(ReadIngredient("Cherry tomatoes", "500g"), ReadIngredient("Potato gnocchi", "500g"), ReadIngredient("Garlic", "4 cloves"), ReadIngredient("Mozzarella", "125g")),
                null, guessed = true,
            ),
        ),
    ),
)

private val CHILLI_BUY = listOf(
    "Beef mince (500g)", "Red onions (2)", "Garlic (3 cloves)", "Red pepper (2)", "Carrots (2)", "Chopped tomatoes (2 tins)",
    "Kidney beans (2 tins)", "Tomato puree (2 tbsp)", "Beef stock (500ml)", "Rice (300g)", "Soured cream (150ml)", "Coriander (1 bunch)",
)
private val CHILLI_CUPBOARD = listOf("Olive oil (2 tbsp)", "Smoked paprika (2 tsp)", "Ground cumin (1 tsp)", "Chilli flakes (1 tsp)", "Lime (optional)")

/** Invented recipes for the debug build's sample household: a tidy one, one long enough to scroll, a link the sample reader can't read, and a link it reads from the page's text. */
val SAMPLE_RECIPES: List<Pair<String, String>> = listOf(
    "Chicken traybake" to """
        $CHICKEN_TRAYBAKE
        Serves 4

        Chicken thighs (600g)
        Red onions (2)
        Peppers (3)

        Cupboard:
        Olive oil (2 tbsp)
        Paprika (1 tsp)
        Lemon (optional)
    """.trimIndent(),
    "Sunday chilli" to "Serves 6\n\n" + CHILLI_BUY.joinToString("\n") + "\n\nCupboard:\n" + CHILLI_CUPBOARD.joinToString("\n"),
    MYSTERY_STEW to "",
    TOMATO_GNOCCHI_BAKE to "",
)
