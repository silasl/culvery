package uk.co.siland.culvery.capability.shopping.recipes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.7: the house cupboard list sorts a page's ingredients. */
class CupboardTest {
    private val keys = cupboardKeys(emptyList())

    @Test fun theBuiltInListMatchesByLastWords() {
        assertTrue(isCupboard("Olive oil", keys)); assertTrue(isCupboard("Garlic-infused oil", keys))
        assertTrue(isCupboard("Plain flour", keys)); assertTrue(isCupboard("Ground cumin", keys))
        assertFalse(isCupboard("Chicken thighs", keys)); assertFalse(isCupboard("Milk", keys))
        assertTrue(isCupboard("Black pepper", keys)); assertFalse(isCupboard("Red pepper", keys)); assertFalse(isCupboard("Red peppers", keys))
    }

    @Test fun theBuiltInListHoldsNoFreshFood() {
        listOf("Pepper", "Onion", "Tomato", "Lemon", "Thyme").forEach { assertFalse(it, isCupboard(it, keys)) }
        assertTrue(isCupboard("Bicarbonate of soda", keys)); assertTrue(isCupboard("Chicken stock cube", keys))
    }

    @Test fun aLineMovedBelowCupboardTeachesTheHouse() {
        val taught = cupboardKeys(listOf(parseNote("x", "Mince\nCupboard:\nTinned tomatoes (2)")))
        assertTrue(isCupboard("Tinned tomatoes", taught))
    }

    @Test fun anOptionalOrToServeLineTeachesNothing() {
        val taught = cupboardKeys(listOf(parseNote("x", "Cupboard:\nLemon (optional)\nRice (to serve)")))
        assertFalse(isCupboard("Lemon", taught)); assertFalse(isCupboard("Rice", taught))
    }

    @Test fun aPageBecomesANoteInTwoGroups() {
        val page = PageRecipe("Chilli", "6", listOf(ReadIngredient("Lean beef mince", "1kg"), ReadIngredient("Olive oil", "2 tbsp"),
            ReadIngredient("Red wine", "250ml", Aside.OPTIONAL), ReadIngredient("Rice", "", Aside.TO_SERVE), ReadIngredient("Salt", "", Aside.BASIC)), null, guessed = false)
        assertEquals("https://example.com/c\nServes 6\n\nLean beef mince (1kg)\n\nCupboard:\nOlive oil (2 tbsp)\nRed wine (250ml, optional)\nRice (to serve)\nSalt",
            writeNote(noteFrom("https://example.com/c", page, keys)))
    }

    @Test fun servesKeepsAWordedAnswerAsGiven() {
        val page = PageRecipe("x", "Serves 2-3", emptyList(), null, guessed = false)
        assertEquals("Serves 2-3", noteFrom("https://example.com/c", page, keys).serves)
        assertEquals(null, noteFrom("https://example.com/c", PageRecipe("x", null, emptyList(), null, guessed = false), keys).serves)
    }

    @Test fun everyYieldReadsBackAsTheServesLineAndNoIngredient() {
        val ingredients = listOf(ReadIngredient("Lean beef mince", "1kg"), ReadIngredient("Olive oil", "2 tbsp"))
        listOf("Makes 12", "4 servings", "6 people", "Serves 2-3", "4", "A crowd").forEach { yield ->
            val written = writeNote(noteFrom("https://example.com/c", PageRecipe("x", yield, ingredients, null, guessed = false), keys))
            assertEquals(yield, listOf("Lean beef mince", "Olive oil"), parseNote("x", written).ingredients.map { it.name })
        }
        assertEquals("Serves 12", noteFrom("https://example.com/c", PageRecipe("x", "Makes 12", ingredients, null, guessed = false), keys).serves)
        assertEquals(null, noteFrom("https://example.com/c", PageRecipe("x", "A crowd", ingredients, null, guessed = false), keys).serves)
    }

    @Test fun saltAndPepperIsCupboardButRedPepperIsNot() {
        assertTrue(isCupboard("Salt and pepper", keys)); assertFalse(isCupboard("Red pepper", keys))
    }

    @Test fun pageTypesHideTheirWords() {
        val page = PageRecipe("Secret", "4", listOf(ReadIngredient("Hidden", "1")), null, guessed = false)
        assertFalse(page.toString().contains("Secret")); assertFalse(page.ingredients[0].toString().contains("Hidden"))
    }
}
