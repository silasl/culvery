# Culvery Plan 26: the Reolink doorbell — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A press on the Reolink battery doorbell, heard through Home Assistant, raises the ring card, chimes and is kept in the Door tab with its picture, as a Ring press does today; movement is kept with its picture; Ring is left out of the app.

**Architecture:**
- `capability/door`: `DoorProvider` supplies its own connect steps and status line; the Door feature stops knowing about apps and notification access. Ring's provider is moved to the new contract with its behaviour unchanged.
- `core/homeassistant`: one new call (a camera entity's picture) and "always-followed" entities: the one socket stays open in the dark for them, and every message about them is handed over in order, none dropped.
- `provider/door-reolink` (new): finds the doorbell in the registry, turns the socket's messages into rings and movement, fetches the picture, and reports steps and status. The app depends on it in place of `provider/door-ring`.

**Tech Stack:** Kotlin, Compose, Hilt, coroutines Flow, OkHttp, JUnit4, Robolectric, Roborazzi. No new library, no new permission.

**Spec:** `docs/superpowers/specs/2026-11-26-culvery-26-reolink-doorbell-design.md`. Read it with this plan; where they differ the spec wins.

## Global Constraints

- **Test gate:** `./gradlew testDebugUnitTest verifyRoborazziDebug :build-logic:convention:test :app:assembleDebug --continue`. If it fails with "Failed to delete": `./gradlew --stop`, then run it again. Baselines are recorded with `recordRoborazziDebug` on Windows and committed. A re-record rewrites unrelated baselines: restore each one the task didn't mean to change, file by file, then verify.
- **Git:** commits on `plan-26-reolink-doorbell` only; plain messages, no Co-Authored-By or any attribution trailer; never a blanket `git checkout -- .` or `git restore .`; no worktrees; no push or merge without the user's say.
- **Deprecated APIs:** none without asking the user first. If the compiler reports a deprecation in code a step touches: STOP and ask.
- **No new library, no new Android permission, no service.**
- **Privacy:** an entity id, a friendly name, the Home Assistant address, the token and a picture's bytes never reach a log, an exception message or the debug capture. Every new type carrying one hides it in `toString`. Log lines carry counts, call labels and class names; `LogHygieneTest` passes with no new allow-list entry.
- **Copy, exactly** (curly apostrophes and quotes as written; `CopyScanTest` passes with no new allow-list entry):
  - `Home Assistant linked` / `Link it in Settings › Home Assistant.`
  - `Doorbell found in Home Assistant` / `Add the Reolink doorbell to Home Assistant with its Reolink integration.`
  - `Culvery can’t find a Reolink doorbell in Home Assistant. Add it there, then check Settings › Door.`
  - `Home Assistant can’t reach the doorbell. Check its battery and its Wi-Fi.`
  - `The doorbell’s battery is at 12%. Charge it.` (the number is the reading, shown at 15 or less)
  - `Rings show without a picture. Turn on the doorbell’s ‘Snapshots fluent’ camera in Home Assistant.`
  - Clear history's question ends `{service} keeps its own copies.`
  - The provider's display name is `Reolink`.
- **Ring's behaviour, words, tests and baselines do not change** except where a test names an API this plan removes; such a test is rewritten to assert the same behaviour through the new API.
- **Comments:** one line, only where the code can't say it.
- **Existing call sites:** a constructor, interface or data class this plan widens gets its callers and fakes edited in the same task, not a default that hides the new part.
- **Stored data:** `door.db` and the `door_settings` file are not reshaped; no key is renamed or removed.
- **Nothing wakes the doorbell on a timer or because a screen is open:** a picture is requested only for a ring or movement event; no entity of the doorbell's is read by REST on a schedule.
- **Home Assistant's ban rule holds:** after a refused token nothing but Check is sent (`HomeAssistant.calling` already enforces it); no new loop may retry without the house backoff (`retryWithBackoff` / `polling` in `core/plugin/FlowRetry.kt`).

## Rulings made while planning (each is cheap to reverse)

1. **The provider's `status` is the whole status line,** a step come undone included, in the provider's own order (Ring: access before app, though the page lists app first). The Door feature adds only the unrecognised-run line.
2. **Ring's app and notification words move to `provider/door-ring`** (`appStep`, `ACCESS_STEP`, `ACCESS_STEP_LINE`, `OPEN_NOTIFICATION_ACCESS`, `NOTIFICATION_ACCESS_MISSING`, `accessOff`, `appMissing`, `checkNotifications`, `CAPTURE_LINE`). `cantFullyRead`, `NOTICE_FROM_RING` and the unrecognised-run rule stay in the Door feature, applied only when the provider `readsNotifications`.
3. **A socket of its own for the listened ids** (changed after Task 2's review: one shared socket reopened on every lit change and every screen opening, and a millisecond press landing in the reopen was lost). The listening socket is open whenever a link is saved, the token isn't refused and there are listened ids, whatever the screen shows, and reopens only when those ids or the link change. The watched socket is as it was before this plan: lit only, watched ids only, and `liveSince` is its alone.
4. **Each socket message is handed over whole** (`Heard`: the followed entities as that message left them). The provider compares consecutive messages; `HomeAssistant.entities` is never used to detect a press.
5. **Notice keys:** `reolink.ring` and `reolink.motion`; `whenMillis` is the event's own time, so the picture's re-post merges into its event (`DoorStore.sameNotice`).
6. **Matching, to be confirmed on the tablet (Task 5):** platform `reolink`; the press is the `binary_sensor` with translation key `visitor`; person is the same device's `binary_sensor` with key `person`; motion is the same device's `binary_sensor` with no translation key whose `device_class` is `motion`; the picture is the same device's `camera` with key `snapshots_sub`, else `snapshots_main`; the battery is the same device's `sensor` whose `device_class` is `battery`. `device_class` comes from the entity's state, the rest from the registry. All of it lives in one pure function so Task 5 can correct it from the real rows.
7. **The registry is read** when a link is first seen, each time the listening socket opens (`Heard.opened`), and on `refresh()`. A read that fails is retried with the house backoff until one succeeds; a read that succeeds keeps its answer through later failures.
8. **The debug sample** is a debug-only broadcast receiver in `provider/door-reolink` (`src/debug`), and in debug with no Home Assistant link both steps count as done so the emulator shows the tab. Release has neither; a source test asserts it, as `FakeRingsSourceTest` does.

## Review Focus

1. **A press that is `on` for milliseconds:** `on` and `off` arrive as two socket messages back to back; the ring must be recorded even when the collector is slow. (Task 2: nothing dropped under a slow collector. Task 3: one ring from `off, on, off`.)
2. **A press with the screen dark:** the socket is open with only the doorbell's ids, and reopens with the union on waking without recording anything. (Task 2 and Task 3 tests.)
3. **Home Assistant restarts:** the socket drops and reopens; the full read on reopening shows `off` and records nothing; one showing `on` records once; the status line shows and clears. (Task 3 and Task 4 tests.)
4. **The picture is late, wrong or missing:** it arrives after the card closed; it is 5 MB; it is `text/html`; the first try times out and the second succeeds; both fail. The ring is kept in every case. (Task 3 tests.)
5. **A refused token:** no picture request, no registry retry and no socket until a Check succeeds. (Task 2 and Task 3 tests.)

---

### Task 1: Each doorbell supplies its own steps

**Files:**
- Modify: `capability/door/src/main/java/uk/co/siland/culvery/capability/door/DoorContract.kt`, `DoorHealth.kt`, `DoorCapability.kt`, `DoorWords.kt`, `ui/DoorSettingsPage.kt`, and whatever shows Clear history's question
- Modify: `provider/door-ring/src/main/java/uk/co/siland/culvery/provider/door_ring/RingProvider.kt`; create `RingWords.kt` there
- Test: `capability/door/src/test/…/DoorHealthTest.kt`, `DoorWordsTest.kt`, `ui/DoorSettingsPageTest.kt`, `ui/DoorSettingsScreenshotTest.kt`, the fake provider in the door tests; `provider/door-ring/src/test/…/RingProviderTest.kt`; new `RingWordsTest.kt`

**Interfaces:**
- Produces, in `DoorContract.kt`:
  ```kotlin
  /** One connect step in Settings › Door. */
  data class DoorStep(
      val title: String,
      val line: String?,
      val done: Boolean,
      /** Android screens a tap opens, best first; empty for a step that isn't tappable. */
      val opens: List<Intent> = emptyList(),
      /** The tap's spoken label, and the toast when none of [opens] can be shown. */
      val opensLabel: String? = null,
      val cantOpen: String? = null,
  )

  interface DoorProvider {
      val descriptor: ProviderDescriptor
      /** The connect steps as last checked; null until the first check. Door connects once every one is done. */
      val steps: StateFlow<List<DoorStep>?>
      /** What is wrong, a step come undone included, most pressing first; null when nothing is. Shown once connected. */
      val status: Flow<String?>
      /** A line for Settings › Door alone; null when there is none. */
      val settingsNote: Flow<String?>
      /** Read from an app's notifications: Settings offers the notification check, and the unrecognised-run rule applies. */
      val readsNotifications: Boolean
      /** The notification check's title and line; used only when [readsNotifications]. */
      val checkTitle: String
      val checkLine: String
      /** Check the steps again, off the main thread. */
      fun refresh()
  }
  ```
- `DoorHealth`: calls `provider.refresh()` where it called `check()` (start, each return to the front, each bind or unbind, `refresh()`); connects when `steps` is non-null and all done and not yet connected; `status` is, once connected, the provider's `status`, else `cantFullyRead(service)` when `readsNotifications` and the run is 3 or more. `DoorHealth.Checks` goes.
- Ring's steps stay in page order, app then access; Ring's `status` says access off before app missing, as today.
- `DoorSettingsUi`: `appInstalled`, `accessAllowed`, `hint` go; it gains `steps: List<DoorStep>`, `note: String?`, `check: DoorCheck?` (title, line, on) where null hides the switch. `DoorSettingsActions.onAllowAccess` becomes `onStep: (DoorStep) -> Unit`. Step rows keep the tags `door_step_0`, `door_step_1` (was `door_step_app`, `door_step_access`; update the tests) and `…_done`.
- `clearQuestion(n: Int, service: String)`.

- [ ] **Step 1: Rewrite the door tests' fake provider and `DoorHealthTest` to the new contract.** Keep every existing case's meaning. Add: `aProviderWithNoStepsYetConnectsNothing` (steps null), `theProvidersStatusIsTheStatusOnceConnected`, `theProvidersStatusIsNotSaidBeforeConnecting`, `theUnrecognisedRuleIsOnlyForAProviderThatReadsNotifications` (run of 3, `readsNotifications = false`, status null).
- [ ] **Step 2: Run them; they fail to compile.** `./gradlew :capability:door:testDebugUnitTest`
- [ ] **Step 3: Change the contract, `DoorHealth`, `DoorCapability` and the settings page.** The page draws `ui.steps` in order; a step with `opens` is tappable and opens them through the navigator with `cantOpen`; `ui.note` is a muted line under the steps (tag `door_note`); the check switch only when `ui.check != null`.
- [ ] **Step 4: Move Ring to the contract.** `RingProvider` keeps `appInstalled()`/`accessAllowed()` as private checks, publishes its two steps, `readsNotifications = true`, and owns its words in `RingWords.kt` (ruling 2). `RingProviderTest` asserts the two steps' titles, lines and `done`, and the `status` line, for each of the four states, and that the access step opens the two Android screens in the old order.
- [ ] **Step 5: Words.** `DoorWordsTest`: `clearQuestion(1, "Reolink")` ends `Reolink keeps its own copies.`; the moved words' tests move to `RingWordsTest` with the same strings.
- [ ] **Step 6: Screens.** In `DoorSettingsScreenshotTest` the existing cases build the same page from Ring's steps: **their baselines must not change.** Add `settings_door_reolink_dark`, `settings_door_reolink_light`, `settings_door_reolink_font13_dark` (two steps done, not tappable, no check switch, last heard "Last heard from Reolink: Thursday 09:58"), and `settings_door_reolink_undone_dark` (second step not done, status line 2 of the copy list, the note line), each scrolled to the end. Record only these.
- [ ] **Step 7: `DoorSettingsPageTest`:** a step without `opens` has no click action; a step with them calls `onStep`; no `door_capture` node when `check` is null; the note shows.
- [ ] **Step 8: Run the test gate.** All green, no existing baseline changed (`git status` shows only the four new PNGs under `screenshots/`).
- [ ] **Step 9: Commit.** `git commit -m "Let each doorbell supply its own connect steps"`

---

### Task 2: Home Assistant: a picture, and entities followed in the dark

**Files:**
- Modify: `core/homeassistant/src/main/java/uk/co/siland/culvery/core/homeassistant/HomeAssistantClient.kt`, `HomeAssistant.kt`, `HaCall.kt`
- Modify: `core/homeassistant/src/testFixtures/…/FakeHomeAssistantApi.kt`
- Test: `HomeAssistantClientTest.kt`, `HomeAssistantTest.kt`, `HomeAssistantSocketTest.kt`, `HaCaptureTest.kt` (testDebug)

**Interfaces:**
- Produces, in `HomeAssistantClient.kt`:
  ```kotlin
  /** A picture may be this long (26 §5.4). */
  const val MAX_PICTURE_BYTES = 4_000_000L

  // on HomeAssistantApi:
  /**
   * `GET /api/camera_proxy/<entityId>`, waiting up to [timeoutMs]. The bytes of a JPEG or PNG; null on 404, on any other
   * content type and on a longer body. Never captured.
   */
  suspend fun picture(link: HomeAssistantLink, entityId: String, timeoutMs: Long): ByteArray?
  ```
  `HaCall.PICTURE("picture")`. The call uses the link's pinned or unpinned client with its call, read and write timeouts set to `timeoutMs` (`newBuilder()` on the existing client, so the pool and trust are shared). The type is read from the `Content-Type` header (`image/jpeg`, `image/png`).
- Produces, in `HomeAssistant.kt`:
  ```kotlin
  /** One socket message about the always-followed entities: each as the message left it, a missing one null. [opened] marks the full read as a socket opens. */
  class Heard(val states: Map<String, EntityState?>, val opened: Boolean) // toString: sizes only

  /**
   * Follows [ids] whatever the screen shows, and gives every socket message about them, in order, none dropped however
   * slow the collector. For one collector; collecting again replaces the ids.
   */
  fun listen(ids: Flow<Set<String>>): Flow<Heard>

  /** A camera entity's picture now; null when Home Assistant has none to give. */
  suspend fun picture(entityId: String, timeoutMs: Long): ByteArray?
  ```
- Two sockets (ruling 3). The watched socket is unchanged: lit, watched ids, `liveSince`. The listening socket follows the listened ids while a link is saved and the token isn't refused; it reopens with the house backoff, records a link problem as the watched socket does and clears it when a message arrives. `HaCapture.keep` is watched ∪ listened, so a debug capture shows the doorbell's messages.
- `listen` delivers through an unbounded channel fed from the socket's collector; `Heard.states` is the message's map restricted to the always ids. A message with none of them present still delivers (they are then null).
- `FakeHomeAssistantApi`: `pictures: MutableMap<String, ByteArray?>`, `pictureProblem: HaProblem?`, each call recorded as `"picture <id>"`.

- [ ] **Step 1: Client tests** (`HomeAssistantClientTest`, with its MockWebServer): `aPictureComesBackAsItsBytes` (JPEG header, 3 bytes); `aPngIsAPicture`; `htmlIsNoPicture`; `aPictureOverFourMegabytesIsNoPicture`; `aMissingCameraIsNoPicture` (404); `aPictureCarriesTheToken`; `aRefusedTokenOnAPictureIsTokenRefused` (401); `aSlowPictureWaitsItsOwnTimeout` (server delays 6 s, `timeoutMs = 10_000`, succeeds; the 5 s command timeout must not cut it); `aPictureGoesThroughThePinnedClient`.
- [ ] **Step 2: Capture test** (`HaCaptureTest`): a picture call logs nothing to `HaCapture`.
- [ ] **Step 3: `HomeAssistantTest`:** `theSocketStaysOpenInTheDarkForListenedIds` (lit false, `listen(flowOf(setOf("binary_sensor.v")))` collected: `api.follows` is `[{binary_sensor.v}]`); `lightingTheScreenLeavesTheListeningSocketOpen` (a watcher present, lit false → true → false: the listening follow is opened once and never cancelled); `aScreenOpeningLeavesTheListeningSocketOpen`; `liveSinceIsTheWatchedSocketsAlone` (dark, listening live: `liveSince` null); `darkWithNothingListenedOpensNoSocket`; `everyMessageIsHeardInOrderBySlowCollector` (emit `on` then `off` for the id with no yield between, collector delays 100 ms per item: it receives two `Heard`, `on` then `off`); `theFirstMessageAfterOpeningIsMarkedOpened` (and again after `dropSocket`); `aRefusedTokenClosesTheListenedSocketUntilACheck`; `aPictureIsRefusedLocallyAfterARefusedToken` (no `picture` call recorded); `aFailedPictureWhileTheSocketIsLiveIsNotTheLinksProblem`; `stoppingListeningClosesTheDarkSocket`.
- [ ] **Step 4: Run; they fail.** `./gradlew :core:homeassistant:testDebugUnitTest`
- [ ] **Step 5: Implement** `picture` in the client and the fake, `Heard`, `listen` and `picture` in `HomeAssistant`.
- [ ] **Step 6: Run the test gate.** Green; the plugs', hoover's and heating's tests unchanged.
- [ ] **Step 7: Commit.** `git commit -m "Fetch a camera picture from Home Assistant and follow chosen entities in the dark"`

---

### Task 3: The Reolink doorbell reader

**Files:**
- Create: `provider/door-reolink/build.gradle.kts` (as `provider/plugs-homeassistant`'s, depending on `:capability:door`, `:core:homeassistant`, `:core:plugin`; test fixtures of `:core:homeassistant` and `:core:plugin`), `src/main/AndroidManifest.xml` (empty manifest)
- Create: `provider/door-reolink/src/main/java/uk/co/siland/culvery/provider/door_reolink/ReolinkDoorbell.kt` (finding), `ReolinkEvents.kt` (counting), `ReolinkListener.kt` (the running part)
- Modify: `settings.gradle.kts` (`include(":provider:door-reolink")`), `build-logic/convention/src/test/kotlin/ModuleBoundariesTest.kt`
- Test: `provider/door-reolink/src/test/…/ReolinkDoorbellTest.kt`, `ReolinkEventsTest.kt`, `ReolinkListenerTest.kt`, `src/test/resources/robolectric.properties` (copy the plugs provider's)

**Interfaces:**
- Consumes: `HomeAssistant.listen`, `.picture`, `.registry()`, `.states()`, `.link` (Task 2); `DoorEventSink`, `DoorNotice`, `DoorKind`, `BitmapSnapshot` (existing).
- Produces:
  ```kotlin
  /** The doorbell's entities in Home Assistant; toString says which are present, never an id. */
  internal data class ReolinkDoorbell(val visitor: String, val motion: String?, val person: String?, val camera: String?, val battery: String?) {
      /** What the socket follows for it. */
      val followed: Set<String>
  }

  /** The first Reolink doorbell by its visitor's id, or null; [classes] gives each entity's `device_class` (ruling 6). */
  internal fun findDoorbell(entries: List<RegistryEntry>, classes: Map<String, String>): ReolinkDoorbell?

  /** How many Reolink doorbells [entries] hold, for the log. */
  internal fun doorbellCount(entries: List<RegistryEntry>): Int

  internal enum class ReolinkEvent { RING, MOTION }

  /** Turns consecutive socket messages into events (26 §5.3). Not thread-safe: one collector. */
  internal class ReolinkEvents {
      fun heard(doorbell: ReolinkDoorbell, heard: Heard): List<ReolinkEvent>
  }

  /** How long one picture request waits, and when the listener stops trying (26 §5.4). */
  const val PICTURE_WAIT_MS = 30_000L
  const val PICTURE_GIVE_UP_MS = 60_000L

  @Singleton
  class ReolinkListener : Startable {
      /** The doorbell as last found; null before a read succeeds or when Home Assistant has none. */
      val doorbell: StateFlow<ReolinkDoorbell?>
      /** True once a registry read has succeeded, whatever it found. */
      val looked: StateFlow<Boolean>
      /** The doorbell's entities as the listening socket last reported them; empty before it has. Not for detecting a press. */
      val latest: StateFlow<Map<String, EntityState?>>
      /** Read the registry again now. */
      fun refresh()
  }
  ```
- `ReolinkEvents` rules: a ring when Visitor is `on` and the last message had it not `on`; movement when Motion or Person is `on` and neither was in the last message. On a message with `opened`, an entity still `on` from before the socket dropped (it was `on` in the last message seen) records nothing. The first message ever seen records what is `on`. `unavailable`, null and anything else count as not `on`.
- `ReolinkListener`: on each event, `sink.heard(now)` and `sink.post(DoorNotice(key, now, kind, device = "", whenMillis = now))`, then in its own coroutine fetches the picture (only when `doorbell.camera != null`), decodes it bounded (no bitmap larger than twice `MAX_SNAPSHOT_PX` on its long side is held), and posts the same notice again with `snapshot = BitmapSnapshot(bitmap)`. A failed or null first try is tried once more; nothing is requested once `PICTURE_GIVE_UP_MS` have passed since the event. Each outcome is one log line (`picture: fetched`, `picture: none`, `picture: failed (ClassName)`).

- [ ] **Step 1: `ModuleBoundariesTest`:** add `allowed(":provider:door-reolink", ":capability:door")`, `allowed(":provider:door-reolink", ":core:homeassistant")`, `banned(":capability:door", ":provider:door-reolink")`, `banned(":capability:door", ":core:homeassistant")`, `banned(":provider:door-reolink", ":provider:door-ring")`, `banned(":core:homeassistant", ":capability:door")`. (`:app` is allowed in Task 4.)
- [ ] **Step 2: `ReolinkDoorbellTest`.** Fixture: the household's shape (entries for `binary_sensor.reolink_video_doorbell_visitor` tk `visitor`, `…_person` tk `person`, `…_pet` tk `pet`, `…_motion` no tk, `…_sleep_status` tk `sleep`, `camera.reolink_video_doorbell_snapshots_fluent` tk `snapshots_sub`, `sensor.reolink_video_doorbell_battery` no tk, a `switch` with category `config`, all platform `reolink`, one device id; plus a `tplink` switch), classes `motion` for motion, person and pet and `battery` for the battery. Cases: `theHouseholdsDoorbellIsFoundWhole`; `noReolinkIsNoDoorbell`; `aReolinkCameraWithNoVisitorIsNoDoorbell`; `twoDoorbellsGiveTheFirstByIdAndCountTwo`; `noSnapshotsCameraIsNoCamera` (a `camera` with tk `sub` only); `snapshotsClearIsUsedWhenFluentIsMissing`; `anotherDevicesEntitiesAreNotTaken`; `petIsNotMotion`; `toStringNamesNoEntity`.
- [ ] **Step 3: `ReolinkEventsTest`.** `offOnOffIsOneRing`; `onThenOnIsOneRing`; `twoPressesAreTwoRings`; `unavailableToOnIsARing`; `aReopenShowingOffRecordsNothing`; `aReopenStillOnFromBeforeRecordsNothing`; `theFirstMessageShowingOnIsARing`; `personJoiningMotionIsOneMovement`; `movementAgainAfterBothAreOffIsASecond`; `aRingDuringMovementIsItsOwnEvent`; `aBatteryChangeAloneRecordsNothing`.
- [ ] **Step 4: `ReolinkListenerTest`** (with `FakeHomeAssistantApi`, a real `HomeAssistant`, a recording `DoorEventSink`, a test clock). `aPressPostsARingAtOnceThenItsPicture` (two posts, same key and `whenMillis`, the second with a snapshot); `aPressInTheDarkIsHeard` (lit false); `movementPostsMotionWithAPicture`; `aPictureOfTheWrongTypeLeavesTheRingAlone` (one post); `aFirstFailureIsTriedOnceMore`; `twoFailuresStop` (two `picture` calls, one post); `nothingIsAskedAfterAMinute` (first try returns after 61 s of virtual time: no second call); `noCameraAsksForNoPicture`; `noEventAsksForNoPicture` (socket messages with everything `off`: no `picture` call, no `state` or `states` call beyond the finding read); `theRegistryIsReadAgainWhenTheSocketOpens`; `aFailedRegistryReadIsRetriedWithBackoff`; `aLaterFailedReadKeepsTheDoorbell`; `aRefusedTokenStopsEverything` (no `registry`, `picture` or follow after it); `unlinkingForgetsTheDoorbell`; `lastHeardIsToldForEachEvent`; `latestHoldsWhatTheSocketLastSaid`.
- [ ] **Step 5: Run; they fail.** `./gradlew :provider:door-reolink:testDebugUnitTest :build-logic:convention:test`
- [ ] **Step 6: Implement** the three files. `ReolinkListener.start()` launches: the finding loop (ruling 7), and `ha.listen(doorbell.map { it?.followed.orEmpty() })` collected into `ReolinkEvents` then the sink.
- [ ] **Step 7: Run the test gate.** Green.
- [ ] **Step 8: Commit.** `git commit -m "Read rings, movement and pictures from a Reolink doorbell in Home Assistant"`

---

### Task 4: The Reolink provider, the debug sample, and the app's switch

**Files:**
- Create: `provider/door-reolink/src/main/java/…/door_reolink/ReolinkProvider.kt`, `ReolinkWords.kt`, `di/ReolinkModule.kt`
- Create: `provider/door-reolink/src/debug/…/SampleDoorbell.kt`, `src/debug/AndroidManifest.xml`, a bundled sample picture under `src/debug/res/drawable-nodpi/`; `src/release/…/SampleDoorbell.kt`
- Modify: `app/build.gradle.kts` (the `:provider:door-ring` line becomes `:provider:door-reolink`), `build-logic/convention/src/test/kotlin/ModuleBoundariesTest.kt` (`allowed(":app", ":provider:door-reolink")`; the `allowed(":app", ":provider:door-ring")` line goes)
- Test: `ReolinkProviderTest.kt`, `ReolinkWordsTest.kt`, `SampleDoorbellSourceTest.kt`

**Interfaces:**
- Consumes: `ReolinkListener.doorbell`, `.looked`, `.refresh()` (Task 3); `ReolinkListener.latest` (for the battery and Visitor's availability: the listening socket does not feed `HomeAssistant.entities`); `HomeAssistant.link`, `.problem`; `problemLine`, `NOT_LINKED` (`core/homeassistant`); `DoorProvider`, `DoorStep` (Task 1).
- Produces:
  ```kotlin
  const val REOLINK_PROVIDER_ID = "door.reolink"

  /** The battery line shows at this reading or less (26 §4.4). */
  const val LOW_BATTERY = 15

  @Singleton
  class ReolinkProvider @Inject constructor(...) : DoorProvider
  ```
  `descriptor = ProviderDescriptor(REOLINK_PROVIDER_ID, "Reolink", Icons.DOORBELL, setOf(Feature.READ))`; `readsNotifications = false`; `checkTitle`/`checkLine` empty.
- `steps`: "Home Assistant linked" (done: a link is saved), "Doorbell found in Home Assistant" (done: `doorbell != null`). Neither has `opens`. Null until the saved link has been read once.
- `status`, the first that applies: `NOT_LINKED` with no link; `problemLine(problem)` when `ha.problem` is set; the can't-find line when a read has succeeded (`looked`) and found none; the can't-reach-the-doorbell line when Visitor's state is `unavailable`; the battery line when the reading is a number at or under `LOW_BATTERY`. So a tablet starting up with Home Assistant down says "Can’t reach Home Assistant", not "can’t find".
- `settingsNote`: the no-picture line when a doorbell is found with no camera.
- `refresh()` → `listener.refresh()`.
- `ReolinkModule` binds the provider `@IntoSet` as `DoorProvider` and the listener `@IntoSet` as `Startable`.
- `SampleDoorbell` (debug): `const val ENABLED = true`; a receiver for the action `uk.co.siland.culvery.debug.DOORBELL` with extra `kind` = `ring` or `motion`, posting the notice and, 2 s later, the bundled picture; with `ENABLED` and no saved link both steps read done. Release: `ENABLED = false`, no receiver, no manifest entry. The adb line goes in the receiver's KDoc.

- [ ] **Step 1: `ReolinkWordsTest`:** each line of the Global Constraints' copy list, exactly; the battery line at 12 and at 1.
- [ ] **Step 2: `ReolinkProviderTest`:** `noLinkLeavesTheFirstStepUndone`; `linkedButNoDoorbellLeavesTheSecondUndone`; `bothDoneWhenFound`; `stepsAreNullUntilTheLinkIsRead`; `homeAssistantsProblemIsSaidFirst` (problem set and battery low: the problem's line); `unavailableVisitorSaysTheDoorbellCantBeReached`; `batteryAtFifteenIsSaid`; `batteryAtSixteenIsNot`; `anUnreadableBatteryIsNot` (`unknown`); `noLinkSaysNotLinked`; `cantFindIsSaidOnceAReadFoundNone`; `cantFindWaitsForARead` (registry failing: the status is Home Assistant's problem, never the can't-find line); `noCameraGivesTheNote`; `neitherStepIsTappable`; `itDoesNotReadNotifications`.
- [ ] **Step 3: `SampleDoorbellSourceTest`:** the release source set's `ENABLED` is false and it declares no receiver; the debug manifest's receiver is not exported beyond adb's needs (as `FakeRingsSourceTest` checks its own).
- [ ] **Step 4: Run; they fail.** `./gradlew :provider:door-reolink:testDebugUnitTest`
- [ ] **Step 5: Implement** the provider, words, module and sample; switch the app's dependency; update `ModuleBoundariesTest`.
- [ ] **Step 6: Check the app's graph.** `./gradlew :app:assembleDebug :app:testDebugUnitTest`. If an app test or the manifest names Ring's listener or `com.ringapp`, it now has nothing to name: fix the test to the Reolink provider, do not re-add Ring.
- [ ] **Step 7: Run the test gate.** Green. `:provider:door-ring`'s tests still run and pass.
- [ ] **Step 8: Commit.** `git commit -m "Hear the Reolink doorbell in place of Ring"`

---

### Task 5: Record, emulator, tablet (the main session, with the user for the tablet)

- [ ] **Step 1: Emulator** (`culvery-5`): install the debug build; raise a sample ring (card at once, picture two seconds later, chime); a sample movement (row with picture, no card); Settings › Door shows Reolink, both steps ticked, no check switch; font 1.3 on the page.
- [ ] **Step 2: Capture the real rows.** Debug build on the emulator linked to the household's Home Assistant by the user, or the release build on the tablet with the provider's shape line enabled: read the Reolink entries' domains, translation keys and categories, and that a press arrives as an `on` message then an `off` message. Correct `findDoorbell` and its fixture if ruling 6 was wrong; re-run the gate; commit.
- [ ] **Step 3: Tablet, with the user** (`R52N60KXWJF`, release build, `install -r`, mapping kept in `../culvery-notes/mappings/`): the spec's §10 list, timing the card and the picture.
- [ ] **Step 4: Record** the build, the timings and anything accepted in `docs/superpowers/plans/2026-09-23-plan1-followups.md`, with the earlier doorbell research (firmware, Ring's costs, Surveillance Station) that is not yet there. Commit.
- [ ] **Step 5: Merge** only on the user's say.
