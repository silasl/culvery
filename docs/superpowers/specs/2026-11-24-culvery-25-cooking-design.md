# Culvery 25: Cooking — design

**Date:** 2026-11-24. **Follows:** Plans 24 and 24b (Recipes, recipe photos), merged to main at ce3317ea. **Branch:** `plan-25-cooking`. **Size:** a small project; this is the short design.

## 1. What and why
The user: "is there some way we can indicate that a recipe is currently on the shopping list and then remove it once its items are ticked off… it'd have to differentiate between duplicate items for different recipes and also understand that some items might have been removed or added". Asked what the mark is for: "knowing what I was cooking". Asked whether recipes go on days: "just a set of recipes - no days".

So: the wall shows the recipes the house is cooking soon, and for each whether its shopping is done.

## 2. Goals, non-goals, anti-goals
- **Goals:** adding a recipe's ingredients puts it in a **Cooking** set; its card says how many are still to buy, then that it is ready to cook; it stays until someone says it is cooked.
- **Non-goals:** days or a meal plan on the calendar; amounts ("you need 250 g and have 500"); anything on a phone; a history of what was cooked.
- **Anti-goals:** the wall writing to shopping items' notes or to a recipe's note (Plan 24 §5.1 stands); a recipe leaving Cooking because its last item was ticked; a recipe's name in a log.

## 3. Decisions (the user's, 2026-11-24)
1. A plain set, no days.
2. **Cooked** on the recipe's screen takes it out; it also drops out seven days after it became ready.
3. **We're cooking this** puts a recipe in without adding anything to the list.
4. A **Cooking** section at the top of Recipes, and a line on Home's Shopping card.
5. Remembered on the tablet, not in Google Tasks.

## 4. What the user sees
### 4.1 The Recipes list
A **Cooking** heading with the cooking recipes' cards, then **All recipes** with the rest. A recipe is in one section only. With nothing cooking there are no headings and the list is as now. (Mockups decide between this and one list with the cooking cards first.)

A cooking card's details line, in place of "Serves 4 · 7 to buy":
```
┌────────┬──────────────────────────┐
│        │ Lasagne al forno         │
│ photo  │ 3 still to buy           │      then:   ✓ Ready to cook
│        │ bbc.co.uk                │
└────────┴──────────────────────────┘
```
- **"3 still to buy":** in `ink`-weight `mute`, the count of this recipe's items open on the shopping list now.
- **"Ready to cook":** in `accent` with a check mark, once none is open.
- "Not checked" keeps its mark in front, as on any card.

### 4.2 The recipe's screen
- **Not cooking:** beside "Add 9 to the list", a quiet button **We're cooking this**. Add also puts the recipe in Cooking; its toast is unchanged.
- **Cooking:** a line under the title, "Cooking · 3 still to buy" or "Cooking · ready to cook", and a quiet button **Cooked**. Tapping it takes the recipe out; a toast "Taken off Cooking" with **Undo**.
- The To buy rows already show "On the list" for an item open on the list; unchanged.

### 4.3 Home
The Shopping card gets one line under its header when anything is cooking: "Cooking: Lasagne, Chilli" (names in the order added; at most two, then "+2"). Tapping it opens Recipes.

## 5. How it works
- **What is remembered** (two tables in `shopping.db`, a migration from version 4): the recipe, when it joined, when it became ready (or not yet), and the `textKey` of each item it needs.
- **Joining by Add:** the items it needs are the lines ticked at Add **and** the to-buy lines already open on the list (shown "On the list"). That is how a shared item counts for both recipes: one "Onions" row, needed by two.
- **Joining by We're cooking this:** the to-buy lines that are open on the list now; often none, so it is ready at once.
- **Add again** on a cooking recipe adds the newly ticked lines to what it needs; if it was ready it is no longer.
- **Still to buy:** how many of its needed items are open on the shopping list now, by `textKey`. An item ticked, deleted or renamed on any device is no longer open, so it stops counting; the wall doesn't ask why.
- **Ready** is set the first time the count reaches zero, and stays: an item of the same name added later for something else doesn't un-ready it. Only Add on that recipe does.
- **Leaving:** Cooked; seven days after ready; thirty days after joining if it never became ready (my call, so an abandoned one doesn't sit for ever); the recipe leaving the Recipes list; Shopping stopped or reconnected (Plan 24 ruling 12).
- **Checked when:** whenever the shopping list or the set changes, and once a minute while a Shopping screen or Home shows, for the expiries.

## 6. Approaches
1. **The tablet remembers what each recipe needs (chosen).** Exact, private, no writes to the user's lists.
2. **"For Lasagne" in each shopping item's note.** Survives a reconnect and shows on a phone; the wall edits the user's items, and a shared item carries two names kept in step.
3. **By name alone, nothing remembered.** Wrong whenever a common item is on the list.

The user chose 1 with decision 5.

## 7. Constraints
- No new library or permission. Logs: counts only.
- `shopping.db` version 4 is on the household's tablet: a migration to 5, earlier schemas untouched.
- Shown words go through `RecipeWords.kt`; the copy scan's rules hold (curly apostrophes).

## 8. Tests
- **The set:** Add joins with the ticked and the already-open lines; a shared item counts for two recipes and ticking it clears both; an item deleted counts as bought; Add again extends and un-readies; ready sticks when a same-named item returns; Cooked and Undo; the three expiries; a recipe gone; Shopping stopped.
- **Words:** each state's line, singular and plural; the Home line with one, two and four recipes.
- **Screens (Roborazzi):** Recipes with a Cooking section (to buy, ready, not checked, no photo) and with none; the recipe's screen cooking and not; Home's card with the line; light and dark; font 1.3.
- **Migration** 4 to 5 carrying a photo row and a not-checked row.

## 9. The walk-through
- **Emulator:** add a sample recipe, see it under Cooking with its count; tick its items on the Shopping tab and see Ready to cook; Cooked and Undo; We're cooking this on another; Home's line.
- **Tablet, with the user:** add two recipes that share an item; tick items from a phone; see both cards change; restart the app and see Cooking kept.

## 10. Left to the builder
- The tables' shape, and whether the set has its own class or lives in `RecipeStore`.
- The section headings' and the state line's exact measures within `ShoppingDimens`.
