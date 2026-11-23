package uk.co.siland.culvery.provider.shopping_recipes_web

import uk.co.siland.culvery.capability.shopping.recipes.Aside
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient

private const val NUMBER = """(?:\d+\s\d+/\d+|\d+\s?[½¼¾⅓⅔]|\d+/\d+|\d+(?:\.\d+)?|[½¼¾⅓⅔])"""
private const val QUANTITY = """$NUMBER(?:\s?[-–]\s?$NUMBER)?"""
private const val END = """(?![a-z])"""

private val PHRASE = Regex("""^(good shake|pinch|handful|splash|knob) of\s+""", RegexOption.IGNORE_CASE)
private val COUNT = Regex("""^$QUANTITY(?:\s?[x×]\s?$QUANTITY)?""", RegexOption.IGNORE_CASE)
private val SYMBOL = Regex("""^\s?(?:kg|mg|g|ml|cl|l|fl\s?oz|oz|lbs?|cm)$END""", RegexOption.IGNORE_CASE)
private val IMPERIAL = Regex("""^\s*/\s*(?:$NUMBER\s?(?:fl\s?oz|oz|lbs?|pints?|in)$END\s*)+""", RegexOption.IGNORE_CASE)
private val SIZE = Regex("""^\s*(?:small|medium|large|level|heaped)(?:-sized)?$END""", RegexOption.IGNORE_CASE)
private val WORD = Regex(
    """^\s*(?:tsp|tbsp|teaspoons?|tablespoons?|cups?|pints?|litres?|bunch(?:es)?|tins?|cans?|packs?|packets?|jars?|""" +
        """cloves?|sticks?|sprigs?|pinch(?:es)?|handfuls?|knobs?|slices?)$END""",
    RegexOption.IGNORE_CASE,
)
private val OF = Regex("""^\s*of\s+""", RegexOption.IGNORE_CASE)
private val ASIDE_MARK = Regex("""[,(]""")
private val PREPARATION = setOf(
    "chopped", "sliced", "cut", "finely", "roughly", "thinly", "thickly", "peeled",
    "drained", "grated", "diced", "crushed", "halved", "torn", "minced",
)
private val PREPARATION_START = Regex("""\s(?:${PREPARATION.joinToString("|")})\b""", RegexOption.IGNORE_CASE)
private val TAIL_START = setOf("into", "in", "to", "for")
private val SPACES = Regex("""\s+""")
private val JOINED = Regex("""\s(?:or|and)\s""", RegexOption.IGNORE_CASE)
private val TO_SERVE = Regex(""",?\s*to serve$""", RegexOption.IGNORE_CASE)

internal fun readLine(line: String): ReadIngredient {
    // A page's &nbsp; arrives as U+00A0, which no \s here matches.
    val whole = line.replace('\u00A0', ' ').trim()
    val aside = if (whole.contains("(optional)", ignoreCase = true)) Aside.OPTIONAL else null
    if (TO_SERVE.containsMatchIn(whole)) {
        return ReadIngredient(whole.replace(TO_SERVE, "").capitalised(), "", Aside.TO_SERVE)
    }
    val (amount, rest) = takeAmount(whole)
    val name = cut(rest)
    if (name.isEmpty() || JOINED.containsMatchIn(name)) return ReadIngredient(whole.capitalised(), "", aside)
    return ReadIngredient(name.capitalised(), amount, aside)
}

/** The amount off the front of [line], and what follows it; an imperial pair after a metric amount is dropped. */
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

/** [rest] up to its first comma or bracket, less a trailing preparation phrase; a preparation word before the food stays. */
private fun cut(rest: String): String {
    val head = ASIDE_MARK.find(rest)?.let { rest.substring(0, it.range.first) } ?: rest
    val start = PREPARATION_START.findAll(head).firstOrNull { isPreparation(head.substring(it.range.first)) }
    return (start?.let { head.substring(0, it.range.first) } ?: head).trim()
}

private fun isPreparation(tail: String): Boolean {
    for (word in tail.trim().lowercase().split(SPACES)) {
        if (word in TAIL_START) return true
        if (word !in PREPARATION && !word.endsWith("ly") && word != "and" && word != "or") return false
    }
    return true
}

private fun String.capitalised() = replaceFirstChar { it.uppercaseChar() }
