package uk.co.siland.culvery.capability.shopping.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The Shopping tab's layout values (10 §4.8), handoff px ÷ 1.5; provisional until the end-of-v1 design walk-through. */
internal object ShoppingDimens {
    // The add card and the list card: `surf`.
    val cardRadius = 24.dp
    val cardPaddingH = 20.dp
    val cardPaddingV = 19.dp

    /** Header to add card, and add card to list. */
    val cardGap = 15.dp

    // The add card: the field row and the chips 12 apart, Add 12 after the field.
    val addCardGap = 12.dp
    val addGap = 12.dp
    val chipGap = 9.dp
    val ruleWidth = 1.dp
    val ruleHeight = 28.dp
    val ruleGap = 6.dp
    val chipRowHeight = 48.dp

    /** A full row holds about 15 chips, so more favourites than this are never placed. */
    const val FAVOURITES_SHOWN_MAX = 40

    // The list: three columns, rows 48, a 20 circle with a 2 ring, the name 18 sp 12 after it.
    const val COLUMNS = 3
    val columnGap = 15.dp
    val itemHeight = 48.dp
    val itemRadius = 12.dp
    val circle = 20.dp
    val circleRing = 2.dp
    val circleGap = 12.dp
    val itemName = 18.sp
    val listFade = 48.dp

    // The recipe cards: a square photo the card's height at the left, the words after it.
    val recipeCardHeight = 108.dp
    val recipeCardGap = 12.dp
    val recipeName = 17.sp
    val recipeWordsPaddingH = 16.dp
    val recipeWordsPaddingV = 10.dp
    val recipeBowl = 34.dp

    // The Cooking tag above a cooking card's name.
    val cookingTagText = 12.sp
    val cookingTagPaddingH = 9.dp
    val cookingTagPaddingV = 2.dp
    val cookingTagGap = 4.dp

    // A recipe's screen: each group's head 8 above its rows, the groups 20 apart.
    val groupHeadGap = 8.dp
    val groupGap = 20.dp
    val warning = 20.dp

    // The Home card (10 §4.9): the header, then two columns of 31 dp rows with the 20 dp circle and a 2 dp ring.
    val cardTitle = 20.sp
    val cardCount = 14.sp
    val cardTitleGap = 8.dp
    val cardHeaderGap = 12.dp
    val cardRowHeight = 31.dp
    val cardCircleGap = 11.dp
    val cardColumnGap = 12.dp
    val cardName = 16.sp
    val cardFoot = 13.sp
}
