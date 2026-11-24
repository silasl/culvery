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
import org.jsoup.parser.Parser
import uk.co.siland.culvery.capability.shopping.recipes.PageRecipe

/** No recipe is looked for deeper than this, so a page can't nest its way to a stack overflow. */
private const val RECIPE_DEPTH_MAX = 32

internal fun recipesIn(html: String): List<PageRecipe> {
    val page = Jsoup.parse(html)
    val ogImage = page.selectFirst("meta[property=og:image]")?.attr("content")?.let { httpsOrNull(it) }
    return page.select("script[type=application/ld+json]")
        .mapNotNull { block -> jsonOrNull(block.data()) }
        .flatMap { recipeObjects(it, 0) }
        .mapNotNull { recipe(it, ogImage) }
}

/** [address] when it is an absolute https address. */
internal fun httpsOrNull(address: String): String? =
    address.trim().takeIf { it.toHttpUrlOrNull()?.scheme == "https" }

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

private fun recipe(json: JsonObject, ogImage: String?): PageRecipe? {
    val ingredients = (json["recipeIngredient"] as? JsonArray).orEmpty()
        .mapNotNull { it.text() }
        .filter { it.isNotBlank() }
        .map { readLine(it) }
    if (ingredients.isEmpty()) return null
    val yieldValue = json["recipeYield"].let { if (it is JsonArray) it.firstOrNull() else it }
    val photo = if (json.containsKey("image")) photoOf(json) else ogImage
    return PageRecipe(json["name"].text().orEmpty(), yieldValue.text(), ingredients, photo)
}

private fun photoOf(json: JsonObject): String? {
    val image = json["image"].let { if (it is JsonArray) it.firstOrNull() else it }
    val address = if (image is JsonObject) image["url"].text() else image.text()
    return address?.let { httpsOrNull(it) }
}

private fun JsonElement?.text(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.let { Parser.unescapeEntities(it, false) }
