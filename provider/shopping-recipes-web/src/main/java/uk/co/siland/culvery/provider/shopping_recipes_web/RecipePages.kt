package uk.co.siland.culvery.provider.shopping_recipes_web

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import uk.co.siland.culvery.capability.shopping.recipes.PageRecipe
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient

/** No recipe is looked for deeper than this, so a page can't nest its way to a stack overflow. */
private const val RECIPE_DEPTH_MAX = 32

private const val TEXT_LINES_MIN = 2
private const val TEXT_LINES_MAX = 60
private const val TEXT_LINE_MAX_CHARS = 200

private val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6")
private val INGREDIENTS_HEADING = Regex("ingredients:?", RegexOption.IGNORE_CASE)

internal fun recipesIn(html: String): List<PageRecipe> {
    val page = Jsoup.parse(html)
    val ogImage = page.selectFirst("meta[property=og:image]")?.attr("content")?.let { httpsOrNull(it) }
    var textTaken = false
    return page.select("script[type=application/ld+json]")
        .mapNotNull { block -> jsonOrNull(block.data()) }
        .flatMap { recipeObjects(it, 0) }
        .mapNotNull { json ->
            val ingredients = dataIngredients(json)
            when {
                ingredients.isNotEmpty() -> recipe(json, ingredients, ogImage, guessed = false)
                textTaken || json["name"].text().isNullOrBlank() -> null
                else -> {
                    textTaken = true
                    textIngredients(page)?.let { recipe(json, it, ogImage, guessed = true) }
                }
            }
        }
}

/** The lines of the first list after the page's "Ingredients" heading and before the next heading; null when there are not 2 to 60 of them or one is too long. */
private fun textIngredients(page: Document): List<ReadIngredient>? {
    val elements = page.allElements
    val heading = elements.indexOfFirst { it.normalName() in HEADINGS && INGREDIENTS_HEADING.matches(it.text().trim()) }
    if (heading < 0) return null
    val list = elements.subList(heading + 1, elements.size)
        .firstOrNull { it.normalName() in HEADINGS || it.normalName() == "ul" || it.normalName() == "ol" }
        ?.takeIf { it.normalName() !in HEADINGS } ?: return null
    val lines = list.children().filter { it.normalName() == "li" }
        .map { item -> item.clone().also { it.select("ul, ol").remove() }.text().trim() }
        .filter { it.isNotEmpty() }
    if (lines.size !in TEXT_LINES_MIN..TEXT_LINES_MAX || lines.any { it.length > TEXT_LINE_MAX_CHARS }) return null
    return lines.map { readLine(it) }
}

/** [address] when it is an absolute https address. */
internal fun httpsOrNull(address: String): String? =
    address.trim().takeIf { it.toHttpUrlOrNull()?.isHttps == true }

/** [text] as JSON, or null when it is broken or nested too deep to read. */
internal fun jsonOrNull(text: String): JsonElement? =
    try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        null
    } catch (_: StackOverflowError) {
        // The parser recurses once per nested array.
        null
    }

private fun recipeObjects(element: JsonElement, depth: Int): List<JsonObject> = when {
    depth >= RECIPE_DEPTH_MAX -> emptyList()
    element is JsonArray -> element.flatMap { recipeObjects(it, depth + 1) }
    element is JsonObject ->
        if (element.isRecipe()) listOf(element) else element["@graph"]?.let { recipeObjects(it, depth + 1) }.orEmpty()
    else -> emptyList()
}

private fun JsonObject.isRecipe(): Boolean = when (val type = this["@type"]) {
    is JsonPrimitive -> type.contentOrNull == "Recipe"
    is JsonArray -> type.any { (it as? JsonPrimitive)?.contentOrNull == "Recipe" }
    else -> false
}

private fun dataIngredients(json: JsonObject): List<ReadIngredient> =
    (json["recipeIngredient"] as? JsonArray).orEmpty()
        .mapNotNull { it.text() }
        .filter { it.isNotBlank() }
        .map { readLine(it) }

private fun recipe(json: JsonObject, ingredients: List<ReadIngredient>, ogImage: String?, guessed: Boolean): PageRecipe {
    val yieldValue = json["recipeYield"].let { if (it is JsonArray) it.firstOrNull() else it }
    val photo = photoOf(json) ?: ogImage
    return PageRecipe(json["name"].text().orEmpty(), yieldValue.text(), ingredients, photo, guessed)
}

private fun photoOf(json: JsonObject): String? {
    val image = json["image"].let { if (it is JsonArray) it.firstOrNull() else it }
    val address = if (image is JsonObject) image["url"].text() else image.text()
    return address?.let { httpsOrNull(it) }
}

private fun JsonElement?.text(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.let { Parser.unescapeEntities(it, false) }
