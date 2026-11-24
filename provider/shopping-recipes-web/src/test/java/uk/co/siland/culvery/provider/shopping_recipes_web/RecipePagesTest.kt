package uk.co.siland.culvery.provider.shopping_recipes_web

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import uk.co.siland.culvery.capability.shopping.recipes.PageRecipe
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient

class RecipePagesTest {
    private fun page(name: String): String =
        checkNotNull(javaClass.getResource("/pages/$name")) { name }.readText()

    private fun blocks(vararg json: String): String =
        json.joinToString("", "<html><head>", "</head><body></body></html>") {
            """<script type="application/ld+json">$it</script>"""
        }

    @Test
    fun aCleanPageGivesItsRecipe() {
        val expected = PageRecipe(
            "Turnip & quince bake",
            "Serves 6",
            listOf(
                ReadIngredient("Turnips", "3"),
                ReadIngredient("Quince paste", "2 tbsp"),
                ReadIngredient("Hard cheese", "100g"),
            ),
            null,
        )

        assertThat(recipesIn(page("clean.html"))).containsExactly(expected)
    }

    @Test
    fun aRecipeInsideAGraphIsFound() {
        val recipes = recipesIn(page("graph.html"))

        assertThat(recipes.map { it.name }).containsExactly("Parsnip crumble")
        assertThat(recipes.single().serves).isEqualTo("4")
        assertThat(recipes.single().ingredients)
            .containsExactly(ReadIngredient("Parsnips", "4"), ReadIngredient("Oats", "50g")).inOrder()
    }

    @Test
    fun aTypeListIsRead() {
        val html = blocks("""{"@type": ["Recipe", "NewsArticle"], "name": "Swede mash", "recipeIngredient": ["1 swede"]}""")

        assertThat(recipesIn(html).map { it.name }).containsExactly("Swede mash")
    }

    @Test
    fun aPageWithTwoRecipesGivesBothInOrder() {
        assertThat(recipesIn(page("two.html")).map { it.name })
            .containsExactly("Celeriac soup", "Kohlrabi slaw").inOrder()
    }

    @Test
    fun aPageWithNoRecipeGivesNone() {
        assertThat(recipesIn(page("none.html"))).isEmpty()
    }

    @Test
    fun aBrokenBlockIsSkippedAndTheNextRead() {
        val html = blocks(
            """{"@type": "Recipe", "name": "Half a recipe", "recipeIngredient": ["1 be""",
            """{"@type": "Recipe", "name": "Beetroot salad", "recipeIngredient": ["2 beetroots"]}""",
        )

        assertThat(recipesIn(html).map { it.name }).containsExactly("Beetroot salad")
    }

    @Test
    fun aBlankLineAmongRealOnesIsLeftOut() {
        val html = blocks("""{"@type": "Recipe", "name": "Leek tart", "recipeIngredient": ["2 leeks", "  ", "", "1 egg"]}""")

        assertThat(recipesIn(html).single().ingredients)
            .containsExactly(ReadIngredient("Leeks", "2"), ReadIngredient("Egg", "1")).inOrder()
    }

    @Test
    fun aRecipeOfOnlyBlankLinesIsLeftOut() {
        val html = blocks("""{"@type": "Recipe", "name": "Empty pie", "recipeIngredient": [" ", ""]}""")

        assertThat(recipesIn(html)).isEmpty()
    }

    @Test
    fun aNumberYieldIsRead() {
        val html = blocks("""{"@type": "Recipe", "name": "Radish pickle", "recipeYield": 5, "recipeIngredient": ["10 radishes"]}""")

        assertThat(recipesIn(html).single().serves).isEqualTo("5")
    }

    @Test
    fun aDeeplyNestedBlockIsLeftOutAndTheGoodOneIsStillFound() {
        val good = """{"@type": "Recipe", "name": "Leek tart", "recipeIngredient": ["2 leeks"]}"""
        val nested = "[".repeat(1_000_000) + "]".repeat(1_000_000)
        val graphs = """{"@graph": """.repeat(40) + good + "}".repeat(40)
        val unclosed = "[".repeat(1_000_000)

        assertThat(recipesIn(blocks(nested, good, graphs, unclosed)).map { it.name }).containsExactly("Leek tart")
    }

    private fun withImage(image: String) =
        blocks("""{"@type": "Recipe", "name": "Carrot loaf", "image": $image, "recipeIngredient": ["2 carrots"]}""")

    @Test
    fun anImageStringIsThePhoto() {
        assertThat(recipesIn(page("image-string.html")).single().photo).isEqualTo("https://example.com/p/a.jpg")
    }

    @Test
    fun theFirstOfAnImageListIsThePhoto() {
        assertThat(recipesIn(page("image-list.html")).single().photo).isEqualTo("https://example.com/p/first.jpg")
    }

    @Test
    fun anImageObjectsUrlIsThePhoto() {
        assertThat(recipesIn(page("image-object.html")).single().photo).isEqualTo("https://example.com/p/obj.jpg")
    }

    @Test
    fun ogImageIsUsedWhenTheRecipeHasNone() {
        assertThat(recipesIn(page("og-only.html")).single().photo).isEqualTo("https://example.com/p/og.jpg")
    }

    @Test
    fun aRecipesOwnImageBeatsOgImage() {
        val html = page("og-only.html").replace("\"recipeIngredient\"", "\"image\": \"https://example.com/p/own.jpg\", \"recipeIngredient\"")

        assertThat(recipesIn(html).single().photo).isEqualTo("https://example.com/p/own.jpg")
    }

    @Test
    fun anImageThatIsNotAnHttpsAddressIsNoPhoto() {
        listOf(
            "\"data:image/png;base64,AAAA\"",
            "\"/p/a.jpg\"",
            "\"http://example.com/a.jpg\"",
            """{"@type":"ImageObject"}""",
        ).forEach { assertThat(recipesIn(withImage(it)).single().photo).isNull() }
    }

    @Test
    fun aPageWithNoImageHasNoPhoto() {
        assertThat(recipesIn(page("clean.html")).single().photo).isNull()
    }

    @Test
    fun anUnusableImageFallsBackToOgImage() {
        val html = page("og-only.html").replace("\"recipeIngredient\"", "\"image\": \"/p/a.jpg\", \"recipeIngredient\"")

        assertThat(recipesIn(html).single().photo).isEqualTo("https://example.com/p/og.jpg")
    }

    @Test
    fun anOgImageThatIsNotHttpsIsNoPhoto() {
        val html = page("og-only.html").replace("https://example.com/p/og.jpg", "http://example.com/p/og.jpg")

        assertThat(recipesIn(html).single().photo).isNull()
    }
}
