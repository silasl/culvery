package uk.co.siland.culvery.capability.shopping.recipes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 5.1: a recipe's note, read and written. */
class RecipeNoteTest {
    @Test fun theSpecsNoteReadsAsWritten() {
        val text = "https://example.com/chicken-traybake\nServes 4\n\nChicken thighs (600g)\nRed onions (2)\n\nCupboard:\nOlive oil (2 tbsp)\nLemon (optional)"
        val note = parseNote("Chicken traybake", text)
        assertEquals("https://example.com/chicken-traybake", note.link)
        assertEquals("Serves 4", note.serves)
        assertEquals(listOf(Ingredient("Chicken thighs", "600g", false), Ingredient("Red onions", "2", false),
            Ingredient("Olive oil", "2 tbsp", true), Ingredient("Lemon", "optional", true)), note.ingredients)
        assertEquals(text, writeNote(note))
    }

    @Test fun aHandTypedNoteNeedsNoLinkBracketsOrCupboard() =
        assertEquals(RecipeNote(null, null, listOf(Ingredient("Chopped tomatoes", "", false), Ingredient("Mince", "", false))),
            parseNote("Bolognese", "Chopped tomatoes\nMince"))

    @Test fun theLinkCanBeTheTitle() = assertEquals("https://example.com/a", parseNote("https://example.com/a", "").link)

    @Test fun aRepeatedNameCountsOnceAndJoinsItsAmounts() =
        assertEquals(listOf(Ingredient("Butter", "50g + 50g", false)), parseNote("x", "Butter (50g)\nCupboard:\nbutter (50g)").ingredients)

    @Test fun aRoughNoteStillParses() {
        val note = parseNote("x", "A\r\nCUPBOARD\r\n()\r\n(2)\r\n🍋 Lemon (1)\r\n" + "b".repeat(8_000))
        assertEquals(listOf("A", "🍋 Lemon", "b".repeat(100)), note.ingredients.map { it.name })
        assertEquals(listOf(false, true, true), note.ingredients.map { it.cupboard })
    }

    @Test fun aLongNoteIsCutAtAWholeLine() {
        val note = RecipeNote(null, null, (1..2_000).map { Ingredient("Item $it", "1", false) })
        val text = writeNote(note)
        assertTrue(text.length <= NOTE_MAX_CHARS)
        assertTrue(text.lines().last().matches(Regex("""Item \d+ \(1\)""")))
    }

    @Test fun onlyAPlainCupboardLineTeaches() = assertEquals(listOf(true, false, false, false),
        listOf(Ingredient("Oil", "2 tbsp", true), Ingredient("Lemon", "optional", true), Ingredient("Rice", "To serve", true), Ingredient("Mince", "", false)).map { it.teaches })

    @Test fun theSiteDropsWww() = assertEquals("example.com", siteOf("https://www.example.com/a?b"))

    @Test fun nothingPrintsItsWords() = assertFalse(parseNote("Secret pie", "Eel (1)").toString().contains("Eel"))
}
