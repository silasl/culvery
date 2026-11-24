# Culvery Plan 24b: Recipe cards with photos — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The Recipes list shows each recipe as a card with a square photo, its name, serves, how many to buy and its site; the tablet finds and keeps the photos itself.

**Architecture:**
- The page reader (`:provider:shopping-recipes-web`) also returns each recipe's photo address and can fetch a picture's bytes through the same safe fetch.
- `:capability:shopping` keeps one scaled JPEG per recipe in the app's private files and one row per attempt in `shopping.db` (version 3). `RecipeIntake` gains a photo step after its existing take-in.
- `RecipesView` hands the list each row's details and photo file; `RecipesList` draws cards.

**Tech Stack:** Kotlin, Compose, Hilt, Room, coroutines, OkHttp, jsoup, kotlinx.serialization.json, `android.graphics.BitmapFactory`, JUnit4, Robolectric, Roborazzi, MockWebServer. No new library.

**Spec:** `docs/superpowers/specs/2026-11-24-culvery-24b-recipe-photos-design.md`. Read it with this plan, and Plan 24's plan (`2026-11-23-culvery-24-recipes.md`) for the house rules it set; section numbers below are 24b's.

## Global Constraints

- **Test gate:** `./gradlew testDebugUnitTest verifyRoborazziDebug :build-logic:convention:test --continue`. Baselines are recorded with `recordRoborazziDebug` on Windows and committed. A re-record rewrites unrelated baselines: restore each one the task didn't mean to change, file by file, then verify.
- **Git:** commits on `plan-24-recipes` only; plain messages, no Co-Authored-By or any attribution trailer; never a blanket `git checkout -- .` or `git restore .`; no worktrees; no push or merge without the user's say.
- **Deprecated APIs:** none without asking the user first. If the compiler reports a deprecation in code a step touches: STOP and ask.
- **No new library, no new Android permission.**
- **Privacy:** a recipe's name, link, host, photo address and file path never reach a log, an exception message, a fixture's name or a commit. Every type carrying one hides it in `toString`. Tests use invented recipes, hand-made pages and pictures drawn in code; no real site's page or photo is committed.
- **Logging:** tag `Recipes`. New lines exactly: `photos kept 2` (info, once a pass when above 0) and `photo missed (NO_ADDRESS)` (warning; the `PhotoMiss` name). `LogHygieneTest` must pass: add `kept` to `LogHygiene.ALLOWED` with a one-line reason; `why.name` is there already.
- **Copy:** `Serves 6 · 9 to buy`, `9 to buy`, `Serves 6`; the existing `Reading…`, `Couldn’t read`, `Can’t reach`. `CopyScanTest` must pass with no new allow-list entry.
- **Comments:** one line, only where the code can't say it.
- **The Shopping lock:** every write to `shopping.db` holds `ShoppingLock`; no network call and no picture decode holds it.
- **Existing call sites:** a constructor this plan widens gets its callers edited in the same task, not a default that hides the new part.
- **The note rule stands:** the wall never rewrites a note that has an ingredient line (24 §5.1). No task here writes a note.
- **Values:** picture types `image/jpeg`, `image/png`, `image/webp`; at most 4 MB; kept at 320 px on its short side as JPEG quality 85; a miss retried no sooner than 7 days; page reads for photos count in the 10 an hour.

## Rulings made while planning (each is cheap to reverse)

1. **One reader seam.** `RecipePageReader` gains `photo(address)`; no second interface.
2. **An old recipe's photo address comes from the ordinary `read(link)`,** choosing the recipe whose name matches the title by `textKey`, else the first, as take-in does.
3. **The photo row is keyed by recipe id and remembers the link it was tried for;** a row whose link is not the recipe's link now counts as no row.
4. **Files are named by the SHA-256 of the recipe id,** in `filesDir/recipe_photos/`; a sweep deletes any file with no kept row.
5. **Gousto:** `data.entry.media.images` is a list of `{image, width}`; take the narrowest with `width >= 320`, else the widest.
6. **`og:image` belongs to the page:** it is given to a recipe only when its own data has no `image`.
7. **The list decodes a card's file when the card is drawn,** through a composition local so tests supply pictures; no in-memory cache.
8. **A recipe with nothing to buy** shows its Serves line alone, or no details line.

## Review Focus

1. A page whose `image` is not a web address (a `data:` URI, a relative path, an object with no `url`): no fetch is made and the miss is remembered (Task 1 `anImageThatIsNotAnHttpsAddressIsNoPhoto`).
2. A picture that is huge in pixels but small in bytes (a 20,000 px PNG): it is scaled by sampling, never decoded whole, and a failure is a miss, not a crash (Task 3 `aVeryLargePictureIsSampledDown`, `bytesThatAreNotAPictureAreNull`).
3. Shopping stopped or reconnected while a photo is being fetched: nothing is written for the old connection and no file is left behind (Task 4 `aPhotoArrivingAfterShoppingStoppedIsDropped`).
4. A recipe ticked off on a phone: its file goes at the next pass (Task 4 `aRecipeGoneLosesItsFile`).
5. A card whose file was deleted under it, or is half-written: the bowl shows, nothing throws (Task 5 `aMissingFileDrawsTheBowl`).

## File map

Roots: `S` = `capability/shopping/src/main/java/uk/co/siland/culvery/capability/shopping`, `R` = `S/recipes`, `W` = `provider/shopping-recipes-web/src/main/java/uk/co/siland/culvery/provider/shopping_recipes_web`, `FIX` = `capability/shopping/src/testFixtures/java/uk/co/siland/culvery/capability/shopping`. Tests sit at the same path under `src/test`.

| File | Change |
|---|---|
| `R/RecipeContract.kt` | `PageRecipe.photo`; `RecipePageReader.photo` |
| `W/RecipePages.kt`, `W/GoustoReader.kt` | the photo address |
| `W/SafeFetch.kt`, `W/WebRecipeReader.kt` | bytes, a size limit per call, `photo` |
| `R/RecipePhotos.kt` (new) | scaling, the files, `PhotoMiss` |
| `S/db/ShoppingDatabase.kt`, `S/db/Migrations.kt`, `schemas/…/3.json` | `recipe_photo`, version 3 |
| `R/RecipeStore.kt`, `S/ShoppingStore.kt`, `S/ShoppingConnections.kt` | photo rows; cleared with the copy |
| `R/RecipeIntake.kt` | the photo step |
| `R/RecipesView.kt`, `R/RecipeWords.kt` | the row's details and photo |
| `S/ui/RecipesList.kt`, `S/ui/ShoppingDimens.kt` | the cards |
| `core/ui/…/Icons.kt`, `tools/fonts/icons.txt`, the subset font | the bowl |
| `FIX/SampleRecipes.kt`, `app/src/debug/…/di/SampleShoppingModule.kt` | sample photos |

---

### Task 1: The photo address from a page

**Files:** Modify `R/RecipeContract.kt`, `W/RecipePages.kt`, `W/GoustoReader.kt`, `FIX/SampleRecipes.kt`, every test that builds a `PageRecipe`. Test: `RecipePagesTest.kt`, `GoustoReaderTest.kt`. New fixtures under `provider/shopping-recipes-web/src/test/resources/pages/`: `image-string.html`, `image-list.html`, `image-object.html`, `og-only.html`.

**Interfaces — produces:**
```kotlin
data class PageRecipe(val name: String, val serves: String?, val ingredients: List<ReadIngredient>, val photo: String?)
```
`photo` is an absolute `https` address or null. `toString` stays `"PageRecipe"`.

- [ ] **Step 1: Failing tests** in `RecipePagesTest`:
  - `anImageStringIsThePhoto`: `image-string.html` → `photo == "https://example.com/p/a.jpg"`.
  - `theFirstOfAnImageListIsThePhoto`; `anImageObjectsUrlIsThePhoto`.
  - `ogImageIsUsedWhenTheRecipeHasNone`: `og-only.html` (`<meta property="og:image" content="https://example.com/p/og.jpg">`) → that address.
  - `aRecipesOwnImageBeatsOgImage`.
  - `anImageThatIsNotAnHttpsAddressIsNoPhoto`: `data:image/png;base64,AAAA`, `/p/a.jpg`, `http://example.com/a.jpg`, `{"@type":"ImageObject"}` each → `photo == null`.
  - `clean.html`, which has neither → `photo == null`.
  In `GoustoReaderTest`: `theNarrowestImageAtLeast320WideIsThePhoto` (widths 50, 400, 1500 → the 400); `withOnlyNarrowImagesTheWidestIsThePhoto`; `noMediaIsNoPhoto`.
- [ ] **Step 2:** Run `./gradlew :provider:shopping-recipes-web:testDebugUnitTest`; expect compile failure on `photo`.
- [ ] **Step 3:** Add the field; in `RecipePages.kt` add `private fun photoOf(json: JsonObject): String?` (string, first of a list, or an object's `url`; entities unescaped; kept only when `toHttpUrlOrNull()?.scheme == "https"`), and read `og:image` once per page in `recipesIn` as the fallback. In `GoustoReader.kt` apply ruling 5. Pass `photo = null` at every other construction.
- [ ] **Step 4:** Run the module's tests and `:capability:shopping:testDebugUnitTest`; expect PASS.
- [ ] **Step 5:** Commit: `Read a recipe's photo address from its page`.

### Task 2: Fetching a picture safely

**Files:** Modify `W/SafeFetch.kt`, `W/WebRecipeReader.kt`, `R/RecipeContract.kt`, `FIX/SampleRecipes.kt`. Test: `SafeFetchTest.kt`, `WebRecipeReaderTest.kt`.

**Interfaces — produces:**
```kotlin
// RecipeContract.kt
interface RecipePageReader {
    suspend fun read(link: String): PageRead
    /** The picture at [address] as its site sent it; null when it can't be had. Main-safe; throws only cancellation. */
    suspend fun photo(address: String): ByteArray?
}
// SafeFetch.kt
data class Page(val bytes: ByteArray) : Fetched { val text: String; override fun toString() = "Page(${bytes.size} bytes)" }
suspend fun get(link: String, types: Set<String> = rules.types, maxBytes: Long = MAX_BYTES): Fetched
internal val PHOTO_TYPES = setOf("image/jpeg", "image/png", "image/webp")
internal const val PHOTO_MAX_BYTES = 4L * 1024 * 1024
// SampleRecipes.kt
class SampleRecipeReader(val pages: MutableMap<String, PageRead> = mutableMapOf(), val photos: MutableMap<String, ByteArray> = mutableMapOf())
    var photoReads = 0; private set
```

- [ ] **Step 1: Failing tests.** `SafeFetchTest`: `aPictureComesBackAsItsBytes` (a 3-byte `image/png` body → those bytes); `aPictureOverFourMegabytesIsRefused` (`TOO_BIG`); `aPageIsStillCappedAtTwoMegabytes`; `aPictureServedAsHtmlIsRefused` (`TYPE`). `WebRecipeReaderTest`: `photoReturnsTheBytes`; `photoIsNullWhenRefused`; `photoIsNullWhenUnreachable`; `photoOfAPrivateAddressIsNull`.
- [ ] **Step 2:** Run; expect compile failure.
- [ ] **Step 3:** Implement. `WebRecipeReader.photo` is `fetch.get(address, PHOTO_TYPES, PHOTO_MAX_BYTES)` mapped to bytes or null. `SampleRecipeReader.photo` counts and answers from `photos`. `equals` on `Page` is not relied on anywhere; if the compiler warns about an array in a data class, make `Page` a plain class.
- [ ] **Step 4:** Run both modules' tests; expect PASS.
- [ ] **Step 5:** Commit: `Fetch a recipe's picture through the safe fetch`.

### Task 3: Keeping photos on the tablet

**Files:** Create `R/RecipePhotos.kt`. Modify `S/db/ShoppingDatabase.kt`, `S/db/Migrations.kt`, `R/RecipeStore.kt`, `S/ShoppingStore.kt`, `S/ShoppingConnections.kt`, `S/di/ShoppingModule.kt`. Test: `RecipePhotosTest.kt` (new), `RecipeStoreTest.kt`, the module's migration test.

**Interfaces — produces:**
```kotlin
// ShoppingDatabase.kt — table recipe_photo; toString hides link
@Entity(tableName = "recipe_photo")
data class RecipePhotoEntity(@PrimaryKey val id: String, val link: String, val kept: Boolean, val atMillis: Long)
// RecipeDao: photos(): Flow<List<RecipePhotoEntity>>, photosNow(), putPhoto(row), deletePhoto(id), deletePhotos()

// RecipeStore.kt
data class RecipePhoto(val link: String, val kept: Boolean, val atMillis: Long)   // toString hides link
val photos: Flow<Map<String, RecipePhoto>>
suspend fun photosNow(): Map<String, RecipePhoto>
suspend fun putPhoto(id: String, link: String, kept: Boolean, atMillis: Long)

// RecipePhotos.kt
enum class PhotoMiss { NO_ADDRESS, FETCH, DECODE }
const val RECIPE_PHOTO_PX = 320
const val RECIPE_PHOTO_RETRY_MS = 7 * 24 * 60 * 60_000L
/** [bytes] as a JPEG with its short side [RECIPE_PHOTO_PX]; null when they are not a picture. Not main-safe. */
internal fun scalePhoto(bytes: ByteArray): ByteArray?
@Singleton class RecipePhotoFiles @Inject constructor(@ApplicationContext context: Context) {
    internal constructor(dir: File)
    fun file(id: String): File                 // dir/<sha-256 hex of id>.jpg, whether or not it exists
    suspend fun write(id: String, jpeg: ByteArray)   // to a temp file, then renamed; on Dispatchers.IO
    suspend fun sweep(keep: Set<String>)             // deletes every file whose id is not in keep
}
```

- [ ] **Step 1: Failing tests.** `RecipePhotosTest` (Robolectric, pictures drawn with `Bitmap.createBitmap` and compressed in the test): `aWidePictureIsScaledToA320ShortSide` (1600×900 PNG → JPEG decoding to 569×320, ±1); `aSmallPictureIsNotEnlarged` (200×150 stays 200×150); `aVeryLargePictureIsSampledDown` (8000×8000 → 320×320, and `BitmapFactory.Options.inSampleSize` used was ≥ 8: assert through a seam the implementer chooses, or drop to asserting the result if Robolectric can't show it); `bytesThatAreNotAPictureAreNull`; `emptyBytesAreNull`; `writeThenFileHoldsTheBytes`; `sweepDeletesFilesNotKept`; `sweepLeavesKeptFiles`; `twoIdsThatDifferOnlyByCaseGetTwoFiles`. `RecipeStoreTest`: `aPhotoRowIsReadBack`; `saveReadDropsThePhotoRowOfARecipeGone`; `stopDeletesThePhotoRows` (through `ShoppingStore.stop()`). Migration: `migrates2To3` with Room's `MigrationTestHelper` as `1 → 2` is tested.
- [ ] **Step 2:** Run `./gradlew :capability:shopping:testDebugUnitTest`; expect FAIL.
- [ ] **Step 3:** Implement. Database `version = 3`; `SHOPPING_MIGRATION_2_3` creates `recipe_photo` with SQL copied from the generated `3.json`; add it to `ALL_MIGRATIONS`. `RecipeStore.saveRead` also deletes photo rows whose id is not in the read. `ShoppingStore.clearReadAndQueue` calls `recipeDao.deletePhotos()`. `ShoppingConnections` takes `RecipePhotoFiles` and calls `sweep(emptySet())` after each `store.stop()` and after a reconnect replaces the read (find both by the calls at `ShoppingConnections.kt:152` and `:173`); edit its callers (`ShoppingConnectionsRig.kt`, `ui/ShoppingSettingsTest.kt`, `app/src/test/.../ShellScreenshotTest.kt`).
- [ ] **Step 4:** Run the module's tests and `:app:testDebugUnitTest`; expect PASS. Commit `schemas/…/3.json`.
- [ ] **Step 5:** Commit: `Keep a recipe's photo on the tablet`.

### Task 4: The photo step in the recipes pass

**Files:** Modify `R/RecipeIntake.kt`, `build-logic/convention/src/test/kotlin/LogHygieneTest.kt`, `RecipeIntake`'s callers in tests. Test: `RecipeIntakeTest.kt`.

**Interfaces — consumes** Tasks 1–3. **Produces:** `RecipeIntake`'s constructor gains `private val photoFiles: RecipePhotoFiles`.

Behaviour, in `pass`, after `takeIn` returns normally:
1. `photoFiles.sweep(ids of rows with kept == true)`.
2. For each recipe of the pass as it now stands, in list order, that has a link and at least one ingredient, and whose photo row is absent, is for another link, or has `kept == false` and `atMillis` more than `RECIPE_PHOTO_RETRY_MS` ago: stop if `!mayRead()`; count the read in `readTimes`; ask the readers in order for `read(link)`; take the chosen recipe's `photo` (ruling 2); then save as below. The recipe is **not** added to `reading`.
3. In `takeOne`, after `keep(...)` succeeds for the task and for each added recipe, save that recipe's `photo` with no second page read.
4. Saving: null address → miss `NO_ADDRESS`; first reader's non-null `photo(address)` else miss `FETCH`; `scalePhoto` on `Dispatchers.Default` else miss `DECODE`; then, **if `holds(connectionId)`**, `photoFiles.write` and, under `guarded`, `putPhoto(id, link, kept = true, now)`. A miss writes `putPhoto(..., kept = false, now)` under `guarded` and logs `photo missed (<name>)`.
5. Log `photos kept $kept` once when `kept > 0`.

- [ ] **Step 1: Failing tests** (pictures: a 4×4 PNG drawn in the test, put in `reader.photos`):
  - `aNewRecipesPhotoNeedsOnePageRead`: link-only task, page with `photo`; after the pass `reader.reads == 1`, `reader.photoReads == 1`, the row is kept and `photoFiles.file(id)` exists.
  - `anOldRecipesPhotoNeedsOneMorePageReadAndLeavesItsNote`: task with ingredients; note and `changedAt` at the provider unchanged; `reads == 1`; file exists.
  - `aRecipeWithNoLinkIsNotAskedFor`; `aRecipeWithItsPhotoIsNotAskedAgain` (second pass: `reads` unchanged).
  - `aPageWithNoPhotoIsAMissNotRetriedInsideAWeek` (clock + 6 days: no read; + 8 days: read); log holds `photo missed (NO_ADDRESS)`.
  - `aPictureThatWontFetchIsAMiss` (`FETCH`); `bytesThatAreNotAPictureAreAMiss` (`DECODE`).
  - `aChangedLinkFetchesANewPhoto`.
  - `photoReadsCountInTheTenAnHour`: 12 old recipes → 10 page reads this pass, 2 after an hour.
  - `waitingRecipesAreReadBeforePhotos`: 10 link-only tasks and 3 old ones → all 10 reads go to the waiting ones.
  - `aRecipeGoneLosesItsFile`.
  - `aPhotoArrivingAfterShoppingStoppedIsDropped`: `reader.onRead` stops Shopping; no row, no file.
  - `anOldRecipeIsNotShownAsReading`: `intake.reading` never holds its id.
  - `noLogLineCarriesAName`: the pass's `Recipes` lines are exactly `photos kept 1` plus the existing ones.
- [ ] **Step 2:** Run `./gradlew :capability:shopping:testDebugUnitTest --tests "*RecipeIntakeTest"`; expect FAIL.
- [ ] **Step 3:** Implement as above; add `kept` to `LogHygiene.ALLOWED`.
- [ ] **Step 4:** Run the module's tests, `:app:testDebugUnitTest` and `:build-logic:convention:test`; expect PASS.
- [ ] **Step 5:** Commit: `Find and keep each recipe's photo in the recipes pass`.

### Task 5: The cards

**Files:** Modify `R/RecipesView.kt`, `R/RecipeWords.kt`, `S/ui/RecipesList.kt`, `S/ui/ShoppingDimens.kt`, `core/ui/…/Icons.kt`, `tools/fonts/icons.txt`, `core/ui/src/main/res/font/material_symbols_rounded.ttf`. Test: `RecipesViewTest.kt`, `RecipeWordsTest.kt`, `ui/RecipesTest.kt`, `ui/RecipesScreenshotTest.kt`.

**Interfaces — produces:**
```kotlin
// RecipesView.kt — toString still shows only id and status
data class RecipeRow(val id: String, val title: String, val status: RecipeStatus, val serves: String?, val toBuy: Int, val site: String?, val photo: File?)
// RecipeWords.kt
fun recipeDetails(serves: String?, toBuy: Int): String?   // "Serves 6 · 9 to buy", "9 to buy", "Serves 6", null
// RecipesList.kt
fun interface RecipePhotoSource { suspend fun load(file: File): ImageBitmap? }
val LocalRecipePhotoSource = staticCompositionLocalOf<RecipePhotoSource> { /* decodes the file on Dispatchers.IO; null on any failure */ }
// Icons.kt
const val SOUP_KITCHEN = "soup_kitchen"
// ShoppingDimens.kt
val recipeCardHeight = 108.dp; val recipeCardGap = 12.dp; val recipeCardRadius = 19.dp
val recipeName = 17.sp; val recipeWordsPaddingH = 16.dp; val recipeBowl = 34.dp
```
`RecipeRow.photo` is `photoFiles.file(id)` only when the row is kept for the recipe's link now, else null; `serves` is the note's Serves line; `toBuy` counts the note's to-buy lines; `site` is `siteOf(link)`.

The card (spec 3; the mockup's option B): `surf`, the hairline `border`, radius `recipeCardRadius`, at least `recipeCardHeight` high; a square photo at the left edge the card's height, `ContentScale.Crop`; without a picture a `surf2` square with `HhIcon(Icons.SOUP_KITCHEN, recipeBowl, c.mute)`. Words centred vertically: name `HhType.body` at `recipeName`, weight 600, two lines, ellipsis; then the details line `HhType.secondary` in `mute`, or the state in its place (`Reading…` in `mute`; the warning mark and `Couldn’t read` / `Can’t reach` in `danger`); then the site `HhType.label` weight 400 in `mute`, one line. Three columns, down then across, as now; the outer `surf` card around the list goes, the cards sit on `bg`. Test tags stay `recipe_row_$index`; add `recipe_photo_$index`. Semantics: one merged node reading name, then details or state.

- [ ] **Step 1: Failing tests.** `RecipeWordsTest`: the four `recipeDetails` cases, and `1 to buy`. `RecipesViewTest`: `aRowCarriesItsDetails`; `aRowsPhotoIsItsFileOnlyWhenKept`; `aRowWhoseLinkChangedHasNoPhoto`; `aTypedRecipeHasNoSite`. `RecipesTest`: `aCardOpensItsRecipe`; `aMissingFileDrawsTheBowl`; `talkBackReadsNameThenDetails`; `anUnreadableCardReadsCouldntRead`. `RecipesScreenshotTest`, light and dark: `cards` (with photo, bowl, typed, reading, unreadable, a two-line name, a name too long for two lines), `cardsAtFont13`, `oneCard`, `listDeleted`, `empty`; pictures come from a test `RecipePhotoSource` that paints flat colours.
- [ ] **Step 2:** Run; expect FAIL.
- [ ] **Step 3:** Add the icon the house way: `Icons.kt`, `tools/fonts/icons.txt`, run `tools/fonts/subset.py` per `tools/fonts/README.md`, commit the font; `IconFontTest` must pass. If `soup_kitchen` is not in the full font, STOP and ask which glyph to use.
- [ ] **Step 4:** Implement the view, the words and the cards.
- [ ] **Step 5:** Run `:capability:shopping:testDebugUnitTest :core:ui:testDebugUnitTest`; record the new baselines, restore unrelated ones, run the whole gate; expect PASS. Look at each new baseline: nothing cut off at font 1.3.
- [ ] **Step 6:** Commit: `Show each recipe as a card with its photo`.

### Task 6: The sample household, the walk-throughs and the record

**Files:** Modify `FIX/SampleRecipes.kt`, `app/src/debug/java/uk/co/siland/culvery/di/SampleShoppingModule.kt`, `docs/superpowers/plans/2026-09-23-plan1-followups.md`, the Recipes spec (`2026-11-23-…-24-recipes-design.md` §5.6: one line pointing at 24b).

- [ ] **Step 1:** `sampleHouseholdPages()` also answers `https://example.com/chicken-traybake` with a `PageRecipe` named "Chicken traybake" whose `photo` is `https://example.com/photos/chicken-traybake.jpg`. `SampleShoppingModule` builds the reader with `photos` holding one picture for that address, drawn in code (a 640×480 gradient compressed to JPEG; debug only, no binary committed). Test in the fixtures' test: `theSampleTraybakeHasAPhotoAddress`.
- [ ] **Step 2:** Run the whole gate; expect PASS. Commit: `Give the sample household a recipe photo`.
- [ ] **Step 3: Emulator** (`culvery-5`, debug build, sample household): Recipes shows three cards, the traybake with its picture, the chilli and the unreadable one with the bowl; open the traybake; font 1.3; restart the app and see the picture at once; the log holds `photos kept 1` and no name.
- [ ] **Step 4: The tablet, with the user there:** build the release, keep its mapping in `culvery-notes/mappings/`, `adb install -r` (never uninstall), check Culvery came back in front and pinned. With the Shopping tab open, the ten fill in over an hour or two and no note changes at Google; add a new link from a phone and see its card arrive with its photo; restart the app and see the photos at once; read the log for `photo missed` lines and for any name.
- [ ] **Step 5:** Record both under "Plan 24b (Recipe photos)" in the follow-ups, with which sites gave no photo. Commit: `Record Plan 24b's walk-throughs`.
