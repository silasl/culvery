package uk.co.siland.culvery.capability.shopping.recipes

import uk.co.siland.culvery.core.plugin.textKey

// Never a word that is also a fresh food: the last-word match would take "Red pepper" with it.
private val BUILT_IN_WORDS = listOf(
    "oil", "butter", "flour", "cornflour", "sugar", "salt", "black pepper", "white pepper", "cayenne pepper",
    "vinegar", "soy sauce", "worcestershire sauce", "fish sauce", "tomato purée", "mustard", "garlic",
    "baking powder", "bicarbonate of soda", "bicarbonate", "honey", "syrup", "yeast", "cocoa powder",
    "stock cube", "stock cubes", "stock pot", "stock pots", "mixed herbs", "mixed spice", "herbes de provence",
    "dried oregano", "dried thyme", "dried basil", "dried rosemary", "dried sage", "dried parsley", "dried mint",
    "dried herbs", "bay leaf", "bay leaves", "cumin", "ground coriander", "coriander seeds", "cumin seeds",
    "fennel seeds", "paprika", "turmeric", "cinnamon", "nutmeg", "allspice", "garam masala",
    "curry powder", "chilli powder", "chilli flakes", "garlic powder", "onion powder", "ground ginger",
    "ground almonds", "vanilla extract", "vanilla essence", "tabasco", "ketchup",
    "salt and pepper", "tomato paste", "oyster sauce", "mustard seeds", "peppercorns", "garlic purée", "italian seasoning",
)

internal val BUILT_IN_CUPBOARD: Set<String> = BUILT_IN_WORDS.mapTo(HashSet()) { textKey(it) }

fun cupboardKeys(notes: List<RecipeNote>): Set<String> =
    BUILT_IN_CUPBOARD + notes.flatMap { it.ingredients }.filter { it.teaches }.map { textKey(it.name) }

fun isCupboard(name: String, keys: Set<String>): Boolean {
    val key = textKey(name)
    val words = key.split(' ')
    return key in keys || words.last() in keys || (words.size >= 2 && words.takeLast(2).joinToString(" ") in keys)
}

fun noteFrom(link: String, recipe: PageRecipe, keys: Set<String>): RecipeNote {
    val ingredients = recipe.ingredients.map { read ->
        when (read.aside) {
            Aside.OPTIONAL -> Ingredient(read.name, withNote(read.amount, OPTIONAL_NOTE), true)
            Aside.TO_SERVE -> Ingredient(read.name, withNote(read.amount, TO_SERVE_NOTE), true)
            Aside.BASIC -> Ingredient(read.name, read.amount, true)
            null -> Ingredient(read.name, read.amount, isCupboard(read.name, keys))
        }
    }
    return RecipeNote(link, recipe.serves?.let(::servesLine), ingredients)
}

private val SERVES_NUMBER = Regex("""\d+(?:\s*[-–]\s*\d+)?""")
private val SPACES = Regex("""\s+""")

// Only a line parseNote reads back as the serves line, so a yield is never taken for an ingredient.
private fun servesLine(yield: String): String? {
    val text = yield.replace(SPACES, " ").trim()
    if (SERVES.containsMatchIn(text)) return text
    return SERVES_NUMBER.find(text)?.let { "Serves ${it.value}" }
}

private fun withNote(amount: String, note: String) = if (amount.isEmpty()) note else "$amount, $note"
