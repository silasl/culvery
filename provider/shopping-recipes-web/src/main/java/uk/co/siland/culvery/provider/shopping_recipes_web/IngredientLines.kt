package uk.co.siland.culvery.provider.shopping_recipes_web

import uk.co.siland.culvery.capability.shopping.recipes.Aside
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient

private const val NUMBER = """(?:\d+\s?[½¼¾⅓⅔]|\d+/\d+|\d+(?:\.\d+)?|[½¼¾⅓⅔])"""
private const val QUANTITY = """$NUMBER(?:\s?[-–]\s?$NUMBER)?"""
private const val END = """(?![a-z])"""

private val PHRASE = Regex("""^(good shake|pinch|handful|splash|knob) of\s+""", RegexOption.IGNORE_CASE)
private val COUNT = Regex("""^$QUANTITY(?:\s?[x×]\s?$QUANTITY)?""", RegexOption.IGNORE_CASE)
private val SYMBOL = Regex("""^\s?(?:kg|mg|g|ml|cl|l|fl\s?oz|oz|lbs?|cm)$END""", RegexOption.IGNORE_CASE)
private val IMPERIAL = Regex("""^\s*/\s*(?:$NUMBER\s?(?:fl\s?oz|oz|lbs?|pints?|in)$END\s*)+""", RegexOption.IGNORE_CASE)
private val SIZE = Regex("""^\s*(?:small|medium|large|level|heaped)$END""", RegexOption.IGNORE_CASE)
private val WORD = Regex(
    """^\s*(?:tsp|tbsp|teaspoons?|tablespoons?|cups?|pints?|litres?|bunch(?:es)?|tins?|cans?|packs?|packets?|jars?|""" +
        """cloves?|sticks?|sprigs?|pinch(?:es)?|handfuls?|knobs?|slices?)$END""",
    RegexOption.IGNORE_CASE,
)
private val OF = Regex("""^\s*of\s+""", RegexOption.IGNORE_CASE)
private val CUT = Regex(
    """[,(]|\s(?:chopped|sliced|cut into|finely|roughly|thinly|thickly|peeled|drained|grated|diced|crushed|halved|torn|minced)\b""",
    RegexOption.IGNORE_CASE,
)
private val JOINED = Regex("""\s(?:or|and)\s""", RegexOption.IGNORE_CASE)
private val TO_SERVE = Regex(""",?\s*to serve$""", RegexOption.IGNORE_CASE)

internal fun readLine(line: String): ReadIngredient {
    val whole = line.trim()
    val aside = if (whole.contains("(optional)", ignoreCase = true)) Aside.OPTIONAL else null
    if (TO_SERVE.containsMatchIn(whole)) {
        return ReadIngredient(whole.replace(TO_SERVE, "").capitalised(), "", Aside.TO_SERVE)
    }
    val (amount, rest) = takeAmount(whole)
    val name = CUT.find(rest)?.let { rest.substring(0, it.range.first) }?.trim() ?: rest
    if (name.isEmpty() || JOINED.containsMatchIn(name)) return ReadIngredient(whole.capitalised(), "", aside)
    return ReadIngredient(name.capitalised(), amount, aside)
}

/** The amount off the front of [line], a glued word unit spaced and an imperial pair dropped, and what follows it. */
private fun takeAmount(line: String): Pair<String, String> {
    PHRASE.find(line)?.let { return it.groupValues[1] to line.substring(it.range.last + 1) }
    val count = COUNT.find(line) ?: return "" to line
    val amount = StringBuilder(count.value)
    var rest = line.substring(count.range.last + 1)
    SYMBOL.find(rest)?.let {
        amount.append(it.value)
        rest = rest.substring(it.range.last + 1)
        IMPERIAL.find(rest)?.let { pair -> rest = rest.substring(pair.range.last + 1) }
    }
    for (part in listOf(SIZE, WORD)) {
        part.find(rest)?.let {
            amount.append(' ').append(it.value.trim())
            rest = rest.substring(it.range.last + 1)
        }
    }
    return amount.toString() to rest.trim().replace(OF, "")
}

private fun String.capitalised() = replaceFirstChar { it.uppercaseChar() }
