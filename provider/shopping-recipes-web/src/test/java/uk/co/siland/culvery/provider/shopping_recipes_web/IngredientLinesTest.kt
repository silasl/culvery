package uk.co.siland.culvery.provider.shopping_recipes_web

import org.junit.Assert.assertEquals
import org.junit.Test
import uk.co.siland.culvery.capability.shopping.recipes.Aside
import uk.co.siland.culvery.capability.shopping.recipes.ReadIngredient

class IngredientLinesTest {
    private val lines = listOf(
        "2 tbsp olive oil" to ReadIngredient("Olive oil", "2 tbsp"),
        "2 onions, chopped" to ReadIngredient("Onions", "2"),
        "1kg/2lb 4oz lean beef mince" to ReadIngredient("Lean beef mince", "1kg"),
        "2 x 400g tins chopped tomatoes" to ReadIngredient("Chopped tomatoes", "2 x 400g tins"),
        "250ml/9fl oz red wine (optional)" to ReadIngredient("Red wine", "250ml", Aside.OPTIONAL),
        "1 large bunch fresh coriander leaves, roughly chopped" to ReadIngredient("Fresh coriander leaves", "1 large bunch"),
        "2 red peppers chopped into thin strips" to ReadIngredient("Red peppers", "2"),
        "300g broccoli cut into large florets" to ReadIngredient("Broccoli", "300g"),
        "½ tsp dried chilli flakes (optional)" to ReadIngredient("Dried chilli flakes", "½ tsp", Aside.OPTIONAL),
        "1½ tbsp dark brown sugar" to ReadIngredient("Dark brown sugar", "1½ tbsp"),
        "8 sundried tomatoes (preserved in olive oil), drained and thickly sliced" to ReadIngredient("Sundried tomatoes", "8"),
        "50g/2oz Parmesan (or a similar vegetarian alternative), finely grated" to ReadIngredient("Parmesan", "50g"),
        "12 lasagne sheets " to ReadIngredient("Lasagne sheets", "12"),
        "good shake of Worcestershire sauce" to ReadIngredient("Worcestershire sauce", "good shake"),
        "1 beef stock cube" to ReadIngredient("Beef stock cube", "1"),
        "Extra-virgin olive oil" to ReadIngredient("Extra-virgin olive oil", ""),
        "salt and freshly ground black pepper" to ReadIngredient("Salt and freshly ground black pepper", ""),
        "1 cinnamon stick or ½ tsp ground cinnamon" to ReadIngredient("1 cinnamon stick or ½ tsp ground cinnamon", ""),
        "lime wedges, rice and soured cream, to serve" to ReadIngredient("Lime wedges, rice and soured cream", "", Aside.TO_SERVE),
        "1sprig fresh rosemary" to ReadIngredient("Fresh rosemary", "1 sprig"),
        "1 tbsp finely chopped parsley" to ReadIngredient("Finely chopped parsley", "1 tbsp"),
        "3 tbsp freshly chopped coriander" to ReadIngredient("Freshly chopped coriander", "3 tbsp"),
        "1 tbsp roughly chopped fresh parsley" to ReadIngredient("Roughly chopped fresh parsley", "1 tbsp"),
        "500g lean minced beef" to ReadIngredient("Lean minced beef", "500g"),
        "400g ripe peeled tomatoes" to ReadIngredient("Ripe peeled tomatoes", "400g"),
        "2 carrots peeled and finely diced" to ReadIngredient("Carrots", "2"),
        "1 onion chopped" to ReadIngredient("Onion", "1"),
        "1 chicken breast cut into strips" to ReadIngredient("Chicken breast", "1"),
        "300g potatoes peeled and cut into chunks" to ReadIngredient("Potatoes", "300g"),
        "1 1/2 tsp ground cumin" to ReadIngredient("Ground cumin", "1 1/2 tsp"),
        "1\u00A0tbsp\u00A0olive oil" to ReadIngredient("Olive oil", "1 tbsp"),
        "1 medium-sized onion" to ReadIngredient("Onion", "1 medium-sized"),
    )

    @Test fun eachLineGivesItsNameAndAmount() = lines.forEach { (line, expected) -> assertEquals(line, expected, readLine(line)) }

    @Test fun aLineOfNothingKeepsNothing() = assertEquals(ReadIngredient("", ""), readLine("   "))
}
