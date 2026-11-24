# Culvery 24b: recipe cards with photos — design

**Date:** 2026-11-24. **Follows:** Plan 24 (`2026-11-23-culvery-24-recipes-design.md`), on branch `plan-24-recipes`. **Size:** a small change; this is the short design.

## 1. What and why
After Plan 24's tablet walk-through the user asked for a prettier Recipes list: "a card with details and a photo if available". The list today is plain names in three columns. The point is that the list is nicer to look at and a dish can be recognised at a glance.

The user chose, from three mockups (https://claude.ai/artifact/KerqKvAkTg6gFe8it1CHGC), **option B: photo beside**. The user also chose where photos come from: **the tablet finds them**, with nothing added to the note.

## 2. Goals, non-goals, anti-goals
- **Goals:** each recipe is a card with a square photo, its name, serves, how many to buy and its site. The ten recipes already in the list get photos with nothing done by hand.
- **Non-goals:** a photo on the recipe's own screen or the Home card; a photo for a typed recipe with no link; choosing or changing a photo; a "Photo:" line in the note (the user's option 2, not taken).
- **Anti-goals:** the wall rewriting a note that has ingredient lines (Plan 24 §5.1 stands); a recipe's name, link, host or photo address in a log; the list waiting on photos before it shows.

## 3. What the user sees
The Recipes list keeps its header, hint, Close, list-deleted line and empty words. Its rows become cards, three columns, filled down then across as now:

```
┌────────┬──────────────────────────┐
│        │ Easy chilli con carne    │
│ photo  │ Serves 6 · 9 to buy      │
│        │ bbc.co.uk                │
└────────┴──────────────────────────┘
```

- **The card:** `surf`, the house card radius and hairline; about 108 dp high with the photo a square at its left edge, cropped to fill. The whole card opens the recipe.
- **Name:** up to two lines, then cut with an ellipsis.
- **Details line:** "Serves 6 · 9 to buy". The count is the note's to-buy lines, whatever is on the shopping list. With no Serves line it reads "9 to buy". (My call on the wording.)
- **Site line:** the link's site without `www.`; nothing for a recipe with no link.
- **No photo** (none yet, none found, or a typed recipe): a `surf2` panel with a bowl mark in `mute`. A new icon in the house set.
- **Reading, Couldn't read, Can't reach:** the existing words take the details line's place, the last two in `danger` with the warning mark. TalkBack reads the name, then the details or the state.
- **Font 1.3:** nothing is cut off; the card grows if it must. (Builder's call how.)

## 4. Where a photo comes from
- **A page's photo link:** the recipe's `image` in the page's recipe data (a string, a list, or an object with a `url`; the first), else the page's `og:image`. The Gousto reader takes it from Gousto's answer if it has one (check the saved answers in `culvery-notes/recipes/gousto/`).
- **A new recipe:** the read that takes its ingredients takes its photo link too, so its photo needs no second page read.
- **A recipe already read** (ingredients, a link, no photo, not tried lately): the wall reads its page once more, for the photo link only, taking the recipe whose name matches the title, else the first. Its note is not touched.
- **The photo itself** is fetched through the same safe fetch as pages (public addresses only, https, redirects bounded, 15 seconds), accepting JPEG, PNG and WebP up to 4 MB. It is scaled down to about 320 px on its short side and kept as a small JPEG in the app's private files, with a row in `shopping.db` saying which recipe it belongs to and which link it came from (a migration).
- **When:** in the recipes pass, after the recipes waiting to be read. Page reads for photos count against the ten pages an hour, so the first ten fill in over an hour or two. The photo fetch itself does not count.
- **No photo found or the fetch failed:** remembered on the tablet; tried again when the recipe's link changes, otherwise no sooner than a week. (My call.)
- **Thrown away:** a recipe that leaves the list loses its photo; a changed link fetches a new one; stopping or reconnecting Shopping clears the photos with the rest of the copy (Plan 24 ruling 12).

## 5. Approaches
1. **A photo step in the recipes pass, kept on disk (chosen).** Photos are fetched once, survive a restart, show offline, and obey the existing rate cap and safe fetch.
2. **Load on screen, kept in memory only,** as the Music card's art is. Less code, but every restart fetches every page and photo again, which is the hammering Plan 24's cap exists to stop.
3. **The photo link in the note.** The user's option 2; it needs the existing notes rewritten or re-read by hand.

The user handed the how to the builder; 1 is my pick.

## 6. Constraints
- No new library: decode and scale with the platform, as `capability/music/ui/Art.kt` does.
- A photo request goes to the recipe's site or its picture host and carries nothing about the household.
- Logs: counts and outcomes only; LogHygieneTest covers each new line.
- The debug sample household gets invented pictures bundled in the debug build, so the emulator walk-through needs no web.

## 7. Tests
- **Reading a page:** each shape of `image`; `og:image` as the fallback; a page with neither.
- **The photo fetch:** the refused address families, the wrong type, too big, too slow.
- **The pass:** a new recipe's photo needs one page read; an old recipe's needs one more and leaves its note alone; a miss is remembered and not retried inside a week; a changed link replaces the photo; a recipe gone, and Shopping stopped, delete the files.
- **The list (Roborazzi):** with photos, without, reading, unreadable, a long name, a typed recipe; light and dark; font 1.3.

## 8. The walk-through
- **Emulator:** the sample list shows cards with and without photos; open one; font 1.3.
- **Tablet, with the user:** install with `-r`; the ten fill in without the notes changing at Google; add a new link from a phone and see its card arrive with its photo; restart the app and see the photos at once; check the log.

## 9. Left to the builder
- The photo's exact size and JPEG quality, and the card's exact measures within `ShoppingDimens`.
- The table's shape and the file names.
- Whether the photo-only page read shares the reader's call or gets its own.

## 10. Added after the tablet walk-through (2026-11-24)

The user, after the walk-through: "do both fixes before merging and maybe add some sort of icon to questionably scraped recipes to show they might be unreliable, perhaps that can be confirmed by the user once the recipe has been checked and edited if needs be".

### 10.1 Photos leave page reads for new recipes
On the tablet the photo catch-up used the hour's ten page reads and a new link sat on "Reading…". The photo step reads a page only while fewer than seven of the hour's ten reads are spent, so three are always left for recipes waiting to be read. (My call on seven.)

### 10.2 A page with a recipe but no ingredient data
Some sites (marionskitchen.com) declare a recipe in their data with a name and a picture and no ingredients; the ingredients are only in the page's text. When a page's recipe data has a name and no ingredients, the reader takes the list under the page's "Ingredients" heading: the first list after a heading whose whole text is "Ingredients" (any case, a colon allowed), before the next heading. It needs 2 to 60 lines, each at most 200 characters; otherwise the page is still "Couldn't read". Such a recipe is **guessed**. A page with no recipe data at all is not guessed at.

### 10.3 "Not checked"
- A guessed recipe is taken in as any other, and the tablet remembers it is not checked (a table in `shopping.db`, by recipe and link; a migration). Nothing about it is written to the note: Plan 24 §5.1 stands.
- **On its card:** a warning-toned mark and "Not checked" in place of the Serves line, before the count ("Not checked · 15 to buy", or "Not checked" with nothing to buy), so the count stays in view; Serves is left to the recipe's screen. In `warn` if the house has that colour, else `mute`; TalkBack reads it.
- **On the recipe's screen:** a line, "Read from the page's text, so it may be wrong. Check it against the recipe; change it in {service} if it's wrong.", and a button, **Mark as checked**. Tapping it clears the mark on the tablet and the line goes; a toast says "Marked as checked". No PIN.
- Editing stays where it is: the note, in the list's own app.
- The mark goes with the recipe, with a changed link, and when Shopping is stopped or reconnected (then the recipe counts as checked: the tablet has nothing else to go on; accepted).
- Approaches: (1) remembered on the tablet (chosen); (2) a line in the note that the user deletes, which survives a reconnect and shows on the phone but has the wall writing to a note with ingredients, which Plan 24 forbids.
