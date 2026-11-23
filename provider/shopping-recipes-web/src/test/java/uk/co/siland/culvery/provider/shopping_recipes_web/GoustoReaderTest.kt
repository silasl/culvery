package uk.co.siland.culvery.provider.shopping_recipes_web

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import uk.co.siland.culvery.capability.shopping.recipes.Aside
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient

class GoustoReaderTest {
    private val answer = checkNotNull(javaClass.getResource("/gousto/recipe.json")).readText()

    @Test
    fun theSlugIsTheLastPartOfACookbookLink() {
        assertThat(goustoSlug("https://www.gousto.co.uk/cookbook/pies/parsnip-crumble")).isEqualTo("parsnip-crumble")
        assertThat(goustoSlug("https://gousto.co.uk/cookbook/parsnip-crumble?utm=x")).isEqualTo("parsnip-crumble")
    }

    @Test
    fun aTrailingSlashKeepsTheSlug() {
        assertThat(goustoSlug("https://www.gousto.co.uk/cookbook/parsnip-crumble/")).isEqualTo("parsnip-crumble")
    }

    @Test
    fun anEncodedSlashOrQuestionMarkHasNoSlug() {
        assertThat(goustoSlug("https://www.gousto.co.uk/cookbook/x%2F..%2F..%2Fother")).isNull()
        assertThat(goustoSlug("https://www.gousto.co.uk/cookbook/parsnip-crumble%3Fx=1")).isNull()
    }

    @Test
    fun anotherSiteHasNoSlug() {
        assertThat(goustoSlug("https://example.com/cookbook/parsnip-crumble")).isNull()
        assertThat(goustoSlug("https://www.gousto.co.uk/menu/parsnip-crumble")).isNull()
        assertThat(goustoSlug("https://gousto.co.uk.example.com/cookbook/parsnip-crumble")).isNull()
        assertThat(goustoSlug("https://www.gousto.co.uk/cookbook")).isNull()
        assertThat(goustoSlug("not a link")).isNull()
    }

    @Test
    fun fourPortionsAreTaken() {
        val recipe = goustoRecipe(answer)!!

        assertThat(recipe.name).isEqualTo("Parsnip and quince crumble")
        assertThat(recipe.serves).isEqualTo("4")
        assertThat(recipe.ingredients.take(4)).containsExactly(
            ReadIngredient("Quince paste", "40g"),
            ReadIngredient("Hard cheese", "2 x 40g"),
            ReadIngredient("Parsnip", "2"),
            ReadIngredient("Oat flakes", ""),
        ).inOrder()
    }

    @Test
    fun theLargestIsTakenWhenThereIsNoFour() {
        val recipe = goustoRecipe(answer.replace("\"portions\": 4", "\"portions\": 3"))!!

        assertThat(recipe.serves).isEqualTo("3")
        assertThat(recipe.ingredients.map { it.name }.take(4))
            .containsExactly("Quince paste", "Hard cheese", "Parsnip", "Oat flakes").inOrder()
    }

    @Test
    fun basicsGoAsBasicsAndWaterIsLeftOut() {
        val basics = goustoRecipe(answer)!!.ingredients.drop(4)

        assertThat(basics).containsExactly(
            ReadIngredient("Olive oil", "", Aside.BASIC),
            ReadIngredient("Salt", "", Aside.BASIC),
        ).inOrder()
    }

    @Test
    fun anAnswerInAnotherShapeGivesNull() {
        assertThat(goustoRecipe("<html></html>")).isNull()
        assertThat(goustoRecipe("[]")).isNull()
        assertThat(goustoRecipe("""{"data":{"entry":{"title":"Soup"}}}""")).isNull()
        assertThat(goustoRecipe("""{"data":{"entry":{"title":"Soup","portion_sizes":[]}}}""")).isNull()
    }


    @Test
    fun aDeeplyNestedAnswerIsNoRecipe() {
        assertThat(goustoRecipe("""{"data": {"entry": """ + "[".repeat(1_000_000) + "]".repeat(1_000_000) + "}}")).isNull()
        assertThat(goustoRecipe("[".repeat(1_000_000))).isNull()
    }
}
