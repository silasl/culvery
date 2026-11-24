# Culvery 25: Cooking — design

**Date:** 2026-11-24. **Follows:** Plans 24 and 24b (Recipes, recipe photos), merged to main at ce3317ea. **Branch:** `plan-25-cooking`. **Size:** a small project; this is the short design.

## 1. What and why
The user: "is there some way we can indicate that a recipe is currently on the shopping list and then remove it once its items are ticked off… it'd have to differentiate between duplicate items for different recipes and also understand that some items might have been removed or added". Asked what the mark is for: "knowing what I was cooking". Asked whether recipes go on days: "just a set of recipes - no days".

So: the wall shows the recipes the house is cooking soon, and for each whether its shopping is done.

## 2. Goals, non-goals, anti-goals
- **Goals:** adding a recipe's ingredients puts it in a **Cooking** set; its card says how many are still to buy, then that it is ready to cook; it stays until someone says it is cooked.
- **Non-goals:** days or a meal plan on the calendar; amounts ("you need 250 g and have 500"); anything on a phone; a history of what was cooked; a line on Home; a way to join without adding to the list; a status line on the recipe's screen.
- **Anti-goals:** the wall writing to shopping items' notes or to a recipe's note (Plan 24 §5.1 stands); a recipe leaving Cooking because its last item was ticked or because time passed; a recipe's name in a log.

## 3. Decisions (the user's, 2026-11-24)
1. A plain set, no days.
2. Remembered on the tablet, not in Google Tasks.
3. On the Recipes list: one list, the cooking cards first with a **Cooking** tag (option B of the mockups, https://claude.ai/artifact/X6NFjRWK7mXux6TxXgouDt). No headings.
4. Nothing on Home.
5. The recipe's screen changes in one way only: a **Cooked** button while the recipe is cooking.
6. No clock: a recipe stays in Cooking until Cooked is tapped. ("drop the clock and add a cooked button")

## 4. What the user sees
### 4.1 The Recipes list
The cooking recipes come first, in the order they joined; the rest follow as now. A cooking card:
```
┌────────┬──────────────────────────┐
│        │ (Cooking)                │
│ photo  │ Lasagne al forno         │
│        │ 3 still to buy           │      then:   ✓ Ready to cook
└────────┴──────────────────────────┘
```
- **The tag:** "Cooking", a small pill in `accentSoft` with `accent` words, above the name. It takes the site line's place: a cooking card has no site line.
- **"3 still to buy":** in `ink`, the count of this recipe's needed items open on the shopping list now.
- **"Ready to cook":** in `accent` with a check mark, once none is open.
- **Not checked:** the mark stays in front: "Not checked · 9 still to buy", "Not checked · Ready to cook" (my call).
- TalkBack reads "Cooking", the name, then the state.

### 4.2 The recipe's screen
- **Add** ("Add 9 to the list") also puts the recipe in Cooking. Its words and toast are unchanged.
- **While cooking:** a quiet **Cooked** button beside Close in the header (my call on the place). Tapping it takes the recipe out of Cooking and shows a toast, "Cooked", with **Undo** (my call). Nothing else on the screen changes.

## 5. How it works
- **What is remembered** (in `shopping.db`, a migration from version 4): the recipe, when it joined, whether it has become ready, and the `textKey` of each item it needs.
- **Joining:** by Add only. The items it needs are the lines ticked at Add **and** the to-buy lines already open on the list (shown "On the list"). That is how a shared item counts for both recipes: one "Onions" row, needed by two. An Add that puts nothing on the list (everything unticked) does not join.
- **Add again** on a cooking recipe adds the newly ticked lines to what it needs; if it was ready it is no longer.
- **Still to buy:** how many of its needed items are open on the shopping list now, by `textKey`. An item ticked, deleted or renamed on any device is no longer open, so it stops counting; the wall doesn't ask why.
- **Ready** is set the first time the count reaches zero, and stays: an item of the same name added later for something else doesn't un-ready it. Only Add on that recipe does.
- **Leaving:** Cooked; the recipe leaving the Recipes list; its link changing (it is a different recipe; my call); Shopping stopped or reconnected (Plan 24 ruling 12).
- **Checked when:** whenever the shopping list, the recipes or the set changes. No timer.

## 6. Approaches
1. **The tablet remembers what each recipe needs (chosen).** Exact, private, no writes to the user's lists.
2. **"For Lasagne" in each shopping item's note.** Survives a reconnect and shows on a phone; the wall edits the user's items, and a shared item carries two names kept in step.
3. **By name alone, nothing remembered.** Wrong whenever a common item is on the list.

The user chose 1 with decision 2.

## 7. Constraints
- No new library or permission. Logs: counts only.
- `shopping.db` version 4 is on the household's tablet: a migration to 5, earlier schemas untouched.
- Shown words go through `RecipeWords.kt`; the copy scan's rules hold (curly apostrophes).

## 8. Tests
- **The set:** Add joins with the ticked and the already-open lines; an Add of nothing doesn't join; a shared item counts for two recipes and ticking it clears both; an item deleted counts as bought; Add again extends and un-readies; ready sticks when a same-named item returns; Cooked and Undo (Undo restores what it needed and its ready state); a recipe gone; a link changed; Shopping stopped.
- **Words:** each state's line, singular and plural, with and without Not checked.
- **Screens (Roborazzi):** Recipes with cooking cards (to buy, ready, not checked, no photo) and with none; the order; the recipe's screen cooking and not; light and dark; font 1.3.
- **Migration** 4 to 5 carrying a photo row and a not-checked row.

## 9. The walk-through
- **Emulator:** add a sample recipe, see its card first with the tag and its count; tick its items on the Shopping tab and see Ready to cook; Cooked and Undo; restart and see it kept.
- **Tablet, with the user:** add two recipes that share an item; tick items from a phone; see both cards change; Cooked on one.

## 10. Left to the builder
- The tables' shape, and whether the set has its own class or lives in `RecipeStore`.
- The tag's and the state line's exact measures within `ShoppingDimens`.
