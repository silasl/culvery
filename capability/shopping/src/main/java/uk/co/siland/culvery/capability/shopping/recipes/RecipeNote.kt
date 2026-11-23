package uk.co.siland.culvery.capability.shopping.recipes

import java.net.URI
import java.net.URISyntaxException
import uk.co.siland.culvery.capability.shopping.cleanName
import uk.co.siland.culvery.core.plugin.textKey

const val NOTE_MAX_CHARS = 8_192
const val CUPBOARD_HEAD = "Cupboard:"

/** Written after a cupboard line's amount by [noteFrom], and read back by [teaches]. */
internal const val OPTIONAL_NOTE = "optional"
internal const val TO_SERVE_NOTE = "to serve"

private val LINK = Regex("""https?://\S+""")
internal val SERVES = Regex("""^serves\b""", RegexOption.IGNORE_CASE)
private val BRACKET = Regex("""^(.*)\(([^()]*)\)$""")

/** Hides what a recipe holds from any log or failure message. */
data class Ingredient(val name: String, val amount: String, val cupboard: Boolean) {
    override fun toString() = "Ingredient"
}

/** A cupboard line teaches the shopping list's memory unless it is optional or only for serving. */
val Ingredient.teaches: Boolean
    get() = cupboard && !amount.contains(OPTIONAL_NOTE, ignoreCase = true) && !amount.contains(TO_SERVE_NOTE, ignoreCase = true)

data class RecipeNote(val link: String?, val serves: String?, val ingredients: List<Ingredient>) {
    override fun toString() = "RecipeNote"
}

fun linkIn(text: String): String? = LINK.find(text)?.value

fun siteOf(link: String): String? =
    try {
        URI(link).host?.removePrefix("www.")
    } catch (_: URISyntaxException) {
        null
    }

/** Whether a typed title is blank or is only a link, so no person named the recipe. */
internal fun isBlankOrLink(title: String): Boolean {
    val typed = title.trim()
    return typed.isEmpty() || linkIn(typed) == typed
}

fun parseNote(title: String, note: String): RecipeNote {
    val lines = note.split("\r\n", "\n").map { it.trim() }
    val link = linkIn(note) ?: linkIn(title)
    val linkLine = lines.indexOfFirst { linkIn(it) != null }
    val servesLine = lines.indexOfFirst { SERVES.containsMatchIn(it) }
    val byName = LinkedHashMap<String, Ingredient>()
    var cupboard = false
    for ((at, line) in lines.withIndex()) {
        if (line.isEmpty() || at == linkLine || at == servesLine) continue
        val key = textKey(line)
        if (key == "cupboard" || key == "cupboard:") {
            cupboard = true
            continue
        }
        val bracket = BRACKET.matchEntire(line)
        val name = cleanName(bracket?.groupValues?.get(1) ?: line)
        if (name.isEmpty()) continue
        val amount = bracket?.groupValues?.get(2)?.trim().orEmpty()
        byName.merge(textKey(name), Ingredient(name, amount, cupboard)) { first, next ->
            first.copy(amount = listOf(first.amount, next.amount).filter { it.isNotEmpty() }.joinToString(" + "))
        }
    }
    return RecipeNote(link, servesLine.takeIf { it >= 0 }?.let { lines[it] }, byName.values.toList())
}

fun writeNote(note: RecipeNote): String {
    fun line(i: Ingredient) = if (i.amount.isEmpty()) i.name else "${i.name} (${i.amount})"
    val (cupboard, toBuy) = note.ingredients.partition { it.cupboard }
    val sections = listOf(
        listOfNotNull(note.link, note.serves),
        toBuy.map(::line),
        if (cupboard.isEmpty()) emptyList() else listOf(CUPBOARD_HEAD) + cupboard.map(::line),
    ).filter { it.isNotEmpty() }
    val lines = sections.flatMapIndexed { at, section -> if (at == 0) section else listOf("") + section }
    val kept = ArrayList<String>()
    var length = 0
    for (next in lines) {
        length += next.length + if (kept.isEmpty()) 0 else 1
        if (length > NOTE_MAX_CHARS) break
        kept += next
    }
    while (kept.lastOrNull() == "") kept.removeAt(kept.lastIndex)
    return kept.joinToString("\n")
}
