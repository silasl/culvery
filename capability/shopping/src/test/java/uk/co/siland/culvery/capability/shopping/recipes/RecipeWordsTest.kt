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
        assertThat(recipeDetails("Serves 6", 9, unchecked = false)).isEqualTo("Serves 6 · 9 to buy")
        assertThat(recipeDetails(null, 9, unchecked = false)).isEqualTo("9 to buy")
        assertThat(recipeDetails("Serves 6", 0, unchecked = false)).isEqualTo("Serves 6")
        assertThat(recipeDetails(null, 0, unchecked = false)).isNull()
        assertThat(recipeDetails(null, 1, unchecked = false)).isEqualTo("1 to buy")
    }

    @Test
    fun notCheckedLeadsTheDetails() {
        assertThat(recipeDetails("Serves 4", 15, unchecked = true)).isEqualTo("Not checked · 15 to buy")
        assertThat(recipeDetails(null, 15, unchecked = true)).isEqualTo("Not checked · 15 to buy")
        assertThat(recipeDetails("Serves 4", 0, unchecked = true)).isEqualTo("Not checked")
        assertThat(recipeDetails(null, 0, unchecked = true)).isEqualTo("Not checked")
    }

    @Test
    fun notChecked() {
        assertThat(NOT_CHECKED).isEqualTo("Not checked")
        assertThat(notCheckedLine("Google Tasks"))
            .isEqualTo("Read from the page’s text, so it may be wrong. Check it against the recipe; change it in Google Tasks if it’s wrong.")
        assertThat(MARK_AS_CHECKED).isEqualTo("Mark as checked")
        assertThat(MARKED_AS_CHECKED).isEqualTo("Marked as checked")
    }

    @Test
    fun cookingDetails() {
        assertThat(cookingDetails(3, unchecked = false)).isEqualTo("3 still to buy")
        assertThat(cookingDetails(1, unchecked = false)).isEqualTo("1 still to buy")
        assertThat(cookingDetails(0, unchecked = false)).isEqualTo("Ready to cook")
        assertThat(cookingDetails(3, unchecked = true)).isEqualTo("Not checked · 3 still to buy")
        assertThat(cookingDetails(0, unchecked = true)).isEqualTo("Not checked · Ready to cook")
        assertThat(listOf(COOKING, READY_TO_COOK, COOKED, TAKEN_OFF_COOKING)).containsExactly("Cooking", "Ready to cook", "Cooked", "Taken off Cooking").inOrder()
    }
}
