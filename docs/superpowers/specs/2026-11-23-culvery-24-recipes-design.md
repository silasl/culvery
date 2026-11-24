# Culvery Plan 24: Recipes into the shopping list

Brainstormed with the user on 2026-11-23. Follow-ups item 25. The branch is `plan-24-recipes`, cut from main at 393bc3c4. Sample names and invented recipes only in this repository; the family's own recipe links are in `culvery-notes/recipes/`.

## 1. Intent

Today the user picks a recipe, then types its ingredients by hand, into the shopping list or straight into Waitrose. The recipes are web pages and a Gousto book, mostly the same dishes coming round, with a new one now and again.

Plan 24 takes the typing away. The house keeps a list of its recipes. At the wall, someone taps a recipe, sees what it needs, and adds what has to be bought to the shopping list with one button.

**Success:** a recipe the house already has goes from "we're cooking this" to its ingredients on the list in three taps at the wall. A new recipe gets into the house's list from a phone in under a minute, with no typing at the wall and no new release.

### Goals
- A list of the house's recipes, opened from the Shopping tab.
- A recipe's screen showing what to buy (ticked) and what is probably in the cupboard or optional (unticked), with one Add button.
- New recipes sent from a phone as a link; the wall reads the page for its ingredients.
- Recipes with no page (a book) typed on a phone and treated the same.
- A recipe that reads badly fixed once, on a phone.
- A seam for where recipes come from, so a second source (Mealie on the NAS is the likely one) can be added without reworking the screens.

### Non-goals
- **An inventory.** Nothing works out what the house has. That is follow-ups item 43.
- **Quantities on the shopping list.** Plan 10's ruling stands: the list gets "Lean beef mince", not "1kg lean beef mince". The amount shows on the recipe's screen only.
- **Adding up across recipes.** Two recipes that both need onions give one "Onions".
- **Editing a recipe at the wall.** Every fix is made on a phone.
- **Method, photos, timings, nutrition, meal planning.**
- **Recipes on the Home card.** The card is unchanged.
- **A recipe catalogue or paid recipe API.** Weighed and turned down (§3).
- **Mealie.** A later source behind the seam, not built here.

### Anti-goals (a failure even if it works)
- A recipe add that can't be taken back fills the list with things nobody wanted. Nothing goes on the list until Add is pressed.
- One recipe fills the favourites row with its ingredients.
- The wall fetches an address inside the house. The recipe list can be written by anyone with the house Google account, and the tablet sits on the same network as Home Assistant and the Hue bridge (§5.3).
- A person's edit to a recipe's note is overwritten by the wall (§5.2 says how far this is kept).
- Recipe names, links or ingredient text in the logs (LogHygieneTest).
- The family's recipe list, or a recipe site's own text, published in this repository.

## 2. Decisions (the user's, 2026-11-23)

1. **Start simple and iterate.** Pick a recipe from a list; its main ingredients go to the shopping list; cupboard things such as butter and flour are shown as optional. An inventory may come later (item 43).
2. **A new recipe is sent from a phone,** by putting its link in a "Recipes" list in Google Tasks on the house account.
3. **The Google Tasks list is the recipe book** (approach A in §3). The wall writes what it read into the task's notes; the notes are what the wall shows; a fix is an edit to the note on a phone.
4. **An Add button.** Tapping a recipe opens its screen; nothing is added until Add is pressed. No new "remove from the list" is built.
5. **Starter recipes are preloaded.** The user gave nine links (BBC Food, BBC Good Food, Gousto, Taming Twins, the Guardian).
6. **Agreed as proposed** ("all good"): recipes show on the Shopping tab only; no PIN; a recipe that can't be read stays in the list, marked, with what to do; the shopping list gets the bare name; recipe adds don't become favourites; one house cupboard list decides what is optional.
7. **A recipe service that doesn't hold the house's own recipes is not ruled out for that reason.** The user is willing to build the recipe list afresh from one, and the Tasks list stays as the fallback. The user also raised Grocy, as a possible home for the shopping list, recipes and inventory together; that is undecided and outside this plan.

## 3. Approaches

**Where a recipe is kept once it has been read** (the user chose A):
- **A. The Google Tasks list is the recipe book.** One task per recipe; the wall writes ingredients into the notes; fixes on a phone. Book recipes need no page. Nothing lives only on the tablet. Cost: the wall writes into notes people also edit, and must cope with what they type.
- **B. The wall is the recipe book.** Tasks is an inbox; recipes live in the tablet's database; fixes in a new Settings page on the tablet keyboard. Cost: an editor to build, and book recipes typed at the wall.
- **C. No fixing.** Show what the page gave. Cheapest; one awkward site makes it feel broken.

**How a recipe gets onto the wall** (the user chose the third): in the app's code (a release per recipe); typed at the wall in Settings (a web address on the tablet keyboard); sent from a phone.

**Recipe APIs, weighed and turned down for this plan:**
- Catalogues (Spoonacular, Edamam, TheMealDB) hold their own recipes. Not holding the house's is no blocker (decision 7); what counts against them is that they lean American in names and units ("cilantro", "ground beef", cups), so each list would be translated by hand at Waitrose, and TheMealDB is small. Spoonacular can also read a link and split ingredients, at the cost of a key on the tablet and a third party seeing every link. Edamam's Recipe Search page is marked retired.
- Mealie, self-hosted on the NAS, imports from a link, parses ingredients and has a phone editor and an API. Cost: another service to run and back up, a new connection with a token and certificate, and phones reach it only at home. It has no inventory. It is the likely second source if tidying notes by hand proves a nuisance.

## 4. What the brainstorm found

**In the Shopping code:**
- Nothing deletes a task, and Undo exists only for the latest tick (`ShoppingProvider`, `ShoppingActions.undo`).
- Every wall add is learned inside the add's transaction (`ShoppingActions.addLocked` calls `learning.added`). An item first seen arriving from the provider is learned too (`ShoppingStore.learnSeen`), unless it was marked seen first (`markSeen`).
- An add is matched against open rows on the whole normalised text (`textKey`).
- Adds are capped at 3 a second and 60 a minute; the queue holds 300 unsent changes.
- jsoup is already in the build, for the council's bin pages (`provider/calendar-midsussex`).
- The Tasks provider finds or makes a list by name (`TasksConnectFlow`, "Shopping") and already holds the Tasks permission. A second list needs no new permission.

**In the nine links, fetched on 2026-11-23:**
- BBC Food (three) and BBC Good Food (two) carry clean schema.org `Recipe` data in the page (`application/ld+json`, `recipeIngredient`).
- The Guardian page carries two recipes in one page, with a few garbled lines ("20.1 g sachets saffron powder").
- Taming Twins refused a scripted fetch (HTTP 403). Whether it refuses the tablet is unknown.
- Gousto's pages are an empty shell filled by JavaScript; there is no recipe data in the page. Their site reads from a service of its own (`production-api.gousto.co.uk`), which is unofficial. It answers (§5.5).
- Real lines are not "amount, then name": "1kg/2lb 4oz lean beef mince", "2 x 400g tins chopped tomatoes", "2 red peppers chopped into thin strips", "lime wedges, rice, guacamole, soured cream and green salad, to serve". A rule gets roughly two lines in three right.
- One recipe lists butter and plain flour twice (two sauces).

## 5. How it works

### 5.1 A recipe is a task
The house account has a Google Tasks list called "Recipes". Each open task is one recipe. The task's title is the recipe's name. Its notes hold everything else, in a form a person can read and edit on a phone:

```
https://example.com/chicken-traybake
Serves 4

Chicken thighs (600g)
Red onions (2)
Peppers (3)

Cupboard:
Olive oil (2 tbsp)
Paprika (1 tsp)
Lemon (optional)
```

How the wall reads a note:
- The first line that is a web address is the recipe's link. A recipe may have none.
- A line starting "Serves" is shown beside the name. It is optional.
- A line reading "Cupboard:" (any case, with or without the colon) starts the second group. Lines above it are to buy; lines below it are cupboard and optional.
- Every other non-blank line is one ingredient. Its name is the text before a final bracket; the bracket's contents are its amount. A line with no bracket is all name. A person typing a book recipe can write just `Chopped tomatoes`.
- Two lines with the same name (by `textKey`) in one recipe count once; the first line's group wins and the amounts are joined ("50g + 50g").
- A ticked (completed) task is not a recipe. Ticking a recipe off on a phone is how it is removed.

The note is always the truth. The wall never rewrites a note that already has an ingredient line.

### 5.2 Taking in a new recipe
A task is **waiting to be read** when it has a link (in its title or its notes) and no ingredient line. The wall then:
1. Fetches the page (§5.3) and takes its recipe (§5.4).
2. Writes the note in the form above, and sets the title to the recipe's name when the title was the link, was empty, or was the page's address. A title a person typed is kept.
3. If the page holds more than one recipe (my calls): the task takes the recipe whose name matches its title by `textKey`, else the first. For each other recipe on the page the wall adds one new task, with that recipe's name, the same link and its own ingredients, unless an open recipe already has that name. So reading the page again never makes a second copy, and a task re-read keeps its own dish.

**Keeping a person's edit safe** (my calls):
- The wall leaves a task alone until it has gone a minute unchanged at Google, so it doesn't write under someone still typing. A new link is therefore read a minute or two after it is added, not at once.
- A write is refused, and the read thrown away, when the task changed at Google after the wall last read it; the next check starts again from the task as it now stands. If Google Tasks honours a conditional write (`If-Match`), use it. If not, the wall reads the task again just before writing, which leaves a window of about a second. That window is accepted.

**When the page can't be read** (unreachable, refused, no recipe data, not allowed by §5.3), the task is left exactly as it is. The wall remembers the failure on the tablet and shows the recipe as unreadable (§5.6). It tries again when someone presses Try again, when the task changes, and otherwise no more than once a day.

**To have a page read again,** delete the ingredient lines from the note on a phone and leave the link.

**When checks run:** with Shopping's own checks (while the Shopping tab or the Home card is on screen and Culvery is in front, every 60 s) and when the Recipes list is opened. The recipes are kept on the tablet so the list opens at once and works offline; adding from a recipe queues like any other add.

### 5.3 Fetching a page safely
The link comes from a list anyone with the house account can write, so the fetch is locked down:
- `https` only. No other scheme, no address with a user name or port other than 443.
- The host must resolve only to public addresses. Loopback, private (10/8, 172.16/12, 192.168/16), link-local, unique-local and multicast addresses are refused, for IPv4 and IPv6, and the check holds for the address the connection actually uses.
- Redirects are followed at most five times and each hop is checked the same way.
- GET only, no cookies, no credentials, a plain browser-like User-Agent with no contact details, a 15 s timeout, and at most 2 MB read; more than that is "can't read".
- Only `text/html` (and JSON for a reader that needs it, §5.5) is parsed.
- One fetch at a time, and no more than ten new recipes read in an hour, so a flooded list can't make the tablet hammer a site.

### 5.4 Reading a page
- Find schema.org `Recipe` objects in the page's `application/ld+json` blocks: top level, inside an array, inside `@graph`, and with `@type` as a string or a list. Take `name`, `recipeYield` and `recipeIngredient`. HTML entities are decoded.
- No `Recipe` data means the page can't be read. Plan 24 does not guess at ingredients from the page's visible text.
- **Each ingredient line becomes a name and an amount** by rule (my call on the rule's shape; the builder tunes it against the test lines):
  - Take a leading amount off: numbers, fractions (½, 1½, 1/2), ranges, "2 x 400g", metric and imperial pairs ("1kg/2lb 4oz"), units (g, kg, ml, l, tsp, tbsp, oz, lb, pint, fl oz, bunch, tin, can, pack, clove, stick, sprig, pinch, handful…), and "of".
  - Cut the rest at the first comma or bracket, and at " chopped", " sliced", " cut into", " finely", " roughly", " to serve" and similar preparation words.
  - What is left is the name, with its first letter capitalised. What was taken off the front is the amount.
  - When the rule leaves nothing sensible (an empty name, or a line with "or" or "and" joining several foods), the whole line is kept as the name and the amount is empty. A person fixes it once in the note.
- **Sorting into the two groups:** a line goes below "Cupboard:" when its name is on the house cupboard list (§5.7), or the line says "optional" or "to serve". Everything else is to buy.

### 5.5 Gousto
Gousto recipes matter to the user (the book's recipes are on Gousto's site) and can't be read as pages. **Ruled by the user, 2026-11-23: Culvery may use Gousto's own recipe service, and the check was run on their say.**

What the check found: `GET https://production-api.gousto.co.uk/cmsreadbroker/v1/recipe/{slug}`, where the slug is the last part of the cookbook link, answered both of the user's Gousto recipes with JSON (about 54 KB each, no key or sign-in). Under `data.entry`:
- `title` is the recipe's name.
- `ingredients` is a list; each has a clean `name` ("cheddar cheese") and a `label` with the amount ("Cheddar cheese (40g)", "Garlic clove x2", "Courgette"). The same food appears once per box size; some labels end "x0". `portion_sizes` says which belong to which number of portions.
- `basics` is Gousto's own list of what the cook is expected to have ("Olive oil", "Salt", "Pepper", "Sugar", "Water").

So a Gousto reader, chosen by the link's host, reads the recipe from that service:
- The name is `name` with its first letter capitalised; the amount is taken from the `label`. §5.4's rule isn't needed.
- It takes the ingredients for one portion size (my call: 4 portions when the recipe has it, else the largest), using `portion_sizes`; the builder confirms how the "x0" labels and `portion_sizes` fit together from the two saved answers. "Serves 4" is written to the note.
- `basics` go below "Cupboard:", except Water, which is left out. Other ingredients are sorted by the cupboard list as usual.
- It is unofficial and can change without notice, as the council's bin page can; when it fails, the recipe is unreadable like any other. The fetch rules of §5.3 apply, with JSON allowed from this one host.
- Tests use a hand-made answer in the same shape, not Gousto's own.

### 5.6 On the wall
**The Recipes button.** The Shopping tab's add card gains a quiet "Recipes" button. It shows only when Shopping is connected. It opens the list.

**The list.** Recipe names in the provider's order, in columns as the shopping list is. Above them, one muted line: "Add a recipe from your phone: put its link in the Recipes list in Google Tasks."
- A recipe waiting to be read: its link's site name and "Reading…".
- An unreadable recipe: its name (or its site's name) with a warning mark.
- Empty: "No recipes yet. Add one from your phone: put a recipe’s link in the Recipes list in Google Tasks."
- The Recipes list was deleted on a phone: "The Recipes list was deleted in Google Tasks." and, behind an Admin's fresh PIN as Shopping's own remake is, "Make a new Recipes list".
- Close returns to the Shopping tab.

**A recipe's screen.**

```
Easy chilli con carne                      Serves 6   [Close]

To buy                                    tap to leave one off
  [x] Lean beef mince (1kg)        [x] Chopped tomatoes (2 x 400g tins)
  [x] Onions (2)                   [x] Red kidney beans (2 x 400g tins)
  [x] Red chillies (2)             [x] Fresh coriander (1 large bunch)

Cupboard and optional                     tap any you need
  [ ] Olive oil (2 tbsp)   [ ] Garlic cloves (2)   [ ] Tomato purée (3 tbsp)
  [ ] Beef stock cube      [ ] Red wine (250ml, optional)   …

                                           [ Add 6 to the list ]
```

- To buy starts ticked; Cupboard and optional starts unticked. A tap flips one.
- An ingredient already open on the shopping list (by `textKey` of its name) shows "On the list", can't be ticked, and isn't counted.
- The button reads "Add {n} to the list" and is disabled at 0. Pressing it adds the ticked names, closes the screen back to the Shopping tab, and shows "Added {n} from {recipe}." There is no Undo; a wrong item is ticked off the list as any other.
- An unreadable recipe's screen has no groups and no Add button. It says "Couldn’t read this page. Add the ingredients to its note in the Recipes list in Google Tasks." with **Try again**. A recipe with a link but no way to reach it says "Can’t reach {site}. Try again when the internet is back."
- A recipe whose note has no ingredients and no link: "This recipe has no ingredients yet. Add them to its note in the Recipes list in Google Tasks."
- No PIN anywhere here, as for the rest of Shopping. Text scales to the wall's font setting (1.3 must not clip the button).
- TalkBack reads each row as its name, amount and whether it is ticked.

The list's cards and photos are Plan 24b's: `2026-11-24-culvery-24b-recipe-photos-design.md`.

### 5.7 The cupboard list
One list for the house, with no screen of its own (my call):
- It starts from a built-in list of ordinary British cupboard things: oils, butter, flours, sugars, salt and pepper, dried herbs and spices, stock cubes, vinegar, soy sauce, tomato purée, mustard, garlic, baking powder and the like. The builder writes the list; it is matched by `textKey` on the ingredient's name, and on its last word or two so "garlic-infused oil" and "plain flour" match.
- It also holds every name that sits below "Cupboard:" in any recipe's note, except a line whose bracket says "optional" or "to serve". So moving a line below "Cupboard:" on a phone teaches the house once: the next recipe read that has that ingredient puts it there too. A lemon that one recipe calls optional teaches nothing, because the wall writes that word into its bracket (`Lemon (optional)`, `Red wine (250ml, optional)`, `Rice (to serve)`). No record of who placed a line is needed.
- It is used only when the wall reads a page (§5.4). It never moves a line in a note that already exists.

### 5.8 Adding to the shopping list
- A recipe's ticked names go onto the shopping list's queue in one transaction, as ordinary adds. They are queued last name first, because the wall shows queued adds newest first and Google puts each new task at the top; the list then reads in the recipe's order, top to bottom, on the wall and on the phones. The 3-a-second and 60-a-minute caps don't apply to a recipe add; the queue's limit of 300 does, and a recipe that won't fit adds nothing and says "The list can’t take any more until it reaches Google Tasks."
- A name that matches an open row is skipped, as §4.6 of Plan 10 has it.
- **Recipe adds are not learned.** They don't call `learning.added`, and when the add reaches Google its new item is marked seen so `learnSeen` doesn't count it either. A later tick still only touches a name the house already knows (`touchLearned`), which is today's behaviour. So an item learned by hand keeps its place and a recipe teaches nothing.
- Only the name goes to the list.

### 5.9 The starter recipes
- The user's nine links are in `culvery-notes/recipes/links.txt`. The builder writes the ready notes from them, tidied by hand, into the same folder (one text file per recipe: the name on the first line, then the note). The user has given the links for this, so fetching those pages is allowed. The Guardian page gives two recipes. The Gousto two are filled in from the check's saved answers.
- **Loading them** (my call; the builder may choose a simpler route that keeps them out of the repository): the files are pushed to the tablet's `recipes` folder beside `sounds` (`getExternalFilesDir`), as sound files are. Settings › Shopping gains "Add recipes from this tablet", behind an Admin's PIN (the signed-in session covers it), shown only when that folder holds files. It adds one task per file whose name isn't already a recipe, and says "Added {n} recipes." or "Those recipes are already in the list."
- Nothing of the family's list is committed here.

### 5.10 What the household gives up (for the user to see)
- Amounts never reach the shopping list, so the recipe is still where "how much" is looked up.
- A page read by rule is right about two lines in three. A new recipe wants one look on the phone after it arrives.
- Some sites will refuse the tablet, and a site can change its page. Those recipes are typed.
- Reading starts only while the Shopping tab or Home is on screen, so a link sent from the shops shows up when someone is next at the wall.

## 6. The pieces

- **A recipe source seam** in `capability/shopping` (my call on the home; the builder may give recipes their own module if Shopping's grows unwieldy). It speaks in Culvery's terms: the open recipes (an id, a title, a note, when it changed), write a recipe's title and note if it hasn't changed since a given time, and add a recipe. It throws the same exceptions `ShoppingProvider` does, with "list gone" meaning the Recipes list. Nothing Google-specific crosses it; Todoist's task descriptions and Mealie's API could each sit behind it.
- **`provider/shopping-google-tasks`** implements it on the same connection and token: a second list, "Recipes", found or made by name the first time recipes are read, its id kept in the connection's config beside the shopping list's. Notes are Google's `notes` field (8,192 characters at most; a longer note is cut at a whole line).
- **The page reader** (fetch, find the recipe, name and amount, the Gousto reader): its own small unit with no Android in it, so it tests on the JVM. jsoup comes from the version catalogue as the bin provider has it.
- **The tablet's copy:** recipes, the failures remembered, and nothing else, in Shopping's Room database (a migration).
- **The screens:** the button on the add card, the list, the recipe's screen, the line in Settings › Shopping.
- **The debug sample household** gets a few invented recipes (one clean, one unreadable, one long), so the emulator walk-through needs no Google.

## 7. Logging and privacy
- Logs carry call names, counts and outcomes only: never a recipe's name, link, host, or any ingredient. LogHygieneTest covers every new line.
- The tablet's requests to recipe sites carry nothing about the household.
- Tests use invented recipes and hand-made pages that copy the shapes found in §4 (one clean page, one with `@graph`, one with two recipes, one with no recipe data, one too big), not copies of real sites' pages.

## 8. Tests
- **The note:** read and written both ways; a hand-typed note (no link, no brackets, no "Cupboard:"); "cupboard" in odd case; a repeated name; a note cut at 8,192.
- **Name and amount:** a table of real-shaped lines, each with its expected name and amount, including the ones in §4 and the ones the rule must leave whole.
- **Reading a page:** each fixture shape; entities decoded; no recipe data.
- **The fetch:** each refused address family, a redirect to a private address, a host that resolves to a private address, `http`, a port, too big, too slow, the wrong content type.
- **Taking in:** a link in the title; a link in the notes; a person's title kept; two recipes from one page, and the same page read again adds nothing; a task re-read takes the recipe matching its title; a task changed in the last minute is left; a task changed at Google during the read is not written; a failure is remembered and not retried inside a day; Try again retries.
- **Adding:** the ticked names queue in one transaction and show in the recipe's order; an open match is skipped; nothing is learned, by the add or by `learnSeen` once sent; a full queue adds nothing; the rate caps don't refuse a 17-line recipe.
- **The cupboard list:** the built-in matches; a name under "Cupboard:" in one note moves the same ingredient in the next read; an "optional" or "to serve" line teaches nothing; an existing note is never moved.
- **Screens (Roborazzi):** the add card with the button; the list (empty, a few, reading, unreadable, list deleted); a recipe (short, 17 lines, items already on the list, nothing ticked, unreadable, no ingredients); Settings › Shopping with and without files; light and dark; font 1.3.
- **Log hygiene** for every new line.

## 9. The walk-through
**Emulator, sample household:** open Recipes; open a recipe; untick one to buy and tick one cupboard item; Add; the names are on the list in order with the toast; the favourites row is unchanged; open the same recipe again and see "On the list"; the unreadable recipe's line and Try again; font 1.3.

**On the tablet, with the user:** load the starter recipes; each opens with sensible groups; from a phone, add a new link and see it read within a minute of opening the Shopping tab; fix one line in a note and see the wall follow; type a book recipe with no link; add a recipe's items and see them on the phone; try the Taming Twins link and record what the tablet gets; check the logs for names, links and ingredients.

## 10. Left to the builder
- The seam's exact shape and name, and whether recipes get their own module.
- How "changed since the wall read it" is told at Google (the task's `updated` time or its ETag).
- The name-and-amount rule's details and the built-in cupboard list's contents.
- How the public-address check is tied to the connection OkHttp makes.
- The list's and the recipe screen's layout within the house's shared parts (sheet or full screen, columns, overflow).
- Where "Reading…" and the retry timing live.
- Whether the starter recipes load as §5.9 has it or by a simpler route.
