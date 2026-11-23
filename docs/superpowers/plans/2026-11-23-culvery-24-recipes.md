# Culvery Plan 24: Recipes into the shopping list — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** At the wall, someone opens Recipes on the Shopping tab, taps a recipe, and adds what it needs to the shopping list with one button; new recipes arrive as links put in a "Recipes" list in Google Tasks from a phone.

**Architecture:**
- Recipes live in `:capability:shopping`, in a new `recipes` package: a note format a person can edit, the house cupboard list, a store (two new tables and a state row in `shopping.db`), an intake that reads waiting links and writes notes back, and the screens.
- Two new seams, both declared in the capability. `RecipeSource` is where recipes are kept; `:provider:shopping-google-tasks` implements it on the Shopping connection with a second task list. `RecipePageReader` reads a link; a new module `:provider:recipes-web` implements it (a locked-down fetch, schema.org recipe data, the name-and-amount rule, a Gousto reader). No capability makes a network call.
- A recipe's ticked names go through `ShoppingActions` onto the existing queue, unlearned.

**Tech Stack:** Kotlin, Compose, Hilt, Room, coroutines, OkHttp, jsoup, kotlinx.serialization.json, JUnit4, Robolectric, Roborazzi, MockWebServer. No new library (all are in `gradle/libs.versions.toml`).

**Spec:** `docs/superpowers/specs/2026-11-23-culvery-24-recipes-design.md`. Read it with this plan; section numbers below are the spec's.

## Global Constraints

- **Test gate:** `./gradlew testDebugUnitTest verifyRoborazziDebug :build-logic:convention:test --continue`. Baselines are recorded with `recordRoborazziDebug` on Windows and committed under `<module>/src/test/screenshots/`. A re-record rewrites unrelated baselines: restore each one the task didn't mean to change, file by file, then verify.
- **Temp dir:** never point Gradle's temp dir at a long path. If a scratch folder is needed use a short one such as `C:/t24`.
- **Git:** commits on `plan-24-recipes` only; plain messages, no Co-Authored-By or any attribution trailer; never a blanket `git checkout -- .` or `git restore .`; no worktrees; no push or merge without the user's say.
- **Deprecated APIs:** none without asking the user first. If a step needs one, or the compiler reports a deprecation in code the step touches: STOP and ask.
- **No new Android permission.** The app already has INTERNET; the tablet's `recipes` folder is the app's own external files folder.
- **Privacy:** a recipe's name, link, host, note and ingredients never reach a log, an exception message, a test fixture's name or a commit. Every type that carries one hides it in `toString`: `RecipeTask`, `RecipeNote`, `Ingredient`, `PageRecipe`, `ReadIngredient`, `RecipeRow`, `RecipeDetail`, `RecipeLine`, the entities. Tests use invented recipes and hand-made pages only (spec 7). The family's links and the saved Gousto answers stay in `culvery-notes/recipes/`.
- **Logging:** tag `Recipes` in the capability, `RecipesWeb` in the provider. Lines exactly: `read 12` (recipes read from the source), `taken in 1`, `page failed (NO_RECIPE)` (the `PageFailure` name), `write skipped, changed`, `list gone`, and `A pass failed (<exception class>)`; in the provider `fetch refused (<FetchRefusal name>)` and `fetch failed (<exception class>)`. `LogHygieneTest` must pass.
- **Copy:** every shown string is the spec's, verbatim, with curly apostrophes and `…`; `CopyScanTest` must pass with no new allow-list entry.
- **Comments:** one line, only where the code can't say it.
- **Module boundary:** `:capability:shopping` gains no network dependency. `:provider:recipes-web` depends on `:capability:shopping`, `:core:net`, `:core:plugin` only. If `build-logic/convention/src/main/kotlin/ModuleBoundaries.kt` needs the new module named, add it there and in its test.
- **Values:** note at most 8,192 characters; settle time 60 s; a failed page retried no more than once in 24 h; at most 10 pages read an hour; fetch `https` on port 443, 5 redirects, 15 s, 2 MB; the queue's limit stays `QUEUE_MAX` (300); an item's name is cut to `ADD_MAX_CHARS` (100).

## Rulings made while planning (the spec is the authority; each is cheap to reverse)

1. **Reading a page is a provider** (`:provider:recipes-web`), so capabilities stay free of network code, as the bin pages are.
2. **A safe write is a re-read, then a patch** (spec 5.2, 10). `RecipeSource.write` gets the task again and writes only if its changed time is the one the wall read. `If-Match` is not used.
3. **The list and a recipe's screen draw inside the Shopping tab,** replacing its content, each with Close (spec 10: sheet or full screen).
4. **A link whose host is a literal IP address is refused outright,** as well as the address check on what a name resolves to.
5. **The ten-an-hour count is kept in memory;** a restart starts it again.
6. **A recipe that won't fit in the queue adds nothing whatever the list's health** (spec 5.8); today's single add refuses only when the list can't be fixed.
7. **Gousto:** the portion size is 4 when the recipe has it, else the largest. Each of that size's `ingredients_skus` names an ingredient by `id` (the ingredient's `gousto_uuid`) with `quantities.in_box`. The amount is the bracket in the ingredient's `label`, with ` xN` at the label's end ignored, times `in_box`: `40g`, `2 x 40g`, or `2` when the label has no bracket. `Water` in `basics` is left out.
8. **With no page reader bound,** a link-only recipe shows as unreadable.
9. **A failure is forgotten when its task changes at Google,** so an edit on a phone is tried at the next check.
10. **A recipe add whose every name is already on the list** says "Those are already on the list."
11. **Copy the spec doesn't give:** the button `Recipes`; `Close`; `Try again`; the group heads `To buy` with `tap to leave one off` and `Cupboard and optional` with `tap any you need`; `On the list`; `Reading…`; `Make a new Recipes list`; `Add recipes from this tablet`; a waiting or untitled recipe is named by its site (`bbc.co.uk`, the host without `www.`).
12. **Stopping or reconnecting Shopping clears the tablet's copy of the recipes** with the rest of the read; the tasks in Google stay.

## Review Focus

1. A task with a link and one ingredient typed by hand while the wall was reading: the wall must not write over it (Task 8 `aTaskWithAnIngredientLineIsNeverWritten`, Task 6 `aTaskChangedSinceTheReadIsNotWritten`).
2. A note typed on a phone that is not in the wall's form: Windows line ends, a line of only brackets, emoji, 8,000 characters, "CUPBOARD" with no colon. It must parse without failing and no name may be empty or over 100 characters (Task 1 `aRoughNoteStillParses`).
3. A link that leads inside the house by a redirect, or a name that resolves to a public and a private address together: refused, nothing fetched (Task 4 `aRedirectToAPrivateHostIsRefused`, `aNameWithAnyPrivateAddressIsRefused`).
4. Two quick taps on Add: the names go on once and the screen closes once (Task 9 `aSecondAddOfTheSameNamesAddsNothing`, Task 10 `addClosesOnceOnADoubleTap`).
5. A recipe opened while the list is offline and its queue is nearly full: nothing is half-added (Task 9 `aRecipeThatWontFitAddsNothing`).

## File map

Roots: `S` = `capability/shopping/src/main/java/uk/co/siland/culvery/capability/shopping`, `R` = `S/recipes`, `T` = `provider/shopping-google-tasks/src/main/java/uk/co/siland/culvery/provider/shopping_google_tasks`, `W` = `provider/recipes-web/src/main/java/uk/co/siland/culvery/provider/recipes_web`, `FIX` = `capability/shopping/src/testFixtures/java/uk/co/siland/culvery/capability/shopping`. Tests sit at the same path under `src/test`.

| New file | Holds |
|---|---|
| `R/RecipeNote.kt` | `Ingredient`, `RecipeNote`, `parseNote`, `writeNote`, `linkIn`, `siteOf` |
| `R/Cupboard.kt` | the built-in list, `cupboardKeys`, `isCupboard`, `noteFrom` |
| `R/RecipeContract.kt` | `RecipeTask`, `RecipesRead`, `RecipeSource`, `PageRecipe`, `ReadIngredient`, `Aside`, `PageRead`, `PageFailure`, `RecipePageReader` |
| `R/RecipeStore.kt`, `S/db/Migrations.kt` | the tablet's copy; the 1 → 2 migration |
| `R/RecipeIntake.kt` | reading the list, taking in waiting links, failures |
| `R/RecipesView.kt`, `R/RecipeWords.kt` | what the screens show; the copy |
| `R/RecipeFiles.kt` | the starter files on the tablet |
| `S/ui/RecipesList.kt`, `S/ui/RecipeScreen.kt` | drawing only |
| `W/IngredientLines.kt`, `W/RecipePages.kt` | the name-and-amount rule; schema.org data in a page |
| `W/SafeFetch.kt` | the locked-down fetch |
| `W/GoustoReader.kt`, `W/WebRecipeReader.kt`, `W/di/RecipesWebModule.kt` | Gousto; the reader; the binding |
| `FIX/SampleRecipes.kt` | sample recipes and a sample page reader |

Changed: `S/db/ShoppingDatabase.kt`, `S/ShoppingStore.kt`, `S/ShoppingActions.kt`, `S/ShoppingChecks.kt`, `S/ShoppingConnections.kt`, `S/ShoppingCapability.kt`, `S/di/ShoppingModule.kt`, `S/ui/ShoppingTab.kt`, `S/ui/ShoppingSettingsPage.kt`, `T/GoogleTasksProvider.kt`, `T/TasksJson.kt`, `T/TasksApi.kt`, `T/TasksConnectFlow.kt`, `T/di/GoogleTasksModule.kt`, `FIX/SampleShoppingProvider.kt`, `app/src/debug/.../di/SampleShoppingModule.kt`, `settings.gradle.kts`, `app/build.gradle.kts`.

---

### Task 1: The recipe note

**Files:** Create `R/RecipeNote.kt`. Test `RecipeNoteTest.kt`.

**Interfaces (produces):**
- `data class Ingredient(val name: String, val amount: String, val cupboard: Boolean)`; `val Ingredient.teaches: Boolean` is true when `cupboard` and the amount has neither "optional" nor "to serve" (any case).
- `data class RecipeNote(val link: String?, val serves: String?, val ingredients: List<Ingredient>)`.
- `const val NOTE_MAX_CHARS = 8_192`, `const val CUPBOARD_HEAD = "Cupboard:"`.
- `fun linkIn(text: String): String?`: the first `http://` or `https://` run up to whitespace.
- `fun siteOf(link: String): String?`: the host without a leading `www.`; null when there is none.
- `fun parseNote(title: String, note: String): RecipeNote`: spec 5.1. The link is the note's first, else the title's. Lines are split on `\r\n` or `\n` and trimmed. A line whose text key is `cupboard` or `cupboard:` starts the second group. A name is the text before a final `(...)`, trimmed and cut to `ADD_MAX_CHARS`; a line with no name left (`()`, `(2)`) is dropped. Same-named lines merge: first group wins, amounts joined with ` + `, empty amounts skipped.
- `fun writeNote(note: RecipeNote): String`: link, `Serves` line, blank, to-buy lines, blank, `Cupboard:`, cupboard lines; a section with nothing in it and its blank line are left out; `Name (amount)` or `Name`. Cut at the last whole line that fits `NOTE_MAX_CHARS`.

- [ ] **Step 1: Write the failing tests.**

```kotlin
@Test fun theSpecsNoteReadsAsWritten() {
    val text = "https://example.com/chicken-traybake\nServes 4\n\nChicken thighs (600g)\nRed onions (2)\n\nCupboard:\nOlive oil (2 tbsp)\nLemon (optional)"
    val note = parseNote("Chicken traybake", text)
    assertEquals("https://example.com/chicken-traybake", note.link)
    assertEquals("Serves 4", note.serves)
    assertEquals(listOf(Ingredient("Chicken thighs", "600g", false), Ingredient("Red onions", "2", false),
        Ingredient("Olive oil", "2 tbsp", true), Ingredient("Lemon", "optional", true)), note.ingredients)
    assertEquals(text, writeNote(note))
}
@Test fun aHandTypedNoteNeedsNoLinkBracketsOrCupboard() =
    assertEquals(RecipeNote(null, null, listOf(Ingredient("Chopped tomatoes", "", false), Ingredient("Mince", "", false))),
        parseNote("Bolognese", "Chopped tomatoes\nMince"))
@Test fun theLinkCanBeTheTitle() = assertEquals("https://example.com/a", parseNote("https://example.com/a", "").link)
@Test fun aRepeatedNameCountsOnceAndJoinsItsAmounts() =
    assertEquals(listOf(Ingredient("Butter", "50g + 50g", false)), parseNote("x", "Butter (50g)\nCupboard:\nbutter (50g)").ingredients)
@Test fun aRoughNoteStillParses() {
    val note = parseNote("x", "A\r\nCUPBOARD\r\n()\r\n(2)\r\n🍋 Lemon (1)\r\n" + "b".repeat(8_000))
    assertEquals(listOf("A", "🍋 Lemon", "b".repeat(100)), note.ingredients.map { it.name })
    assertEquals(listOf(false, true, true), note.ingredients.map { it.cupboard })
}
@Test fun aLongNoteIsCutAtAWholeLine() {
    val note = RecipeNote(null, null, (1..2_000).map { Ingredient("Item $it", "1", false) })
    val text = writeNote(note)
    assertTrue(text.length <= NOTE_MAX_CHARS)
    assertTrue(text.lines().last().matches(Regex("Item \\d+ \\(1\\)")))
}
@Test fun onlyAPlainCupboardLineTeaches() = assertEquals(listOf(true, false, false, false),
    listOf(Ingredient("Oil", "2 tbsp", true), Ingredient("Lemon", "optional", true), Ingredient("Rice", "To serve", true), Ingredient("Mince", "", false)).map { it.teaches })
@Test fun theSiteDropsWww() = assertEquals("example.com", siteOf("https://www.example.com/a?b"))
@Test fun nothingPrintsItsWords() = assertFalse(parseNote("Secret pie", "Eel (1)").toString().contains("Eel"))
```

- [ ] **Step 2:** Run `./gradlew :capability:shopping:testDebugUnitTest --tests '*RecipeNoteTest*'`. Expect FAIL (unresolved).
- [ ] **Step 3:** Implement `R/RecipeNote.kt`.
- [ ] **Step 4:** Run it again. Expect PASS.
- [ ] **Step 5:** Commit: `git commit -m "Read and write a recipe's note"`.

### Task 2: The cupboard list and a note from a page

**Files:** Create `R/RecipeContract.kt` (the page types only in this task), `R/Cupboard.kt`. Test `CupboardTest.kt`.

**Interfaces (produces):**
- In `RecipeContract.kt`: `enum class Aside { OPTIONAL, TO_SERVE, BASIC }`; `data class ReadIngredient(val name: String, val amount: String, val aside: Aside? = null)`; `data class PageRecipe(val name: String, val serves: String?, val ingredients: List<ReadIngredient>)`; `enum class PageFailure { NO_RECIPE, CANT_REACH, REFUSED }`; `sealed interface PageRead { data class Found(val recipes: List<PageRecipe>) : PageRead; data class Failed(val why: PageFailure) : PageRead }`; `interface RecipePageReader { suspend fun read(link: String): PageRead }` (main-safe, throws only cancellation).
- In `Cupboard.kt`: `internal val BUILT_IN_CUPBOARD: Set<String>` of text keys (spec 5.7: oils, butter, flours, sugars, salt, pepper, dried herbs and spices, stock cubes, vinegars, soy sauce, tomato purée, mustard, garlic, baking powder, bicarbonate of soda, honey, Worcestershire sauce, cornflour and the like; at least 60 entries); `fun cupboardKeys(notes: List<RecipeNote>): Set<String>` (the built-in keys plus the key of every ingredient that `teaches`); `fun isCupboard(name: String, keys: Set<String>): Boolean` (the name's key, its last word's key or its last two words' key is in `keys`); `fun noteFrom(link: String, recipe: PageRecipe, keys: Set<String>): RecipeNote`.
- `noteFrom`: `OPTIONAL` goes below with `optional` as the amount or `amount, optional`; `TO_SERVE` goes below with `to serve` likewise; `BASIC` goes below as it is; any other goes below when `isCupboard`, else to buy. `serves` is written as `Serves 4` when the page gave a bare number, else as the page gave it.

- [ ] **Step 1: Write the failing tests.**

```kotlin
private val keys = cupboardKeys(emptyList())
@Test fun theBuiltInListMatchesByLastWords() {
    assertTrue(isCupboard("Olive oil", keys)); assertTrue(isCupboard("Garlic-infused oil", keys))
    assertTrue(isCupboard("Plain flour", keys)); assertTrue(isCupboard("Ground cumin", keys))
    assertFalse(isCupboard("Chicken thighs", keys)); assertFalse(isCupboard("Milk", keys))
}
@Test fun aLineMovedBelowCupboardTeachesTheHouse() {
    val taught = cupboardKeys(listOf(parseNote("x", "Mince\nCupboard:\nTinned tomatoes (2)")))
    assertTrue(isCupboard("Tinned tomatoes", taught))
}
@Test fun anOptionalOrToServeLineTeachesNothing() {
    val taught = cupboardKeys(listOf(parseNote("x", "Cupboard:\nLemon (optional)\nRice (to serve)")))
    assertFalse(isCupboard("Lemon", taught)); assertFalse(isCupboard("Rice", taught))
}
@Test fun aPageBecomesANoteInTwoGroups() {
    val page = PageRecipe("Chilli", "6", listOf(ReadIngredient("Lean beef mince", "1kg"), ReadIngredient("Olive oil", "2 tbsp"),
        ReadIngredient("Red wine", "250ml", Aside.OPTIONAL), ReadIngredient("Rice", "", Aside.TO_SERVE), ReadIngredient("Salt", "", Aside.BASIC)))
    assertEquals("https://example.com/c\nServes 6\n\nLean beef mince (1kg)\n\nCupboard:\nOlive oil (2 tbsp)\nRed wine (250ml, optional)\nRice (to serve)\nSalt",
        writeNote(noteFrom("https://example.com/c", page, keys)))
}
```

- [ ] **Step 2:** Run `--tests '*CupboardTest*'`. Expect FAIL.
- [ ] **Step 3:** Implement both files.
- [ ] **Step 4:** Run. Expect PASS.
- [ ] **Step 5:** Commit: `git commit -m "Sort a recipe's ingredients with the house cupboard list"`.

### Task 3: `:provider:recipes-web`: a page's recipe and the name-and-amount rule

**Files:** Create `provider/recipes-web/build.gradle.kts` (as `provider/calendar-midsussex`'s, with `implementation(project(":capability:shopping"))`, `:core:net`, `:core:plugin`, `libs.okhttp`, `libs.jsoup`, `libs.kotlinx.serialization.json`, `testImplementation(libs.okhttp.mockwebserver)`; no Compose plugin), `W/IngredientLines.kt`, `W/RecipePages.kt`. Modify `settings.gradle.kts` (`include(":provider:recipes-web")`). Tests `IngredientLinesTest.kt`, `RecipePagesTest.kt`, fixtures under `src/test/resources/pages/` (`clean.html`, `graph.html`, `two.html`, `none.html`), each a hand-made page of invented recipes.

**Interfaces (produces):**
- `internal fun readLine(line: String): ReadIngredient`: spec 5.4's rule. HTML entities are already decoded by the caller.
- `internal fun recipesIn(html: String): List<PageRecipe>`: every schema.org `Recipe` in the page's `application/ld+json` blocks (top level, in an array, in `@graph`, `@type` a string or a list), in page order; `name`, `recipeYield` (a string, a number, or the first of a list) and `recipeIngredient` through `readLine`. A block that isn't JSON is skipped. A recipe with no ingredients is left out.

- [ ] **Step 1: Write the failing tests.** `IngredientLinesTest` is one table; each row is a line and its expected `ReadIngredient`:

```kotlin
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
)
@Test fun eachLineGivesItsNameAndAmount() = lines.forEach { (line, expected) -> assertEquals(line, expected, readLine(line)) }
@Test fun aLineOfNothingKeepsNothing() = assertEquals(ReadIngredient("", ""), readLine("   "))
```

`RecipePagesTest`: `aCleanPageGivesItsRecipe` (name, `Serves 6` from `"recipeYield": "Serves 6"`, three ingredients, `&amp;` in the name decoded), `aRecipeInsideAGraphIsFound`, `aTypeListIsRead` (`"@type": ["Recipe", "NewsArticle"]`), `aPageWithTwoRecipesGivesBothInOrder`, `aPageWithNoRecipeGivesNone`, `aBrokenBlockIsSkippedAndTheNextRead`, `aNumberYieldIsRead` (`"recipeYield": 5` gives `"5"`).

- [ ] **Step 2:** Run `./gradlew :provider:recipes-web:testDebugUnitTest`. Expect FAIL (unresolved).
- [ ] **Step 3:** Implement. `readLine`: take a leading amount (digits, `½ ¼ ¾ ⅓ ⅔`, `1/2`, ranges with `-` or `–`, `N x`, a unit from a fixed list, a size word `small|medium|large|level|heaped`, and for a metric/imperial pair keep what is before the `/`); a glued unit (`1sprig`) is split; `of` after the amount is dropped; a phrase amount is kept only for `good shake of`, `pinch of`, `handful of`, `splash of`, `knob of`. Then cut the rest at the first `,` or `(`, and at ` chopped`, ` sliced`, ` cut into`, ` finely`, ` roughly`, ` thinly`, ` thickly`, ` peeled`, ` drained`, ` grated`, ` diced`, ` crushed`, ` halved`, ` torn`, ` minced`. `(optional)` anywhere sets `OPTIONAL`. A line ending `to serve` sets `TO_SERVE` and is not cut: its name is the whole line less `, to serve`. For any other line, when what is left after the cut still has ` or ` or ` and ` in it, or is empty, the whole trimmed line is the name with an empty amount (and its aside). Capitalise the name's first letter. jsoup selects the script blocks; `Json.parseToJsonElement` reads them.
- [ ] **Step 4:** Run. Expect PASS. Run `./gradlew :build-logic:convention:test` and extend `ModuleBoundaries` if it fails for the new module.
- [ ] **Step 5:** Commit: `git commit -m "Read a recipe and its ingredient lines from a page"`.

### Task 4: The locked-down fetch

**Stronger reviewer: security.** Spec 5.3 is the requirement; read it in full.

**Files:** Create `W/SafeFetch.kt`. Test `SafeFetchTest.kt`.

**Interfaces (produces):**
- `enum class FetchRefusal { SCHEME, PORT, USER, LITERAL_ADDRESS, PRIVATE_ADDRESS, TOO_MANY_REDIRECTS, TYPE, TOO_BIG, STATUS }`
- `sealed interface Fetched { data class Page(val text: String) : Fetched; data class Refused(val why: FetchRefusal) : Fetched; data object Unreachable : Fetched }`
- `internal fun isPublicAddress(address: InetAddress): Boolean`: false for any-local, loopback, link-local, site-local, multicast, IPv4 `0.0.0.0/8`, `100.64.0.0/10`, `192.0.0.0/24`, `198.18.0.0/15`, `240.0.0.0/4`, and IPv6 `fc00::/7` and `64:ff9b::/96`.
- `internal class PublicDns(private val delegate: Dns = Dns.SYSTEM, private val allowed: (InetAddress) -> Boolean = ::isPublicAddress) : Dns`: throws `UnknownHostException` when any address the delegate returns is not allowed.
- `internal data class FetchRules(val schemes: Set<String> = setOf("https"), val port: Int? = 443, val allowLiteralHosts: Boolean = false, val types: Set<String> = setOf("text/html"))`
- `internal fun checkUrl(url: HttpUrl, rules: FetchRules): FetchRefusal?`
- `internal class SafeFetch(client: OkHttpClient, private val rules: FetchRules = FetchRules())`, with `suspend fun get(link: String, types: Set<String> = rules.types): Fetched`. `companion fun client(dns: Dns = PublicDns()): OkHttpClient`: `internetHttpClient()` with `followRedirects(false)`, `followSslRedirects(false)`, `proxy(Proxy.NO_PROXY)`, `callTimeout` 15 s, that `dns`, and `withUserAgent("Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36")`; no cookie jar, no cache.
- `get` checks the URL, sends a GET, and on a 301, 302, 303, 307 or 308 resolves `Location` against the current URL, checks it, and goes again, five hops at most. A 2xx with an allowed `Content-Type` (the part before `;`) is read with `Call.await(2 * 1024 * 1024)`; `BodyTooLarge` is `TOO_BIG`; any other status is `STATUS`; an `UnknownHostException` from `PublicDns` for a disallowed address is `PRIVATE_ADDRESS`; other `IOException`s are `Unreachable`. An unparseable link is `SCHEME`. One fetch at a time (a `Mutex`).

- [ ] **Step 1: Write the failing tests.** URL rules, with `"…".toHttpUrl()`: `httpIsRefused` (`SCHEME`), `anotherPortIsRefused` (`https://example.com:8443/` gives `PORT`), `aUserNameIsRefused` (`https://a@example.com/` gives `USER`), `aLiteralAddressIsRefused` (`https://192.168.1.10/` and `https://[::1]/` give `LITERAL_ADDRESS`), `aPlainHttpsLinkPasses` (null). Addresses: `privateFamiliesAreNotPublic` over `127.0.0.1`, `10.1.2.3`, `172.16.0.1`, `192.168.1.10`, `169.254.1.1`, `100.64.0.1`, `0.0.0.0`, `224.0.0.1`, `::1`, `fe80::1`, `fd00::1`, `64:ff9b::c0a8:10a`; `aPublicAddressIsPublic` over `93.184.216.34` and `2606:2800:220:1::1`. Dns, with a fake delegate: `aNameWithAnyPrivateAddressIsRefused` (a public and `192.168.1.10` together throws), `aNameWithOnlyPublicAddressesResolves`. The loop, with MockWebServer reached by the name `localhost` (`server.url("/").newBuilder().host("localhost")`), `FetchRules(schemes = setOf("http"), port = null)` and a client whose `PublicDns` allows loopback: `aPageIsFetched`; `aRedirectIsFollowed`; `sixRedirectsAreRefused` (`TOO_MANY_REDIRECTS`); `aRedirectToAPrivateHostIsRefused` (`Location: http://192.168.1.10/` gives `LITERAL_ADDRESS` and the server sees one request); `aRedirectToANameThatResolvesPrivateIsRefused` (the fake Dns answers `inside.example` with `192.168.1.10`: `PRIVATE_ADDRESS`); `theWrongTypeIsRefused` (`application/pdf` gives `TYPE`); `aBodyOverTwoMegabytesIsRefused` (`TOO_BIG`); `aSlowAnswerIsUnreachable` (a body delayed past a 200 ms test timeout); `a403IsRefused` (`STATUS`); `noCookieIsSentBack` (a `Set-Cookie` on the first answer, a redirect, and no `Cookie` header on the second request); `theRequestCarriesNothingOfTheHouse` (headers are only Host, Connection, Accept-Encoding, User-Agent and Accept).
- [ ] **Step 2:** Run `--tests '*SafeFetchTest*'`. Expect FAIL.
- [ ] **Step 3:** Implement `W/SafeFetch.kt`. Log `fetch refused (<name>)` or `fetch failed (<class>)` only.
- [ ] **Step 4:** Run. Expect PASS.
- [ ] **Step 5:** Commit: `git commit -m "Fetch a recipe page without reaching inside the house"`.

### Task 5: The web reader and Gousto

**Files:** Create `W/GoustoReader.kt`, `W/WebRecipeReader.kt`, `W/di/RecipesWebModule.kt`. Modify `app/build.gradle.kts` (`implementation(project(":provider:recipes-web"))`). Tests `GoustoReaderTest.kt`, `WebRecipeReaderTest.kt`; fixture `src/test/resources/gousto/recipe.json`, hand-made in the shape of spec 5.5 and ruling 7 with invented foods: `data.entry.title`, `ingredients[]` (`label`, `name`, `gousto_uuid`), `basics[]` (`title`), `portion_sizes[]` (`portions`, `ingredients_skus[]` with `id` and `quantities.in_box`), for 2 and 4 portions. Check the shape against the two saved answers in `culvery-notes/recipes/gousto/` before writing it; never copy from them.

**Interfaces (produces):**
- `internal fun goustoSlug(link: String): String?`: the last path segment when the host is `gousto.co.uk` or `www.gousto.co.uk` and the path starts `/cookbook/`; else null.
- `internal fun goustoRecipe(json: String): PageRecipe?`: ruling 7; `serves` is the portion count as text; `basics` are `ReadIngredient(title, "", Aside.BASIC)`.
- `internal const val GOUSTO_RECIPE_URL = "https://production-api.gousto.co.uk/cmsreadbroker/v1/recipe/"`
- `class WebRecipeReader @Inject constructor() : RecipePageReader`, with an internal constructor taking a `SafeFetch`. A Gousto link fetches `GOUSTO_RECIPE_URL + slug` with `types = setOf("application/json")`; any other link is fetched as a page and read with `recipesIn`. `Fetched.Unreachable` is `Failed(CANT_REACH)`; `Fetched.Refused` is `Failed(REFUSED)`; no recipe found is `Failed(NO_RECIPE)`.
- `RecipesWebModule` binds `@IntoSet RecipePageReader`.

- [ ] **Step 1: Write the failing tests.** `GoustoReaderTest`: `theSlugIsTheLastPartOfACookbookLink` (with and without `www.`, with a `?query`), `anotherSiteHasNoSlug`, `fourPortionsAreTaken` (names capitalised from `name`; amounts `40g`, `2 x 40g`, `2`, `""`), `theLargestIsTakenWhenThereIsNoFour`, `basicsGoAsBasicsAndWaterIsLeftOut`, `anAnswerInAnotherShapeGivesNull`. `WebRecipeReaderTest` with MockWebServer and test rules: `aPageWithARecipeIsFound`, `aPageWithoutIsNoRecipe`, `anUnreachableSiteIsCantReach`, `aRefusedFetchIsRefused`, `noLogLineCarriesALinkOrAHost`.
- [ ] **Step 2:** Run `./gradlew :provider:recipes-web:testDebugUnitTest`. Expect FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run, then `./gradlew :app:assembleDebug`. Expect PASS and a build.
- [ ] **Step 5:** Commit: `git commit -m "Read Gousto's recipes and bind the web reader"`.

### Task 6: Where recipes are kept: the seam and Google Tasks

**Files:** Modify `R/RecipeContract.kt`, `T/GoogleTasksProvider.kt`, `T/TasksJson.kt` (`TaskDto.notes`, a `TaskNote(title, notes)` body hiding both in `toString`), `T/TasksApi.kt` (`TasksCall.RECIPES_LIST`, `RECIPE_GET`, `RECIPE_PATCH`, `RECIPE_INSERT`; the list read counts as a read), `T/TasksConnectFlow.kt` (`findOrMakeShoppingList` becomes `findOrMakeList(account, title)`; `RECIPES_LIST_TITLE = "Recipes"`, `CONFIG_RECIPES = "recipes"`), `T/di/GoogleTasksModule.kt` (bind `@IntoSet RecipeSource`), `S/di/ShoppingModule.kt` (`@Multibinds Set<RecipeSource>` and `Set<RecipePageReader>`), `FIX/SampleShoppingProvider.kt`. Tests `GoogleTasksRecipesTest.kt` with fixtures `tasks/recipes_page.json`, `tasks/recipe_task.json`; `SampleShoppingProviderTest.kt`.

**Interfaces (produces):**
- `data class RecipeTask(val id: String, val title: String, val note: String, val changedAt: Instant)`, printing its id and time only.
- `data class RecipesRead(val connection: Connection, val recipes: List<RecipeTask>)`.
- ```kotlin
  interface RecipeSource {
      val providerId: String
      /** The open recipes in the source's order. [RecipesRead.connection] differs from [conn] when the list was just found or made. */
      suspend fun recipes(conn: Connection): RecipesRead
      /** Writes only if the task's changed time is still [readAt]; null when it has changed. */
      suspend fun write(conn: Connection, id: String, title: String, note: String, readAt: Instant): RecipeTask?
      suspend fun add(conn: Connection, title: String, note: String): RecipeTask
      suspend fun remakeRecipes(conn: Connection): Connection
  }
  ```
  It throws what `ShoppingProvider` throws; `ListGoneException` means the Recipes list.
- `GoogleTasksProvider : ShoppingProvider, RecipeSource`. `recipes`: with no `CONFIG_RECIPES` in the config, find or make the list and return the connection with it; then `tasks.list` with `showCompleted=false`, fields `items(id,title,notes,updated,position,parent),nextPageToken`, in Google's order; a 404 is `ListGoneException`. `write`: `tasks.get`, and when its `updated` equals `readAt` a `tasks.patch` of `title` and `notes`; a 404 on either is `ItemGoneException`. `add`: `tasks.insert` with title and notes. `remakeRecipes`: find or make by name, as `remakeList`.
- `SampleShoppingProvider` implements `RecipeSource` in memory: `fun recipeFromAPhone(title: String, note: String): RecipeTask`, `fun editRecipeOnAPhone(id: String, note: String)`, `var recipesGone: Boolean`, each change moving the task's time to the clock's now.

- [ ] **Step 1: Write the failing tests.** `GoogleTasksRecipesTest`: `theFirstReadFindsOrMakesTheListAndReturnsItInTheConnection`, `aLaterReadUsesTheStoredList` (no `tasklists` call), `recipesComeInGooglesOrderWithTheirNotes`, `aDeletedListIsListGone`, `aTaskUnchangedSinceTheReadIsWritten` (the patch body has the title and notes), `aTaskChangedSinceTheReadIsNotWritten` (returns null and no patch is sent), `aNewRecipeIsInserted`, `noLogLineCarriesATitleOrANote` (extend `GoogleTasksLogTest`'s pattern). `SampleShoppingProviderTest`: `aPhonesRecipeIsListed`, `aWriteAfterAPhonesEditIsRefused`.
- [ ] **Step 2:** Run `./gradlew :provider:shopping-google-tasks:testDebugUnitTest :capability:shopping:testDebugUnitTest --tests '*Recipes*' --tests '*SampleShoppingProvider*'`. Expect FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run both modules' whole suites. Expect PASS with no existing test edited.
- [ ] **Step 5:** Commit: `git commit -m "Keep recipes in a Recipes list in Google Tasks"`.

### Task 7: The tablet's copy

**Files:** Modify `S/db/ShoppingDatabase.kt` (version 2, three entities, `RecipeDao`), `S/ShoppingStore.kt` (`connect` and `stop` clear the three tables too), `S/di/ShoppingModule.kt` (`addMigrations(SHOPPING_MIGRATION_1_2)`). Create `S/db/Migrations.kt`, `R/RecipeStore.kt`. Commit the exported `capability/shopping/schemas/.../2.json`. Tests `ShoppingMigrationTest.kt` (as `capability/calendar/src/test/.../CalendarMigrationTest.kt` does it), `RecipeStoreTest.kt`.

**Interfaces (produces):**
- Tables: `recipe` (`id` PK, `title`, `note`, `position`, `changedAtMillis`); `recipe_failure` (`id` PK, `why`, `atMillis`, `changedAtMillis`); `recipe_state` (`slot` PK always 0, `listGone`, `lastReadMillis` nullable).
- `data class RecipeFailure(val why: PageFailure, val atMillis: Long, val changedAtMillis: Long)`
- ```kotlin
  @Singleton class RecipeStore @Inject constructor(db: ShoppingDatabase) {
      val recipes: Flow<List<RecipeTask>>
      suspend fun recipesNow(): List<RecipeTask>
      /** Replaces the copy, clears listGone, and drops failures whose task is gone or has changed. */
      suspend fun saveRead(recipes: List<RecipeTask>, atMillis: Long)
      suspend fun put(recipe: RecipeTask)            // one task written or added by the wall, kept in place or put last
      val failures: Flow<Map<String, RecipeFailure>>
      suspend fun failuresNow(): Map<String, RecipeFailure>
      suspend fun failed(id: String, why: PageFailure, changedAtMillis: Long, atMillis: Long)
      suspend fun clearFailure(id: String)
      val listGone: Flow<Boolean>
      suspend fun setListGone()
  }
  ```

- [ ] **Step 1: Write the failing tests.** `ShoppingMigrationTest.oneToTwoKeepsTheListAndAddsTheRecipeTables` (a v1 file with a connection, an item, a queued add and a learned row opens at v2 with all four intact and the three tables empty). `RecipeStoreTest`: `aReadReplacesTheCopyInOrder`, `aReadDropsAFailureWhoseTaskChanged`, `aReadKeepsAFailureWhoseTaskIsTheSame`, `aReadClearsListGone`, `stoppingShoppingClearsTheRecipes`, `reconnectingClearsTheRecipes`.
- [ ] **Step 2:** Run `--tests '*ShoppingMigration*' --tests '*RecipeStore*'`. Expect FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./gradlew :capability:shopping:testDebugUnitTest`. Expect PASS.
- [ ] **Step 5:** Commit: `git commit -m "Keep the recipes on the tablet"`.

### Task 8: Taking recipes in

**Stronger reviewer: state-heavy.** Spec 5.2 is the requirement.

**Files:** Create `R/RecipeIntake.kt`. Modify `S/ShoppingChecks.kt` (the injected constructor's check becomes `{ sync.check(); intake.check() }`), `FIX/SampleRecipes.kt` (create: `class SampleRecipeReader(val pages: MutableMap<String, PageRead> = mutableMapOf()) : RecipePageReader`, counting `reads`, answering `Failed(NO_RECIPE)` for an unknown link). Test `RecipeIntakeTest.kt` on `ShoppingRig` (give the rig `recipes = RecipeStore(db)`, `reader = SampleRecipeReader()` and `intake`).

**Interfaces (produces):**
- `const val RECIPE_SETTLE_MS = 60_000L`, `const val RECIPE_RETRY_MS = 24 * 60 * 60_000L`, `const val RECIPE_READS_PER_HOUR = 10`
- ```kotlin
  @Singleton class RecipeIntake @Inject constructor(
      private val shopping: ShoppingStore, private val recipes: RecipeStore,
      private val sources: Set<@JvmSuppressWildcards RecipeSource>,
      private val readers: Set<@JvmSuppressWildcards RecipePageReader>, private val clock: WallClock,
  ) {
      /** The ids being read now. */
      val reading: StateFlow<Set<String>>
      /** Reads the list, then takes in what is waiting. Throws only cancellation. */
      suspend fun check()
      /** Forgets [id]'s failure and takes it in now, whatever its settle time. */
      suspend fun tryAgain(id: String)
  }
  ```
- One pass at a time (a `Mutex`). `check`: no connection or no source for it does nothing. `source.recipes(conn)`; a returned connection that differs is stored with `ShoppingStore.replaceConnection`; `ListGoneException` sets `listGone` and logs `list gone`; any other failure logs `A pass failed (<class>)` and leaves the copy. Then `saveRead`, log `read <n>`.
- A task is **waiting** when `parseNote(title, note)` has a link and no ingredients. It is taken in when its `changedAt` is at least `RECIPE_SETTLE_MS` old, it has no failure younger than `RECIPE_RETRY_MS`, and fewer than `RECIPE_READS_PER_HOUR` pages were read in the last hour. The page read happens outside any Shopping lock.
- On `Found`: the task takes the recipe whose name's text key matches its title's, else the first. The note is `writeNote(noteFrom(link, recipe, cupboardKeys(every other recipe's parsed note)))`. The title is the recipe's name when the task's title is blank, is a link, or equals the link's site; else the task's own. `source.write(..., readAt = task.changedAt)`: a task back is `put`; null logs `write skipped, changed`. For each other recipe on the page with no open recipe of that name (text key), `source.add(name, its note with the same link)` and `put`. Log `taken in <n>`.
- On `Failed`: `recipes.failed(id, why, task.changedAt, now)`, log `page failed (<why>)`. With no reader bound, `Failed(NO_RECIPE)`.

- [ ] **Step 1: Write the failing tests.** `aLinkInTheNotesIsReadAndItsNoteWritten`; `aLinkAsTheTitleTakesTheRecipesName`; `aPersonsTitleIsKept`; `aTaskChangedInTheLastMinuteIsLeft` (then taken in once the minute has passed); `aTaskWithAnIngredientLineIsNeverWritten` (no page read, no write); `aTaskEditedOnAPhoneDuringTheReadIsNotWritten` (the reader edits the task through the sample provider as it answers; the note on the provider is the phone's); `twoRecipesOnAPageMakeTwoTasks`; `readingThatPageAgainAddsNothing` (clear the first task's lines on the "phone", pass the minute, check: still two tasks, the first keeps its own dish); `aFailureIsRememberedAndNotRetriedInsideADay` (reader `reads` is 1 after three checks); `tryAgainReadsAtOnce`; `anEditOnAPhoneClearsTheFailure`; `theEleventhPageInAnHourWaits`; `aDeletedListSetsListGoneAndKeepsTheCopy`; `aSourceThatThrowsLeavesTheCopyAndDoesNotThrow`; `aCupboardLineInOneRecipeMovesTheSameIngredientInTheNextRead`; `anExistingNoteIsNeverMoved`; `noLogLineCarriesANameOrALink` (as `ShoppingLogTest`).
- [ ] **Step 2:** Run `--tests '*RecipeIntake*'`. Expect FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./gradlew :capability:shopping:testDebugUnitTest`. Expect PASS; `ShoppingChecksTest` unedited.
- [ ] **Step 5:** Commit: `git commit -m "Take in a recipe sent from a phone"`.

### Task 9: A recipe's names onto the list

**Files:** Modify `S/ShoppingActions.kt`. Test `ShoppingActionsTest.kt` (new cases only).

**Interfaces (produces):**
- `sealed interface RecipeAdd { data class Added(val count: Int) : RecipeAdd; data object Full : RecipeAdd }`
- `suspend fun addFromRecipe(names: List<String>): RecipeAdd` on `ShoppingActions`, under the lock, in one `store.inTransaction`: clean each name as `addLocked` does; drop empties, names matching an open shown row by `textKey`, and repeats within `names`; if the queue's size plus what is left is over `QUEUE_MAX`, return `Full` with nothing queued; enqueue what is left last name first, each with its own `newShoppingKey()` and the `excludeIds` `addLocked` works out; no `learning.added`; no rate cap and no entry in `recentAdds`; `loop.wake()`.

- [ ] **Step 1: Write the failing tests.**

```kotlin
@Test fun aRecipesNamesShowInTheRecipesOrder() = runTest {
    val rig = rig(open = listOf("Milk")); rig.connect(); rig.sync.check()
    assertEquals(RecipeAdd.Added(3), rig.actions().addFromRecipe(listOf("Mince", "Onions", "Peppers")))
    assertEquals(listOf("Mince", "Onions", "Peppers", "Milk"), shown(rig.store.itemsNow(), rig.store.queueNow(), null).map { it.text })
    rig.sync.check()
    assertEquals(listOf("Mince", "Onions", "Peppers", "Milk"), rig.openTexts())
}
@Test fun anOpenMatchIsSkipped()            // "milk" with Milk open: Added(1) for listOf("milk", "Mince")
@Test fun aSecondAddOfTheSameNamesAddsNothing()   // Added(2) then Added(0); the queue holds 2
@Test fun seventeenNamesAreNotRateLimited()  // Added(17), no toast
@Test fun aRecipeThatWontFitAddsNothing()    // 298 queued, 3 names: Full, the queue still 298
@Test fun aRecipeAddTeachesNothing()         // after addFromRecipe and two checks, store.learned.first() has no "Mince"
@Test fun aNameTheHouseAlreadyKnowsKeepsItsCount()  // add("Mince") by hand, tick it, addFromRecipe(listOf("Mince")): count stays 1
```

- [ ] **Step 2:** Run `--tests '*ShoppingActionsTest*'`. Expect the new ones FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expect PASS.
- [ ] **Step 5:** Commit: `git commit -m "Add a recipe's ingredients to the list without learning them"`.

### Task 10: The screens

**Files:** Create `R/RecipesView.kt`, `R/RecipeWords.kt`, `S/ui/RecipesList.kt`, `S/ui/RecipeScreen.kt`. Modify `S/ui/ShoppingTab.kt` (the button in `AddCard`; `ShoppingTabHost` holds which of the tab, the list or a recipe is showing), `S/ShoppingCapability.kt` (pass `RecipesView`, `RecipeIntake`, `ShoppingConnections`), `S/ShoppingConnections.kt` (`suspend fun remakeRecipes(): Boolean`: asks `access.mayManageConnections()` as `remakeList` does, calls `RecipeSource.remakeRecipes`, stores the connection, and `RecipeStore.saveRead(emptyList(), now)` so the list-gone line goes; false when refused or it fails, with `remakeList`'s toast on failure). Tests `RecipesViewTest.kt`, `RecipeWordsTest.kt`, `ui/RecipesTest.kt`, `ui/RecipesScreenshotTest.kt`.

**Interfaces (produces):**
- `enum class RecipeStatus { READY, READING, UNREADABLE, CANT_REACH, EMPTY }`
- `data class RecipeRow(val id: String, val title: String, val status: RecipeStatus)`; `data class RecipesState(val rows: List<RecipeRow>, val listGone: Boolean)`
- `data class RecipeLine(val name: String, val amount: String, val onList: Boolean)`; `data class RecipeDetail(val id: String, val title: String, val serves: String?, val site: String?, val status: RecipeStatus, val toBuy: List<RecipeLine>, val cupboard: List<RecipeLine>)`
- `@Singleton class RecipesView @Inject constructor(recipes: RecipeStore, intake: RecipeIntake, shopping: ShoppingView)` with `val state: Flow<RecipesState>` and `fun detail(id: String): Flow<RecipeDetail?>` (null once the recipe is gone).
- Status: ingredients present is `READY`; else a link being read, or waiting with no failure, is `READING`; a `CANT_REACH` failure is `CANT_REACH`; any other failure is `UNREADABLE`; no link and no ingredients is `EMPTY`. A row's title is the task's, or its link's site when the title is blank or a link. `onList` is true when an unticked shown shopping row has the name's `textKey`.
- `RecipeWords.kt`, verbatim: `RECIPES = "Recipes"`; `RECIPES_HINT = "Add a recipe from your phone: put its link in the Recipes list in Google Tasks."`; `RECIPES_EMPTY = "No recipes yet. Add one from your phone: put a recipe’s link in the Recipes list in Google Tasks."`; `RECIPES_LIST_GONE = "The Recipes list was deleted in Google Tasks."`; `MAKE_RECIPES_LIST = "Make a new Recipes list"`; `READING = "Reading…"`; `TO_BUY = "To buy"`; `TO_BUY_HINT = "tap to leave one off"`; `CUPBOARD = "Cupboard and optional"`; `CUPBOARD_HINT = "tap any you need"`; `ON_THE_LIST = "On the list"`; `fun addToList(n: Int) = "Add $n to the list"`; `fun addedFrom(n: Int, recipe: String) = "Added $n from $recipe."`; `ALREADY_ON_LIST = "Those are already on the list."`; `fun listFull(service: String) = "The list can’t take any more until it reaches $service."`; `COULDNT_READ = "Couldn’t read this page. Add the ingredients to its note in the Recipes list in Google Tasks."`; `fun cantReachSite(site: String) = "Can’t reach $site. Try again when the internet is back."`; `NO_INGREDIENTS = "This recipe has no ingredients yet. Add them to its note in the Recipes list in Google Tasks."`; `TRY_AGAIN = "Try again"`; `CLOSE = "Close"`. "Google Tasks" in these is the provider's `displayName`, passed in where the string is built.
- Test tags: `shopping_recipes` (the button, shown only with a `RecipeSource` for the connection); `recipes_list`, `recipes_hint`, `recipes_empty`, `recipes_gone`, `recipes_make_list`, `recipes_close`, `recipe_row_<index>`; `recipe_screen`, `recipe_title`, `recipe_serves`, `recipe_buy_<index>`, `recipe_cupboard_<index>`, `recipe_add`, `recipe_problem`, `recipe_try_again`, `recipe_close`.
- Behaviour (spec 5.6): the list opens with `checks.askNow()`; rows in columns filled down then across, as `ListCard`; a recipe's rows reuse `TickRow`'s circle with the tick drawn for chosen; an `onList` row shows `ON_THE_LIST`, is disabled and isn't counted; Add is disabled at 0; pressing it calls `addFromRecipe` with the chosen names in the recipe's order (to buy, then cupboard), then closes to the tab and toasts `addedFrom`, `ALREADY_ON_LIST` for `Added(0)`, or `listFull` for `Full` (the screen stays). `recipes_make_list` calls `ShoppingConnections.remakeRecipes()`. TalkBack: each row's content description is its name, its amount and "ticked" or "not ticked"; `On the list` rows say so.

- [ ] **Step 1: Write the failing tests.** `RecipesViewTest`: `eachStatusIsWorkedOut` (one recipe per status), `aLinkTitleShowsItsSite`, `anIngredientOpenOnTheListIsOnList` (case and accents differ), `aTickedOffItemIsNotOnList`, `theDetailGoesNullWhenTheRecipeGoes`. `RecipeWordsTest`: `addToList(6)`, `addedFrom(6, "Chilli")`, `cantReachSite("example.com")` verbatim. `RecipesTest` (Compose, Robolectric): `theButtonShowsOnlyWithARecipeSource`; `theButtonOpensTheListAndCloseReturns`; `toBuyStartsTickedAndCupboardUnticked` (Add reads `Add 2 to the list`); `aTapFlipsARowAndTheCount`; `addIsDisabledAtNothing`; `anOnListRowCantBeTicked`; `addPutsTheNamesOnTheListAndCloses`; `addClosesOnceOnADoubleTap` (two clicks before the first settles: the queue holds the names once); `anUnreadableRecipeOffersTryAgainAndNoAdd`; `aFullQueueKeepsTheScreenAndSaysSo`; `makingANewRecipesListAsksForAPinAndClearsTheLine` (and `ShoppingConnectionsTest.remakingTheRecipesListStoresItAndClearsListGone`); `theButtonIsNotClippedAtFontScale13`. `RecipesScreenshotTest`, light and dark: `add_card_recipes`, `recipes_empty`, `recipes_few` (with one reading and one unreadable), `recipes_gone`, `recipe_short`, `recipe_17_lines`, `recipe_on_list`, `recipe_none_ticked`, `recipe_unreadable`, `recipe_no_ingredients`, and `recipe_17_lines_font13_dark`. Sample household and invented recipes only.
- [ ] **Step 2:** Run `--tests '*Recipes*' --tests '*RecipeWords*'`. Expect FAIL.
- [ ] **Step 3:** Implement. Re-record only the new baselines and any Shopping tab baseline the button changes; list those in the commit message.
- [ ] **Step 4:** Run `./gradlew :capability:shopping:testDebugUnitTest :capability:shopping:verifyRoborazziDebug :core:ui:testDebugUnitTest --tests '*CopyScan*'`. Expect PASS.
- [ ] **Step 5:** Commit: `git commit -m "Show the recipes and add one's ingredients from the Shopping tab"`.

### Task 11: Settings, the starter files and the sample household

**Files:** Create `R/RecipeFiles.kt`. Modify `S/ShoppingConnections.kt`, `S/ui/ShoppingSettingsPage.kt`, `S/ShoppingWords.kt` or `R/RecipeWords.kt`, `FIX/SampleRecipes.kt`, `app/src/debug/java/uk/co/siland/culvery/di/SampleShoppingModule.kt`. Tests `RecipeFilesTest.kt`, `ShoppingConnectionsTest.kt`, `ui/ShoppingSettingsTest.kt`, `ui/ShoppingSettingsScreenshotTest.kt`.

**Interfaces (produces):**
- `class RecipeFiles(private val folder: () -> File?, private val io: CoroutineDispatcher)` with an `@Inject` constructor using `context.getExternalFilesDir(null)?.resolve("recipes")` and `Dispatchers.IO`, as `SoundLibrary` does. `suspend fun read(): List<Pair<String, String>>`: each `*.txt` file by name order, at most 100 files of at most 16 KB, UTF-8; the first non-blank line is the title, the rest the note; a file with no title is skipped. `suspend fun any(): Boolean`.
- `ShoppingConnections.addRecipeFiles(): Int?`, asking `access.mayManageConnections()` as `remakeList` does (null when refused). It adds a task for each file whose title's text key isn't an open recipe's, through `RecipeSource.add`, puts each in `RecipeStore`, and returns how many.
- Settings › Shopping, when on and `RecipeFiles.any()`: a button `ADD_RECIPE_FILES = "Add recipes from this tablet"`, tag `shopping_recipe_files`; then the toast `fun recipesAdded(n: Int) = "Added ${plural(n.toLong(), "recipe")}."` or `RECIPES_ALREADY = "Those recipes are already in the list."`.
- `FIX/SampleRecipes.kt`: `val SAMPLE_RECIPES: List<Pair<String, String>>` of three invented recipes (a clean "Chicken traybake" with the note from spec 5.1; "Sunday chilli" with 17 lines; and a task whose title is `https://example.com/mystery-stew` with an empty note, which the sample reader fails). The debug module seeds them into the sample provider and binds `SampleRecipeReader` as the page reader.

- [ ] **Step 1: Write the failing tests.** `RecipeFilesTest` (a temp folder): `aFileGivesItsTitleAndNote`, `aFileWithNoTitleIsSkipped`, `noFolderIsEmpty`, `anOversizedFileIsSkipped`. `ShoppingConnectionsTest`: `recipeFilesAreAddedOnceOnly` (2 then 0), `aRefusedPinAddsNothing`. `ShoppingSettingsTest`: `theFilesButtonShowsOnlyWithFiles`, `itSaysHowManyWereAdded`. Screenshots `settings_shopping_recipe_files_light` and `_dark`.
- [ ] **Step 2:** Run the four test classes. Expect FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the gate (Global Constraints). Expect PASS.
- [ ] **Step 5:** Commit: `git commit -m "Load starter recipes from the tablet and give the sample house recipes"`.

### Task 12: The starter recipes, the walk-through and the record

No product code. Nothing of the family's is committed.

- [ ] **Step 1: Write the starter notes** in `culvery-notes/recipes/starter/`, one `.txt` per recipe (title line, then the note in spec 5.1's form), from `culvery-notes/recipes/links.txt`: fetch each page (the user allowed it), tidy every name by hand, sort cupboard things below `Cupboard:`. The Guardian link gives two files. The two Gousto files come from the saved answers in `culvery-notes/recipes/gousto/` at 4 portions. If Taming Twins still refuses, write that file with the link only and tell the user. Eleven files.
- [ ] **Step 2: Run the gate.** Expect PASS. Then `./gradlew :app:assembleDebug`.
- [ ] **Step 3: Emulator walk-through** on `culvery-5` with the debug sample household (spec 9): open Recipes; open "Chicken traybake"; untick one to buy and tick one cupboard item; Add; the names are on the list in the recipe's order with the toast; the favourites row is unchanged; open it again and see "On the list"; the mystery stew's line and Try again; "Sunday chilli" at font 1.3; `adb logcat -s Recipes RecipesWeb Culvery AndroidRuntime` shows the listed lines only. Collect faults and ask the user before fixing any. List the cuts from the spec again: no amounts on the list, no adding up across recipes, no editing at the wall, nothing on the Home card, no inventory.
- [ ] **Step 4: Record** the walk-through under "Plan 24 (Recipes): emulator walk-through" in `docs/superpowers/plans/2026-09-23-plan1-followups.md`, with what the reviews left under "From Plan 24". Commit that file only.
- [ ] **Step 5: The tablet, with the user there** (spec 9; ask before anything that changes the tablet's settings): build the release, keep its mapping in `culvery-notes/mappings/`, `adb install -r` (never uninstall), check Culvery came back in front and pinned. Push the starter files to the tablet's `recipes` folder; Settings › Shopping › Add recipes from this tablet; open each; add a new link from a phone; fix one line in a note; type a book recipe; add a recipe's items and see them on the phone; try the Taming Twins link; check the logs. Record it under "Plan 24 (Recipes): on the tablet", and take item 25 off the numbered list only when the user rules it done.
