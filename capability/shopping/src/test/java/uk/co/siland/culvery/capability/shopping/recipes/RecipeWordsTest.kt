package uk.co.siland.culvery.capability.shopping.recipes

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** 24 §5.6, §5.8: the words on the recipes' screens, verbatim. */
class RecipeWordsTest {
    @Test
    fun addToList() {
        assertThat(addToList(6)).isEqualTo("Add 6 to the list")
    }

    @Test
    fun addedFrom() {
        assertThat(addedFrom(6, "Chilli")).isEqualTo("Added 6 from Chilli.")
    }

    @Test
    fun cantReachSite() {
        assertThat(cantReachSite("example.com")).isEqualTo("Can’t reach example.com. Try again when the internet is back.")
    }

    @Test
    fun recipesHint() {
        assertThat(recipesHint("Google Tasks")).isEqualTo("Add a recipe from your phone: put its link in the Recipes list in Google Tasks.")
    }

    @Test
    fun recipeDetails() {
        assertThat(recipeDetails("Serves 6", 9)).isEqualTo("Serves 6 · 9 to buy")
        assertThat(recipeDetails(null, 9)).isEqualTo("9 to buy")
        assertThat(recipeDetails("Serves 6", 0)).isEqualTo("Serves 6")
        assertThat(recipeDetails(null, 0)).isNull()
        assertThat(recipeDetails(null, 1)).isEqualTo("1 to buy")
    }
}
