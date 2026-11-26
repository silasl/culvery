# Plan 1 follow-ups

Items raised while Plan 1 (foundation) was built and reviewed. They were deferred on purpose and are for the plan that first touches the area.

## Open items, numbered (2026-11-06)

The open work, one number each; the details are in the sections below. Numbers never change: a done or dropped item is taken off the list, the others keep their numbers, and a new item takes the next number.

**From the November 2026 review and Plan 18**
1. Camera wake-up's cost: the fixes (P1, P2, P9) are built; left is re-running runs B and C against decision 9's bar. See "November 2026 review" below.
6. A new name for Settings › Modes, at the end-of-v1 review.
7. Sound pads played on Sonos.
9. A real sleigh-bell recording for Christmas.
10. Whether birthdays override a doorbell set to one sound.
46. The review's power findings still to rule on (P3–P6, P8). See "November 2026 review" below.
47. The review's security findings to rule on (the private report ranks them).

**Bugs** (see "Bugs (2026-10-23)")
14. Home slow to fill (2.2–2.9 s from a cold start).
15. Accented letters garbled on the Music card.
17. Not tried yet: "Use for new events" with real calendars, and a new Sonos playlist appearing.
32. Culvery started while the tablet was on its lock screen (after an update) didn't pin once unlocked; a normal open asks to pin. Seen again 2026-11-26: not pinned after each release install.
33. The sample house's Music card says "Nothing playing" while a room plays.
34. Settings that don't update: a screen that starts reading a setting at the moment it's being saved can miss the save until the next one (a known fault in DataStore 1.2.1). It could leave the Lights tab or the current mode out of date. One Lights test (`theTabShowsOnceABridgeIsPaired`) is still exposed to it.
35. Calendar: Undo pressed in the instant a cancelled send finishes can leave the event at Google until the next restart (very narrow; only when the send is cancelled).
36. Calendar: Undo after a send that was cancelled (with no Undo during it) treats the event as never sent; if the send had reached Google, the event stays.
37. The chime's Play button in Settings should report what happened the same way Preview does (one wording for "Couldn't play" and "The doorbell is playing").
38. Tidy-up: one shared set of test certificates for Home Assistant and Hue (two copies today).
39. Tidy-up: Undo's bookkeeping in the calendar is kept in several places at once; fold it into one.
40. Opening Culvery from outside the home screen (seen with `am start` after a force-stop on the emulator) can leave the app that was open before in front; Home brings Culvery back. Culvery starts its home screen and closes the other copy, and that hand-over is older than Plans 19 and 20. Checked on the tablet 2026-11-19: a launcher-style open brings Culvery to the front, because Culvery isn't the home app there and the hand-over never runs; Settings' Open wasn't tried. See "Plan 23" below.
45. Recipes: an amount followed by a bracketed alternative ("500g (1 lb) cherry tomatoes") isn't split into a name and an amount.
49. The Reolink doorbell's small faults and tidy-ups. See "Left as they are" under "Plan 26" below.

**To check on the tablet** (see "To check when the tablet is next plugged in")
18. Taps that seemed lost on the emulator. Checked on the tablet 2026-11-19: none lost in 17 taps; Settings' Close wasn't tried (it needs a PIN). See "Plan 23" below.
19. How long Home and the other screens take to fill. Timed on the tablet 2026-11-19: Home about 1.7 s after a restart, the Calendar tab about 0.6 s; the Settings pages weren't timed (they need a PIN). See "Plan 23" below.
50. The Reolink doorbell, not yet seen: a press on the dark screen after hours idle, a Home Assistant restart with Culvery running, and whether the picture stays slow with the SD card in. See "Plan 26" below.

**Feature ideas** (see "Feature ideas")
21. A family slideshow.
22. Other celebrations beyond birthdays.
23. Voice control.
24. Grouping Sonos rooms from the wall.
26. A status tab.
27. A small rail redesign.
28. Plugs in Holiday mode's lights.
29. The thermostat as an everyday control.
30. Narrowing the Home Assistant token's reach.
41. Reminders from a phone or Google (see "Plan 22 (Reminders) not in this build").
43. A cupboard inventory, so a recipe can say what the house probably already has.
44. A theme's playlist in place of Shuffle everything.
48. The doorbell's video kept on the NAS, deleted after a set time (see "Plan 26" below).

## From Plan 1 (deferred)

**Later**
- The shell composables (`NavRail`, `StatusBar`, `SettingsPlaceholder`) have no UI tests, although the test tags exist. Cover them with the Roborazzi setup.
- Set a module-wide Robolectric viewport default (`w1280dp-h800dp`) so each test class doesn't need its own `@Config`.

## From Plan 2a review (deferred)

**For the ICS provider, or the first JVM-only module** (3a design §8)
- Cover the ICS empty feed with `fullReplace` and zero-duration events.
- Extend the module guard to JVM-only modules.

**For Plan 4e (the device)**
- An on-device SM-T510 pass of the calendar UI.

**For Plan 4d (design, UX and accessibility)**
- `opsz` axis for large text. *(→ walk-through W1.)*

## From Plan 2b-1 (deferred)

**For Plan 4e (the device)**
- Check DM Sans weights and bold-text truncation on an API 30 AVD (Google Play image); the 2b-1 walkthrough ran on API 35.

**Next migration or Room upgrade**
- `androidxSqlite` 2.6.2 is pinned apart from Room's transitive version. Re-check it on each Room bump.

## From Plan 2b-2 (deferred)

**For Plan 4e (the device)**
- I1, T2, T7: in the on-device pass, check the add/edit sheet with Samsung's floating and split keyboards, that the real IME inset reaches the sheet and the toast through `ShellLayers`, and that a tap on the scrim hides the keyboard.
- The on-device pass: the add/edit sheet with the Samsung keyboard on the SM-T510, and with a signed release in lock-task mode (debug builds never call `startLockTask`, so the 2b-2 walkthrough checked the immersive window only).
- With the full keyboard up, the add/edit sheet's first Day row is half-hidden and the chips scroll to reach it; check whether that is acceptable on the SM-T510's keyboard.
- A toast covers the sheet's footer for about 3.5 s while it is up; check whether that is acceptable on-device.
- For up to 30 s after midnight a week-column tap adds on the old "today" until the tick moves it; check on-device.
- "No explicit keyboard insets in the hosts" is a manual grep in the plan, not a test.

**Adding events, later (the user chose to leave these for now)**
- Lengths beyond 2 h: a 3 h chip and **Pick end…** (an end time on the same day).
- 5-minute steps on the time picker's minutes (15-minute steps today).
- Multi-day all-day events: an **Until…** chip when All day is chosen, picking the end date. Multi-day timed events stay on the phone.

## From Plan 3a review (deferred)

**Later**
- L9: keep a Google access token in memory until a 401 instead of asking Play services for one on every call (it caches them itself; each ask costs an IPC).

## From Plan 3a (deferred)

**For Plan 4e (the device)**
- The on-device pass: in a signed release in lock-task mode, check Play services' account chooser and consent screens appear when connecting and reconnecting (3a design §9); if not, exit kiosk around them.
- Emulator Play services 26.34 crash-loops on API 35 after a network change (see the setup doc's §5 note); recheck on the SM-T510 before shipping.

## From Plan 4a (deferred)

**For Plan 4e (the device)**
- The PIN pad for choosing a PIN has no reason line; check on the SM-T510 that its two stages read clearly.
- The wizard's steps and Settings' pages on the SM-T510 with the Samsung keyboard up (the town search, the person sheet's name field).
- Play services "NetworkCapability 37" crash-loops recur on API 35 emulator images whenever Play Store re-updates Play services; Culvery copes (calls fail and retry), but connecting needs a working Play services.

**For Plan 4d (design, UX and accessibility)**
- All 4a layout, colour and copy choices are provisional (wizard padding, rows, swatches, role-chip lines, Settings column, the five extra person colours, the Connect step's connected card — its title wraps onto two lines). *(→ walk-through W6, W15–W27, W30, W34.)*
- The choose-a-PIN pad (and a sheet's Save) says "That PIN is taken — choose another." when someone else has the PIN, so an Admin can learn that a PIN is in use. Accepted: only an Admin (with a fresh PIN) gets there, and it follows from PINs being unique, since a PIN identifies its person. *(Kept as accepted, 4d triage X3.)*

## From Plan 4b (deferred)

**For Plan 4e (the device)**
- The weather on the SM-T510: the header and the Forecast card at its density, and the fetch over a whole day on the wall.
- On a cold start the clock, the date and the theme show the device's zone for a moment, until Room answers with the household's (`ShellViewModel.now` starts from `LocalDateTime.now()`). Accepted in 4b; check on the SM-T510 whether it shows.

**For Plan 4d (design, UX and accessibility)**
- All 4b layout, colour and copy choices are provisional: the Forecast card's rows, its title in every state, the card's icons in sun amber like the header's, the TalkBack condition words, the header items' spacing and divider. *(→ walk-through W3, W7; TalkBack condition words kept, X17; header spacing W34.)*
- The Forecast card has a lot of empty space below its three rows. *(→ walk-through W3.)*

**Later**
- Open-Meteo answers with one UTC offset for the whole forecast, so data fetched before a clock change is an hour out for the days after it until the next fetch; offline across a clock change, the header's hour and the theme's sunset are an hour out. Known and untested in 4b (ruling 2). Fix: ask with `timeformat=unixtime` and convert each time in the household's zone (dates from the daily rows' own instants).

## From Plan 4c (deferred)

**For Plan 4d (design, UX and accessibility)**
- All 4c layout and copy choices are provisional: the home-app prompt (under Done's title; above Exit kiosk), the 48 dp Move up / Move down buttons, the read-problem line in danger colour with Hide at its right, `bedtime` for a clear night and `mobile` for a phone, the splash with no icon until the launcher icon exists, and the Calendar tab's ‹ › and This week pill. *(→ walk-through W7, W8, W13, W21, W27, W31; the splash icon has landed, X4.)*
- The dovecote launcher icon and splash are provisional. *(→ walk-through W8, W9.)*

**For Plan 4e (the device)**
- Measure Appendix B's numbers on the SM-T510 (start-up, skipped frames, gfxinfo, memory), and the subset font's memory saving there. The emulator's numbers are noisy, and first starts after an install are slow on it.
- A week-long run on the SM-T510 with no slowdown: Java heap, native heap, PSS, threads, GC and frame jank sampled over time (a soak script was offered and deferred to 4e).
- Connect and Reconnect in lock-task on the SM-T510, with screen pinning and as device owner: the account chooser opens outside pinning and Culvery pins again. Pinning dropping while the chooser shows wasn't observed in the emulator walkthrough; it is unit-tested.
- Screen pinning on Android 11: does it prompt after a reboot as Android 15 does? Decide on device owner for the wall.
- The home app after a real power cut; device-owner provisioning on a freshly reset tablet (`docs/setup/release.md` §6).
- Confirm on a real account that a calendar unshared from it is refused (403/404) while still listed, and how long Google keeps listing it; check the row and **Hide this calendar** (unshare a calendar shared in from another account).
- "Delete this and following" on a phone: Google ends the series with UNTIL rather than cancelling it; check the trailing instances leave the tablet.
- The `onCreate` hand-over (a standard-task Culvery created while Culvery is already home) couldn't be triggered on API 35; unit-tested only.
- The R8 build's sign-in, sync, writes and weather on the tablet.
- One UI's name for Android's default-apps menu: the Tablet lock page's how-to line says "Settings › Apps › Default apps" (`HOME_APP_HOW_TO` in `SetupCopy.kt`); on One UI it may be "Choose default apps". Check on the SM-T510 (E5).
- An optional short API 30 emulator pass (no Google): the splash compat path, Choose home app, pinning, DM Sans weights. Offered, not done.

**GitHub and Google (owner actions, not code)**
- Make the repository public, enable Pages (`main`, `/docs`), set the OAuth Branding homepage and privacy URLs and the authorised domain, then publish the OAuth app to production (it's in Testing, so grants expire every 7 days).

**Later**
- Google Calendar's sync token now lives about six weeks; check quota and data use over a month on the wall (Appendix A's economy estimate assumed a nightly full read).

## From Plan 4c (code minors)

**For Plan 4d (design, UX and accessibility)**
- T16: the gap above the read-problem danger line is uneven (`ReviewCalendars.kt`). *(→ walk-through W31.)*

**Tests and hardening**
- T1: `tools/measure-release.sh` uses `$LOCALAPPDATA` under `set -u`, so it stops on macOS or Linux when adb isn't on PATH; use `${LOCALAPPDATA:-}`.
- T2: the icon literal guard misses ternary and positional literals (`icon = if (…) "x" else "y"`, `PrimaryButton("Edit", "edit")`); scan for any snake_case literal that is a full-font ligature but not in `Icons` (`IconFontTest.kt`).
- T2: `NO_FILLED_FORM` can go stale; assert none of its entries has a filled form and all are in `Icons` (`IconFontTest.kt`).
- T3: `LogHygieneTest` doesn't check the tag argument, and its call regex is whitespace-sensitive (`build-logic/convention/src/test/kotlin/LogHygieneTest.kt`).
- T8: test that a K3 expiry keeps the failure count, and that K4 reads the store once (`LockoutStoreTest.kt`).
- T9: the `isRoleAvailable` half of Choose home app's check is untested (`MainActivity.kt` `openHomeAppScreen`).
- T14: `WeekViewHost`'s `onEveryTouch` wiring is untested at host level (`CardHosts.kt`). (4d-2 pinned the behaviour with `AppContentTest` and `WeekViewTest` instead of a host test.)
- T14: `addedToast` calls `zone.current()` outside `onAppScope`'s try, unlike `master()` and `authorise` (`CalendarEditor.kt`).
- T15: a read-only NeedsSignIn whose reads recover while queued writes keep failing for other reasons stays NeedsSignIn, and the 48-hour ageing freezes until a reconnect (bounded: the chip shows) (`CalendarStore.kt` `markSynced`, `Writes.kt`).
- T15: `writeAccepted` sits in the same try as `applyAcceptedWrite`, so its own failure logs misleadingly (`CalendarSync.kt`, `CalendarStore.kt`); `ZONE_MARGIN_MS` is untested (`CalendarRepository.kt`); `markSynced`'s fold after Unreachable following NeedsSignIn lost its test (`CalendarStoreTest.kt`).
- T16: a calendar deleted after it was flagged unreadable leaves only at the daily refresh (`SourceRefresher.kt`); the master-gone toast's count includes other removed calendars' changes (`CalendarStore.kt`).
- T17: `move`'s Cancelled and failure paths are untested (`PeopleEditorTest.kt`).
- T18: the town search's fill after a save overwrites text typed while the save ran (`LocationPane.kt`); `StepsUiTest`'s `after()` masks a `setUp` failure (`StepsUiTest.kt`); `restartExpiry` picks its timeout from a setup flag read before the lock (not reachable today) (`DefaultAccessControl.kt`).
- Add `android:dataExtractionRules` (`res/xml/data_extraction_rules.xml`) excluding every domain from cloud backup and device transfer: `allowBackup="false"` doesn't stop device-to-device transfer on Android 12+ for targetSdk 31+ (`AndroidManifest.xml`; `docs/privacy.html` now says some tablets may copy the data). Verify on the SM-T510.
- `MainActivity.onResume` refreshes the home role after `super.onResume()` and relies on API 29+ sending ON_RESUME after it returns, so `KioskLifecycle.onResume` sees the new role; add a one-line comment, or refresh inside the `isHomeApp` read (`MainActivity.kt`).

## From the 4d triage (2026-10-06)

The 4d audits (copy, screens, hand-off, accessibility, live emulator) were triaged into D1–D41, W1–W34, E1–E10 and X1–X17. 4d-1 is done (`docs/superpowers/plans/2026-10-06-culvery-04d1-shared-parts-contrast.md`). 4d-2 is done (`docs/superpowers/plans/2026-10-09-culvery-04d2-talkback-timeouts-words.md`): D15–D41 and Decision 1 are closed. 4d is split (user, 2026-10-06): **4d-1** "shared parts, contrast, layout bugs" takes D1–D7 and D9–D14 (`docs/superpowers/specs/2026-10-06-culvery-4d1-shared-parts-contrast-design.md`); D8 is not done (palette swaps are W30); the rest is below. Paths are short (`core/ui` Controls.kt, calendar ui/WeekView.kt and so on); line numbers are as of b7cb40d.

**For the end-of-v1 design walk-through (the user's own)**

After 4e and before the v1 release. Taste calls only; each line names its audit sources.
- W1 DM Sans `opsz`: large titles are about 9% wider than the hand-off (the built clock matches opsz 9, the hand-off opsz 40); every baseline changes (hT1, F:2a).
- W2 The Home grid hole at row 2, col 3: Forecast WIDE with more days, or stretch the last card (H4).
- W3 The Forecast card underfilled and small from 2 m: spread the rows, size up the text (H5, S32, L5, F:4b).
- W4 Coming up empty state: "Nothing in the next 3 days" vs three columns (H7).
- W5 Today card's empty space below "Nothing on today" (L4; the copy part is D39).
- W6 Connect step rebuild: StepTitle, one 60 dp button, a connection row; drop the connected card (S10, S11, F:4a).
- W7 Condition-tinted forecast and header icons; `clear_night` vs `bedtime` (S33, F:4c, 4b amber).
- W8 Launcher icon: the bird's size, and the gap in the themed layer (S37, F:4c).
- W9 Splash dark flash in the day theme: crossfade, or keep it (S38, hL1; device check E3).
- W10 Status bar: "Auto" vs "Night"/"Day"; a preview cue (hS1).
- W11 A Wi-Fi-off icon in the status bar; battery left out (hS2).
- W12 Detail sheet value column 18 dp left of the hand-off (hD1).
- W13 Week header: subtitle alignment under ‹ ›; the faint disabled ‹; ‹ › and This week placement (hC1, F:4c).
- W14 An outlined disabled button style (S1, visual part; 4d-1 fixes the quiet fill on `bg`).
- W15 Wizard buttons inside the 720 dp column; Next as the 60 dp primary (S2).
- W16 Wizard dot size of 12 dp (S3, visual part).
- W17 Welcome screen rows and "Start setting up" (S4).
- W18 Location: the hint jumps under the results; how the saved home is shown (S5 layout, S21, T18 note).
- W19 Location failure card styling (S6, visual part).
- W20 Household: two accent buttons compete (S9).
- W21 Done step: the home-app card, summary rows, `ink` vs `mute` line (S12, F:4c).
- W22 PIN gate card for resumed setup (S13).
- W23 Role chips as full-width rows (S14, F:4a).
- W24 Errors under their field rather than above the footer (S15).
- W25 Person sheet Save as flex-1 (S16).
- W26 Settings: the left title size; page icons (S18, S19 visual, F:4a Settings column).
- W27 Move arrows grouped in one pill, plus a move animation (S20 visual, F:4c).
- W28 Week add target: the full column vs the + hint (L12, triage Decision 4 B).
- W29 Kiosk page status row "Kiosk is on/off" (S22 visual).
- W30 Person palette beyond the contrast rule: lime/Family, blue/violet, red vs `danger`, slate vs `mute`; a CVD ΔE floor in `PersonPaletteTest` (triage Decision 2 B/C, D8, S17, F:4a five extra colours).
- W31 Calendars review: the chip's edge on `surf` with `expand_more` (S23, S42); row heights and Make master placement (S25); "Always shown" text (S26); the read-problem strip (S27, F:4c, F:4c T16 uneven gap); `danger` for unhealthy states (S28 visual).
- W32 Connecting card progress indicator (S30).
- W33 Week legend: wrap it or drop it now chips carry names (A33, layout part).
- W34 Wizard and Settings padding, and the other 4a/4b/4c provisional choices not named above (F:4a, F:4b, F:4c).
- Dim the screen behind the door card while it shows (offered, undecided; Plan 5 walk-through).
- The Culvery mark's top padding: match the space above it to the space at its sides (the user, 2026-10-15).
- The door card's look and the chime's sound; the badge colours (Plan 5, provisional).
- The week's reconnect chip and the sign-in line both name the service ("Google Calendar needs reconnecting" and "… Reconnect in Settings › Calendars"); keep both or shorten the line (Plan 5 §A.3).

**For Plan 4e (the device)**

E5, One UI's home-app menu name, is already under Plan 4c's 4e list above.
- E1 Clock and Home grid at font scale 1.3 and 1.5 on Android 11 (linear scaling, a 156 sp clock; the API 35 emulator capped it); cap the clock if the grid overflows (A34, L2).
- E2 The gesture handle over the grid: does immersive mode hide it in the release build? (hS3)
- E3 The splash flash in the day theme on a cold start, to inform W9 (S38, hL1).
- E4 The dark theme on the device vs the dark baselines (the live audit couldn't switch the theme: it follows sun times, not the system night mode).
- E6 Google's account chooser speed, and how the Connecting card looks while waiting (S30).
- E7 A TalkBack walk of every screen after 4d-2: field labels, modal overlays, the accessibility-event session hook (A12, A1, A38).
- E8 The rail label "Calendar" at 1.5 (88 dp wide in an 88 dp tile on the emulator) (L9).
- E9 Week chip titles at 1.5 with real data (three lines, then an ellipsis) (L7).
- E10 The stored connection health after a clean pass on the real account clears the red "not synced yet" subtitle (L6, D37).

**Dropped in the 4d triage (don't re-raise)**
- X1 The copy audit's "keep" rows need no change: C9, C13, C15, C16, C21, C22, C26, C29 (aligned by D33), C33, C39a, C44, C54, C57, C58, C65, C66, C69, C73, C78, C80, C83, C87, C87c, C87d, C87f, C87h, C87i, C92, C95, C101–C103, C106, C108.
- X2 Plan 1's "HhIcon clears semantics": fixed in part (it takes `contentDescription`); the rest is D26.
- X3 Plan 4a's "That PIN is taken reveals a PIN": accepted as recorded.
- X4 Plan 4c's "splash with no icon": superseded; the icon landed in eb79f14.
- X5 Live L1 "~12 dp vs ~55 dp": a stale Plan 1 figure; the ink gap matches the hand-off (28 dp) and D9 fixes the real cause.
- X6 The screens audit's clock fix (`includeFontPadding = false`): the wrong mechanism; D9 uses `Trim.None` with `Alignment.Center`.
- X7 The hand-off audit's splash fix via `values-night`: the theme follows sun times (`ThemeSchedule`), not the system night mode, so a night resource would be wrong half the day.
- X8 L7 as a 4d item: chip titles ellipsize after three lines at 1.5, but the full title is one tap away; watched in E9.
- X9 L9: nothing clips at 1.5; watched in E8.
- X10 L3: merged into D10.
- X11 L2: the date grows with font scale and the clock doesn't; harmless, and D9 re-measures.
- X12 H3, H6 (geometry), hR1 and the matching rows: they match or are deliberate.
- X13 C104 "Use a sample household": debug build only.
- X14 The A17 note (TalkBack speaks each PIN digit): platform behaviour.
- X15 A41 motion: only the 400 ms theme fade; nothing to reduce.
- X16 A19, the pointer-only area below the chips: covered by the labelled add hint (D26).
- X17 The 4b "TalkBack condition words": kept; they read well.

## From Plan 4d-1 (deferred)


**Tests and hardening (from the 4d-1 final review)**
- `WeatherSyncLoopTest` has no case for a stray `CancellationException` (which should mark the place failed), or for a town change between a failure and the retry.
- `weight(1f, fill = false)` on the label in `HhButton` and `HhChoiceChip` shows no text under unbounded width (a `horizontalScroll`, `wrapContentWidth(unbounded = true)`). No caller does this today; the weight isn't needed, so drop it and re-run `FontScaleTest`.
- `Modifier.lineBox` doesn't harden its constraints, so a caller with a height cap would clip the text. Before a second caller, measure with `maxHeight = Infinity` and report `constraints.constrainHeight(boxHeight)`.

**For the end-of-v1 design walk-through (the user's own)**
- Calendars review: a calendar's Master line, Make master and read problem now sit under its top line (`HhListRow`'s `below`); People's move arrows and chevron are 12 dp apart (W31, W27).
- `HhButton` and `HhChoiceChip` grow with their text at large font scales but have no vertical padding of their own; a two-line chip at 1.5 runs close to its edges.
- Light `danger` on `dangerSoft` is 4.497:1: fine for the icons drawn there today; `danger` text on `dangerSoft` would need a darker `danger` (`ContrastTest` pins it).
- The PIN pad now keeps a blank two-line gap between the dots and the keypad when there's no message, so the keypad doesn't move when a message appears (spec §6.5 trade-off).
- At font scale 1.5 the week view's Today column clips its last chip; the column doesn't grow. Let the column grow with its chips, or settle it at the design walk-through.

**For Plan 4e (the device)**
- The status bar's Sign out and theme toggle rely on Compose's 48 dp touch-target expansion rather than 48 dp of layout (4d-1 ruling 8); check on the SM-T510 that a touch just outside them lands.
- The unpinned window behind Android's home-role dialog (Choose home app, Change home app) is the same with or without device owner: `openHomeAppScreen` unpins either way, so a Home press from the dialog leaves Culvery unpinned until it next comes to the front. Accepted 2026-10-06 with no re-pin timer; device owner only keeps Google's account chooser pinned (`KioskLifecycle.kt`).
- `WeatherRepositoryTest` feeds the failures in directly; that the `@Inject` constructor passes `WeatherSyncLoop.lastFailure` is checked only on the emulator (walk-through item 7).

## From Plan 4d-2 (deferred)

**For Plan 4e (the device)**
- E7 stays: a TalkBack walk of every screen on the SM-T510. The emulator check (`docs/superpowers/plans/2026-10-09-4d2-walkthrough.md`) covered Home, an event, adding an event, the PIN pad, Settings › People and the Settings warning.
- The Settings session counts no touch while Google's account chooser is open during a Reconnect from Settings › Calendars, so a slow chooser can close Settings behind it (4d-2 spec §10; E6).
- `ShellUserActivity` relies on Compose sending TalkBack's accessibility events up through `requestSendAccessibilityEvent`. `ShellUserActivityTest` pins only the delegate's filter (it sends the events itself); only the emulator check (walk-through A.4 path 6) shows Compose sending them. Re-run that check after a Compose upgrade.
- The clock set back during sleep: the session and the sheet timeouts compare wall-clock time, so a session can outlast a sleep if someone sets the clock back. Pre-existing and unreachable in lock-task; compare against `elapsedRealtime` (`DefaultAccessControl.kt`).
- Wizard PIN pad hardening: no wizard PIN pad shows over a live setup session today, because every wizard PIN goes through `SetupSessionGate.carryOn`. If the gate changes, a pad there cancels at 2 minutes; make `overSettings` mean "counting" so it follows the session (`SetupWiring.kt`).

**For the end-of-v1 design walk-through (the user's own)**
- Copy rows no 4d-2 item owned: C25, C43 ("Pick date…" or "Pick a date"), C49 ("Try again" or "Try saving again") (4d-2 spec Appendix A.3).
- The week legend now says each colour's name; keep it or drop it now that chips name their person (W33).
- The warning pills, "Searching…", "Try again", the "Out of date" icon, the Tablet lock how-to line and the message lines' blank line while empty are placed by the plan, not designed (4d-2 spec §2).
- The tap on a faint end Move arrow opens the row editor (pre-existing; W27).
- "Searching…" replaces a visible town list on every keystroke, so rows can vanish under a finger (spec §7.7).
- The Settings › Calendars empty-state line names Google Calendar even with no connectable provider (unreachable in a release build).

**Tests and hardening (from the 4d-2 task reviews)**
- FLAG: "find out why" and "not available" are also said on a selected disabled Who chip and on a busy review picker chip, and the custom `stateDescription` hides "selected"; add them only when `!enabled && !selected` (`EventEditorSheet.kt`, `Controls.kt`).
- FLAG: `PeopleUiTest` hit "connection pool has been closed" at teardown twice (once in `theMoveUpActionFromTalkBackMovesSomeone`, once in Task 10); it passes in isolation.
- `assertClickablesHaveRoleAndLabel`: its `EditableText` skip could skip a clickable wrapper around a text field (skip only when `Role` is null); its false-pass routes (a child `onClick` folded into a merging parent, `clearAndSetSemantics` removing `onClick`) are undocumented in the KDoc; no test for a label that repeats merged child text.
- `testImplementation(testFixtures(...))` sits first in three build files.
- `Pickers.kt:5` has an unused `foundation.clickable` import; `WeekViewTest` checks the add hints in the unmerged tree (TalkBack reads the merged one); `WeekViewTest.kt:291` `onNodeWithText("Today").assertDoesNotExist()` is dead.
- New imports are out of order in about ten test files, `CardsTest`, `WeekViewTest`, `WeatherHeaderItemTest` and `CalendarConnectHostTest`.
- No test pins the review switch having no `OnClick`; the disabled-Who test doesn't assert `who_Mia` stays selected; the Show row's ripple changed; `SemanticsActions` is imported unused.
- `MainActivity`'s `pinShowing` wiring and the Task 11 session wiring are tested only by the emulator check.
- Nested pane titles (person sheet over Settings, editor over picker) are confirmed only by the emulator check.
- Toaster KDoc says toasts "stay longer", true only since `toastMillis`.
- No test that typing clears `nameError`, or that a non-`nameTaken` refusal leaves no `Error` (`PersonSheet`); `PeopleUiTest`'s `waitUntil` uses `fetchSemanticsNode`, which throws instead of retrying.
- The §5.7 stable-total test became a hidden-step count test; its name ("…AndSpeakEachOne") misleads.
- Explicit `mergeDescendants` on the week chip and Today row is redundant (`hhClickable` merges) and no test can detect it.
- `WeekView.kt:389`: the `activity.timeout(BACK_TO_THIS_WEEK_MS)` call only runs when `!exploring`, where `timeout()` returns the base; a plain `delay(BACK_TO_THIS_WEEK_MS)` says the same.
- `SetupWiring.kt:50`: the `countsTouches` KDoc sits above `checksExpiryOnReturn`; move it down.
- `OverlayLayers.kt:90`'s comment gives the wrong reason; `Overlays.kt:8`'s KDoc omits the Settings, wizard and `closesWhenIdle` exceptions; `SetupWiring`'s `booleanArray` box; `touch(edited)` on activity recreation re-arms the session (pre-existing).
- The copy scan (`CopyScan.kt`): an `@label` head before a lambda is skipped; one-word apostrophe fragments skip the quote check; concatenation splits; `lineAt` is O(n) per literal; the `Log.`, `testTag`, `requireNotNull`, `checkNotNull`, `Regex` and `\w*Exception` exemptions have no fixtures.
- `TinyProvider.kt` (calendar-testkit) still has capitalised exception messages; a failed add names the person two ways.
- `LocationPane`'s KDoc has a line of about 230 characters.

**From the TalkBack check (walk-through A.5, 2026-10-12)**
- When a sheet or Settings closes, TalkBack's focus can fall to Android's status-bar clock ("13:16") instead of something in Culvery: after Settings timed out at 2 minutes and after "Event deleted." closed the event sheet (after the 10-minute close it landed on Settings, as it should). Compose has no call to place TalkBack's focus; try `FocusRequester` on the control that opened the overlay and check whether TalkBack follows input focus on the SM-T510.
- The first open of an event announced its title twice ("[event], Heading" ×2) and the first PIN pad of a session said "Enter your PIN", "Who’s this?, Heading" twice; later opens said them once. Not reproduced; listen again on the SM-T510.
- After a date is picked, focus goes to the Time chips instead of back to Pick date… (Cancel on the time picker does return to Pick time…).
- The confirm card's title and its message are two stops ("Delete this event?", "“Swim” will be removed …"); fine, but they could be one.
- Settings › Calendars: "Main" and "New events go here" are two stops.
- "Searching…" wasn't heard when typing a town (too brief, or not announced); "No towns match …" was, once. The town results appearing aren't announced.
- The toast "Event added on …" wasn't listened to with TalkBack on (the PIN was typed with TalkBack off); other toasts were said once.
- A.4 path 12 (sleep past the session) skipped: `adb root` is refused on the Google Play image.
- Stopped before the end: what TalkBack says when a lockout ends (now "You can try again.", tested in Robolectric only); the PIN pad over an edited person sheet outliving Settings by a second (A.4 path 13, second half); focus parked on a scrolled Settings list (path 10, second half). Run them on the SM-T510.

- A described row is two steps at each call site (a description on the parent, `shownNotSpoken()` on the children: Today and Coming up rows, week chips, the header weather), so the next one can forget the hiding; `assertNothingReadTwice` catches it only where a test draws it. A `DescribedRow(description) { … }` would own both (simplify review).
- `HhTextField` hides a placeholder only when it equals the label; a `placeholder: String? = null` that defaults to the label would say so instead of comparing strings (simplify review).

## Done in Plan 5 (2026-10-14)

Built on `plan-5-ring-doorbell`; the tablet step (Task 18) is below.
- Ring doorbell: the "someone's at the door" card, chime, Door tab with badge, and Settings › Door (Task 18 still has to confirm it against Ring's real notifications).
- Repeating events on the tablet: the add-event form's All day and Pick time chips, Repeats and Ends.
- Day one of the family week: the Culvery mark in the top corner over the rail (the small status-bar clock is gone), Home's clock smaller, larger events on the Today card.
- A failed Update now says why: an offline line and a "Google didn't answer" line under the week header, and a sign-in line.

## For Plan 5's tablet step (Task 18)

- Confirm the parser's words, keys and post times against Ring's real notifications: press twice within 2 minutes; does Ring re-post with the picture under the same time (the merge needs the same key and the same `when`)? Is a press posted as ongoing or call-style (the parser now reads an ongoing notice by its words)?
- The snapshot path: the thumbnail and the full-size sheet need a real picture.
- "The Ring app isn't on this tablet" is reachable only on a device.
- Settings › Door opens (no hang) after connecting Ring: the DataStore read in `DoorHealthTest` (`prefs.first`) stalled under the test's dispatchers; unexplained, not shown in production.
- The chime's loudness on the SM-T510 at its notification volume (default 100 %, two strikes).
- After reading captures, run `adb logcat -c` and check the capture switch is off.

## From Plan 5 (follow-ups)

From the final review's triage (51 follow-ups); the accepted ones and those fixed in the final fix wave are left out.

**Behaviour**
- A rethrow after unpin leaves the tablet unpinned, and two granted requests open the system screen twice (`KioskLifecycle.kt`, `MainActivity.kt`).
- Two writers to `_checks`: serialise `checkNow` (`DoorHealth.kt`).
- A second picture for the same event isn't redrawn, because `produceState` is keyed on the `File` (`Snapshots.kt:39`).
- With TalkBack on, focusing Got it counts as a touch for Settings or the sheet (`ShellUserActivity.kt:51-63`); Door rows are separate TalkBack stops (`DoorTab.kt`).
- `RailBadge.Count(0)` would draw a "0" bubble; add a `require` (`NavRail.kt`).
- A series made while offline shows as its first occurrence until the sync lands (ruled); the sample calendar's `assignSeries` on a created series still answers "gone" (calendar-fake).

**Tests**
- Door store and prune: surviving mutations `hasSnapshot = saved`, `part.delete()` and `drop(1)` (`DoorStoreTest.kt`, `DoorPruneLoopTest.kt`).
- Door alerts: the `eventId` guard on a re-post, the zero lower bound on the chime gap, `QuietHoursTest` passing on a London JVM, no "Fails if" lines (`DoorAlertsTest.kt`, `QuietHoursTest.kt`).
- Chime: the release-on-throw path in `MediaPlayerChime` is read-reviewed only.
- Parser: one entry per ignored list, the snapshot re-post fixture, Builder `Icon` tests, the `w <= 0` fallback (`RingParserTest.kt`, `RingReaderTest.kt`).
- Door card and tab: Got it's focus node, the OOM and deleted-file decode paths (`DoorCardTest.kt`), no host test of a ring recorded while the tab is open and resumed (`DoorTabTest.kt`).
- Settings › Door: no 1 ms boundary test for the capture's 30 minutes; the volume test doesn't show save-on-release timing (`DoorSettingsPageTest.kt`).
- Repeats: no test that a one-off insert has no `recurrence` key (`GoogleWriteTest.kt`); the Ends picker is tested only to its callback and the `editor_repeats_*` crop leaves Ends out (`EventEditorSheetTest.kt`).
- Rail: the 8 dp gap and the badge's hiding from TalkBack are unpinned (`NavRailTest.kt`); the `startFirst` test doesn't check the first intent or the empty list (`KioskLifecycleTest.kt`).

**Comments and style**
- Long lines (about 150 to 190 characters): `GoogleEvents.kt:535`, `CalendarEditor.kt:399`, `CalendarSync.kt:271`, `MainActivity.kt:157`; KDoc order at `GoogleEvents.kt:535` and `EventForm.kt:258`.
- History wording "since 5 §A.2" in `Type.kt:38` and `CalendarType.kt:199`; the `ShellLayoutTest` KDoc is vaguer than before; "Task 9's host test" in `EventFormTest.kt`.
- Test KDocs that lost their "why" or overclaim: `AlertLayerTest`, the stale-close test in `DoorAlertsTest`, `aRowWithAThumbnailIsAccessible` (claims a size check it doesn't make), the capture test in `DoorSettingsPageTest` (mentions the recorder).
- Imports out of order: `WeekViewTest`, `WeekScreenshotTest`, `NavRailTest`, `DoorRecorderTest`, `DoorTabTest`; `CalendarSyncTest` has a test after the companion; `IconFontTest.kt:77` isn't re-wrapped.
- `FakeCalendarProvider`'s top-level `offline()` shadows a private Boolean; `AlertLayer` could be private; `CulveryMark` bounds are hand-rounded.
- `RingFixtures`: dangling `[device]`/`[person]` KDoc links, an unused `picture` parameter on `notice()`, and the wording "Check Ring's notifications' one line"; the card's "device · time" line is built apart from `cardWords`.

## Plan 6 (Sonos): emulator walk-through (2026-10-15)

On `culvery-5` (debug build, sample household) against the household's real speakers, by typed address; the rest moved to the tablet at the user's call.
- Passed: Settings › Music between Calendars and Door; Find Sonos on the emulator says no speakers answered (its scan can't reach the home network); a mistyped address and one with `:1400` each say how to type it; the typed address connects and reads the household's rooms.
- Protocol check 1 passed: `GetZoneGroupState` and `GetHouseholdID` answer on the household's firmware (Sonos 86.10). Checks 2 (the group snapshot) and 3 (Shuffle everything's URI, empty metadata, one-item browse and order) move to the tablet; the tests' pins of ruling 12 stay marked as unconfirmed until then.
- Fault: checks failed now and then as "can't reach Sonos". The speakers answer every call in full from the PC; inside the emulator the larger answers (`GetPositionInfo`, `GetZoneGroupState`, about 1.6 KB) sometimes arrive cut short ("unexpected end of stream"), from the emulator's network layer with Sonos closing each connection straight after answering. Two commits harden Culvery for a busy network all the same: a fresh connection per call, and one retry for a read whose connection fails (commands are never sent twice). The flicker's real test is the tablet, which has no such layer.
- Moved to the tablet: Find Sonos by scan, the Home card and Music tab on live groups, Play/Pause/Next and both volume sliders against the Sonos app, the paused room staying on Home, the Rooms chip, a radio and a playlist Favourite, Shuffle everything from a paused station, the doorbell lowering (two-room group, Got it, a room dragged meanwhile, a second ring, 0 %), offline, TalkBack, and the captures for the fixtures.
- For the end-of-v1 design walk-through: the Music tab's unselected Rooms chip blends into its row; empty message lines leave gaps in Settings › Music and the address sheet; the Home card's buttons are tight to fit Shuffle everything; the tab keeps Next on a row with nothing playing while the Home card drops it.

## Plan 6 (Sonos): on the tablet (2026-10-16)

Release builds installed with `install -r` over Plan 5's (the household kept); Culvery pinned again once in front.
- Passed: Find Sonos by scan (the SSDP search under the multicast lock found the household within seconds); the usual room; no "can't reach Sonos" at all (the emulator's flicker was the emulator); the Home card and the Music tab on live groups; Play, Pause, Next and the volume, both ways with the Sonos app within about 2 seconds; the group slider keeps the rooms' balance (protocol check 2 passed: `SnapshotGroupVolume` then `SetGroupVolume`); the Rooms chip moves one room; the real bell with a two-room group: both rooms dropped before the chime, Got it brought both back; nothing in the log from the lowering or the restore.
- Fault: a regrouping in the Sonos app showed only at the 30-second layout check, and a slider on the old row was refused. The user's ruling: each 2-second check asks every room which group it's in (`GetZoneGroupAttributes`) and re-reads the layout at once on a change (0f967f8, reviewed). On the household's speakers that answer's group id matches the room list's exactly, so a still system isn't re-read every check. Grouping now shows straight away.
- Not tried on the tablet (the user will raise a bug if one shows in use): the paused room staying on Home, radio and playlist Favourites (they need Sonos Favourites set up in the Sonos app), Shuffle everything (protocol check 3, its library URI, empty metadata, one-item browse and order, stays unconfirmed and pinned as such in the tests), the "Nothing playing" card, offline, TalkBack, and the captures (the fixtures stay the documented examples; the release build has no capture).

## From Plan 6

- Move `MusicSettings` and `DoorSettings` onto `retryWithBackoff`, so one DataStore read failure doesn't end their flow.
- Throttle the "A music check failed" log line while Sonos stays unreachable.
- Move the weather and Google Calendar clients onto `:core:net`'s `Call.await` and `AndroidNetwork`.

## Plan 7 (Hue): emulator walk-through (2026-10-19)

On `culvery-5` (debug build) against the household's Hue Bridge by its typed address ([bridge address]); the PC's VPN paused.
- Passed: Settings › Lights after Music; the address sheet's typing lines; the 30 s pairing timeout and Try again; paired with the button; Lights on the rail; Find Hue Bridge says none answered (the emulator's search can't reach the home network). TLS against the bundled Philips root on Android 11 with nothing in the log (protocol check 3 from the wall).
- Passed: the tab's rooms, sliders and scenes; commands both ways within about a second; 20 quick toggles and a 10 s slider sweep with no refusal (the pacing); a slider on an off room turns it on; Home with every card shows Lights and drops the forecast; All lights off in one command (protocol check 2) and with a room left out.
- Passed: Holiday mode with Mimic presence and a schedule that was already on: a Child's PIN refused, a fresh PIN both ways, Turning on… then On, a second tap ignored, Mimic presence started then stopped from the wall (protocol check 1, seen in the capture), the schedule left on.
- Changes from the walk-through: All lights off is lit in the accent while any room it would turn off is on, and disabled otherwise (04c6b03, de4ce59); disabled buttons everywhere fade their label and icon to half (b92e24b); the capture also blanks room and light kinds (d0a7840).
- Not tried (the user's choice): offline, TalkBack.
- Captures: taken (names check clean after the kinds were blanked); the fixtures move to them in the tablet step.
- For the end-of-v1 design walk-through: with Holiday mode on and a room on, both card buttons are accent and look alike; the card's empty middle; Settings › Lights spacing and colour-only selection; the pairing sheet's wrapped title.

## Plan 7 (Hue): on the tablet (2026-10-19)

The release from a40fbd6 installed with `install -r` over Plan 6's (the household kept); Culvery pinned again once in front.
- Passed: paired by the typed address across the two home networks (the bridge on the router's, the tablet on the mesh's); the main room, rooms left out and Mimic presence chosen in Settings › Lights; Home's card (toggle, ›, All lights off, Holiday mode both ways with a fresh PIN, Mimic presence started and stopped); a wall change shown within about a second; nothing from Lights in the tablet's log.
- Find Hue Bridge on the tablet: "No Hue Bridge answered." The mDNS search doesn't cross from the mesh's network to the router's, as expected; the typed address is the way in for this household. If the bridge moves to the mesh's network (or the mesh runs in access-point mode), try the search again.
- Fixtures: reshaped on the household bridge's answers (a40fbd6); no parser change was needed. The capture held no bridge or config answers, so those keep their documented shape.

## From Plan 7

- `Bridges`, `LightsFollow` and `LightsConnect` mirror Music's `Speakers`, `MusicChecks` and `MusicConnect`: a generic later.
- A `HomeCardPriority` scale in `:core:plugin`, so a card states its rank without renumbering the others (and the hand-kept rail-order comment goes).
- Generic `AppSourceTest` and `ModuleBoundariesTest` rules instead of a line per capability.
- One `HueCapture` in main guarded by `BuildConfig.DEBUG` instead of debug and release source sets (Sonos uses the same split).
- `HueSystem` copies its map on every stream event and scans the scenes on every publish; `LightRoom`'s `List` is unstable for Compose.
- The `RecordingToaster` copies left in calendar, door, access and setup onto `:core:plugin`'s test fixture; Door's `VolumeRow` onto `HhPercentSlider`.

## Plan 8 (Sleep and wake): emulator walk-through (2026-10-19)

On `culvery-5` (debug build, an emulated front camera given on the command line).
- Passed: Settings › Display after Calendars; the camera prompt (deny, deny, the refused line, allowing it from Android's settings); the camera mark showing exactly while Android lists Culvery as the camera's client; asleep after 2 minutes with the mark; a tap only wakes, a quick second tap presses nothing; sheets, the PIN pad and Settings hold the wall awake and it sleeps 2 minutes after each closes; night set from 15:00: the night clock 1 minute after Settings closed (Settings holds it awake), the camera off and the window at its lowest at night; not in front: no mark, Android's brightness; the heat line (numbers only).
- Fault: a restart at night showed the night clock, then the bright Home screen 0.14 s later, because setup-not-read-yet counted as the wizard holding the wall awake; now only the wizard showing holds (90262f1, reviewed). A process restart at night now stays on the clock.
- Debug builds don't pin, so re-pinning after the camera prompt is checked on the tablet.
- Not tried here (moved to the tablet, the user testing in use): the doorbell by day and at night, camera wake-up with a real room, a tap on the night clock and its evening level, the night's end, the "no front camera" line, TalkBack, and the power and heat measurement.

## Plan 8 (Sleep and wake): on the tablet (2026-10-19)

The release from 25ee446 installed with `install -r` (the household kept); the user is testing it in use. Merged to main locally the same day at the user's request.
- Not done yet: the power and heat measurement (runs A, B, C; decision 9's bar: a thermal status rise, a 3 °C larger temperature rise, or over 2 %/h more drain by the charge counter, against camera wake-up off). Until it's run, camera wake-up ships on by default.
- Not tried yet on the tablet: re-pinning after the camera prompt, camera wake-up distance and speed, the night clock in the dark room, the doorbell by day and at night, TalkBack, whether Android repeats the thermal status at registration, whether BRIGHTNESS_OVERRIDE_OFF is minimum or off on this Samsung.

## From Plan 8

- Not done, and why: skipping `moved()` while awake would be wrong, since movement while awake must restart the sleep wait.
- One `capture()` a second instead of the camera's repeating request: a bigger change; the tablet's power runs will show whether it's needed.
- Not composing the shell while asleep: it would lose state and recompose everything on waking; measure first.
- `AlertHost` holding alerts back at night for every capability, not only Door; overlays exposing whether they hold the wall awake, in place of `SetupWiring`'s `holding(…)` of five booleans; `UserActivity`'s touches as an event flow.
- A `SettingsTokens.pageGap` shared by every settings page (Display's `settingsGap` is another 16 dp); one `HhSliderRow` for Display's brightness rows and Music's.
- `ShellLayers` taking one `screen` (or a list of layers) instead of `sleeping`, the sleep slot and the camera mark.
- `SetupState`'s `setupStore` onto `:core:plugin`'s `settingsDataStore`, as the four settings files now are.
- FLAG (pre-existing): `DoorTabTest` hit "connection pool has been closed" at teardown four times across Plans 7–8; it passes in isolation. Listed with the other flakes under Plan 9a.

## Plan 9a (Redesign: frame and Home): emulator walk-through (2026-10-20)

On `culvery-5` (debug build; the AVD restarted with an emulated front camera for item 2).
1. Frame: passed. "Preview" stays and ends at the next scheduled switch.
2. Watching pill: passed once the AVD had a front camera (the first start had none). The overlay mark shows over Settings, a sheet and the PIN pad.
3. Home location: skipped. Settings can't clear it; the screenshot tests cover it.
4. Today card: five rows pass; seven (two added, then deleted) scroll, with the pill and Calendar. Font scale 1.3 (the largest on API 30) fits with nothing cut. 0 and 2 events are covered by the screenshot tests and the tablet.
5. Lights above Music: passed.
6. Lights card: passed except the slider (fault 1 below).
7. Music card: passed.
8. Ring: passed. Scrim, card, "Music lowered" chip, overlay mark and badge; the card closes after 60 s (about 57 and 63 s seen); Door history opens the Door tab and clears the badge.
9. PIN lockout: passed.
10. Toasts: passed. The Settings timeout works; the user would like it shorter (design review).
11. Night clock: fault 2 below, then passed (the user: it looks good).
12. TalkBack: skipped by the user.

Faults found:
- Fault 1, the Lights slider bounced back to the old value after let-go. 37ef737 and b729ca8 hold the let-go value until the bridge reports it (5 s ceiling), on the card and the tab. The user still saw the card's slider jump back and forward again; the cause was the Hue provider, where the stream reports older levels about a second apart after a local update. 18a4b58 and 58f485d ignore a group's brightness reports for 5 s after a send unless they match, end the wait on a scene recall, and show the latest held-back level at the deadline. The card slider was confirmed on the tablet (see the tablet section below). Not an issue, noted: All lights off and switching on pause on the previous value, then move.
- Fault 2 (Plan 8), the night clock was woken by a home-activity relaunch. `DisplayState` used `AlertHost.inFront`, false on every pause, and a `singleTask` relaunch pauses and resumes in about 12 ms, which woke the wall for 60 s. e83dd7a and b3691c2 use `ShellAlerts.shown` (start to stop) instead. Changing the night times applies 60 s after Settings closes, by design.

Open tablet checks:
- A ring while music plays: on the emulator the Office speaker went from playing (lowered 24 to 5) to its Bluetooth source with nothing playing; the volume was restored to 24, and only Culvery talks to it. The emulator logged `MusicUnreachableException` every few seconds throughout. Likely explained by fault 3 on the tablet section below (the idle Bluetooth input reports PLAYING with no track, and the source flipped to it). Keep the ring-with-music re-test on the tablet open.
- The tablet never sleeping when nobody is around: fault 2 doesn't explain it. Read `logcat -s DisplayState` and `logcat -b events | grep wm_on_paused` on the tablet.
- The Hue connection lost after the evening sleep: explained (2026-10-20). The tablet still has the household's parental restrictions from its time as a child's device, which cut its network at night; the calendar drops at the same time. Not Culvery.

For the end-of-v1 design review:
- Home with the full column: the empty band in the Lights card between the top row and the slider (and above the Music card's row) is large, as spec §4.2 says, and larger when Lights takes the full column.
- The sliders are Material 3's, with a gap, a vertical thumb bar and an end-stop dot; the handoff draws a plain filled track.
- The row under the pinned pill shows faintly between the pill and the card's foot (the fade is linear to the surface colour).
- At font scale 1.5 the pinned pill ellipsises: "1 more today · Open cal…".
- "3 more today" while five rows are visible follows the handoff's formula; check it reads right.
- The Settings timeout could be shorter.
- The 1 dp disabled outline on light backgrounds is very faint (the handoff's is 2 px).
- The "Music lowered" chip: icon and words are `ink` on the quiet fill, with 12 dp side padding and a 6 dp icon gap, none of which the handoff gives.
- The Door card has no snapshot in the Home screenshot; "Got it" stays 17 sp against the handoff's 28 px.

Test flakes seen across the build (timing, not Plan 9a's code; each passed on a rerun):
- `LightsActionsTest` and `LightsCapabilityTest`: "Timed out waiting for 5000 ms" on DataStore and StateFlow reads.
- `DoorCapabilityTest.theTabAppearsOnceRingIsConnected`.
- `SampleHouseTest.sampleTrueKeepsTheSavedConnectionsAndSampleFalseBringsThemBack` (Plan 22's gate, 2026-11-17: failed once in the full-repo run, passed alone and in a fresh run of the app's tests).
- Plan 22's gate, 2026-11-18, fail only when the machine is busy and pass alone: `MusicSettingsPageTest.connectingByAddressClearsTheFindLine`, `ShoppingSettingsTest.twoAccountsAskWhich`, `MusicCardTest.theCardWatchesOnlyWhileItShows` and `DoorSettingsPageTest.aShorterKeepConfirmsThenAsksAFreshPin`.
- Plan 22's gate, 2026-11-19, the same way: `AppSettingsPageTest.homeLocationRowShowsThePlaceAndOpens`.
- `SonosSystemTest` after a clock jump.
- "Database connection closed" (a Room database closed in teardown while a flow still reads it, wrong thread) in `DoorTabTest`, `PeopleUiTest`, `DoorRecorderTest` and `EventDetailHostTest`.
- `CalendarMigrationTest`.
- A long `java.io.tmpdir` makes Robolectric database paths pass Windows MAX_PATH and fails with SQLITE_CANTOPEN; never set TMP, TEMP or `java.io.tmpdir` for Gradle.

## Plan 9a (Redesign: frame and Home): on the tablet (2026-10-20)

- Density: 240 dpi, 1920 × 1200 landscape, no override. The Units' 1.5 holds.
- Installed the release from the branch with `install -r`; the mapping is kept outside the repo.
- The user: the redesign looks good at the wall. The card slider stays put with the bridge reachable (fault 1b confirmed on a device).
- Covered-camera test: with the camera covered the wall went to sleep (sleep layer and glyph), with the display on, the camera open and Culvery in front. The user skipped the uncovered test and will watch it in use. If the wall stays awake in an empty room, look at the camera's movement check.
- The display was found off at Android level before the install; the user may have pressed the lock button.
- Fault 3 (Plan 6): Home's Music card always showed the Office, because its Bluetooth input reports PLAYING with no track. Fixed in 4f1bde2 and 234877b: an idle Bluetooth or line-in input doesn't count as playing for Home's pick and the tab order (TV audio still counts). Confirmed on the tablet. This likely also explains the emulator's "music stopped after a ring" (see the open item above).

Still open on the tablet:
- A real ring while music plays.
- The night clock in the dark at bedtime: readable from bed, not lighting the room, the glyph findable only on looking.
- The Hue connection lost after the evening sleep: explained, the parental restrictions cut the network at night (see above).

For the end-of-v1 design review:
- An Input group picked as Home's fallback says "Nothing playing" while its button shows Pause.

## Plan 9b (Redesign: the tabs): emulator walk-through (2026-10-20)

1. The four tabs line up: passed.
2. Lights: not checked on the emulator (the AVD couldn't reach the Hue bridge though its network validated); moved to the tablet.
3. Music: passed. Header counts, the card's control row and labelled volume, the rooms chip, and Play last on a quiet room.
4. Door: passed. A fake ring while the tab was open showed NEW and "1 new ring" and kept the rail badge; leaving and coming back cleared the badge and the NEW.
5. The week: passed. One arrow pill, This week past the current week, tinted two-line chips, no legend; pressing empty space shows "+ Add on …" and adds on that day.
6. Multi-day: the sample calendar's Half term shows as one bar across next week (passed). "Day 2 of 3" on Home was not seen: it needs the event's second day. Tests cover it; check on the tablet when a real multi-day event is on. Creating multi-day events is Plan 9c.

Faults found: none.

Test flakes seen during 9b's build, to add to the flakes list under Plan 9a (5 s timeouts and timing; each green on a rerun):
- `DoorRecorderTest.everyNoticeIsHeard`
- `DoorTabTest.tappingTheOpenTabAgainMarksEverythingSeen`
- `CameraAccessTest.aPermissionTakenAwayInAndroidsSettingsIsSeenOnResume`
- `SetupWizardTest.aRestoredWizardAsksForThePinAgain`
- `SpeakersTest.noConnectionOpensNothingUntilOneIsSaved`
- `HueSystemTest.theStreamEndsAtOnceWithAWaitPending` was a test race, not a flake; fixed in the cleanup pass (e37a1dc). It still polls real time with a 5 s cap, so it could fail on a very slow runner.

For the end-of-v1 design review:
- The light theme's week nav pill (surf2 on bg) is nearly invisible.
- A bar running past the week keeps its inset; the handoff stretches it.
- The bar's date_range icon in yellow or lime is faint in light.
- Column outlines and today's ring show through a bar.
- A lone Lights room fills half the width at full height.
- The 63 dp foot under the last Lights row after the pill goes.
- The Door Yesterday label's gaps.
- "1 room" and "1 more room" singulars were added.
- NEW is on rings only; motion isn't tagged.

## Plan 9b (Redesign: the tabs): on the tablet (2026-10-20)

- Installed the release from 470dee5 with `install -r`; the mapping is kept outside the repo.
- The user at the wall found four Lights faults, all fixed and re-installed (release 2220a04), then said "looks great":
  - A: the tray lacked the design's ONE-TAP label with its touch icon (84be81e).
  - B: the tray sat too high. It is now bottom-aligned with the "N of M rooms on" line, which moved every tab's right-hand header content and gave the week's reconnect chip a footer row (cde048a).
  - C: scene chips were cut at the card's edge. They now wrap, scrolling inside the card if they don't fit (7f9fe81).
  - D: off rooms read "1%". The Hue room reports brightness 0 while off; the provider now keeps the average of the room's lights' own levels (2220a04).
- The Lights checks moved here from the emulator walk-through (the AVD couldn't reach the bridge) are covered by the user's look.

Still open on the tablet:
- "Day 2 of 3" on Home: check when a real multi-day event is on.

For the end-of-v1 design review:
- The week's ‹ › pill follows the foot of its sync/Update now row and moves when that row appears.
- The ONE-TAP label uses the 13 sp section style; the handoff converts to 12 sp.
- Nothing shows that a card's chip area scrolls.
- An off room's remembered level can shift after a full read (it becomes the average of all its lights).

Test flakes seen during the fixes (each green on a rerun): `CameraAccessTest`, `DoorRecorderTest`, `BridgesTest`, plus the known `DoorTabTest` and `LightsActionsTest`.

## Plans 9c-1, 9c-1b and 9c-1c: emulator walk-through (2026-10-22)

On `culvery-5` (debug build), driven by Claude with the user watching.
1. Re-checks of what changed in 9c-1 and 9c-1b (the week, toasts, the grey frame, detail chips, the PIN pad, Starts and Ends, clashes, repeats with a span, Check, suggestions): passed, apart from faults 2, 6 and 7 below.
2. Idle close: an untouched editor closes at 2 minutes; an edited one warns at 9:40 and closes at 10.
3. "4th Saturday" and "last Thursday": land on Sat 24 Oct and Thu 29 Oct and nowhere else seen. The week view stops 3 weeks ahead, so the November dates (26 and 28 Nov) weren't seen.
4. Counted series: the detail reads "Every Saturday · 12 times · last on Sat 9 Jan"; Check says "…from 24 Oct to 9 Jan. 12 times in all."
5. Undo offline: the queued series was removed and nothing came back once the sample calendar was online. The emulator's wifi doesn't take the sample calendar offline; the debug offline broadcast does.
6. Undo by another person: refused, "Alex can only change events they created."
7. "Day 2 of 3" on Home: with the date set to Sat 31 Oct, "Half term · Day 2 of 3 · Family". The date was put back.
8. A timed span over midnight: Fri 23 22:00 to Sat 24 01:00 shows "22:00–" on Friday and "until 01:00" on Saturday.
9. Person and Favourites sheets: the wider sheet. Favourites lists the real Sonos favourites; none were tapped.

Faults found:
- Fault 1, some screens are blank for about a second before they fill (the Calendar tab after a restart, Settings › Calendars, Home location, People, Home's Today card). Left for the Home slow-fill check on the tablet below.
- Fault 2, the quick picks offered today after the copied start (16:00) had passed. ecea7c3 starts them tomorrow once a timed start is past the time the editor opened; all-day keeps today. Re-checked at 20:36: Swimming's picks start Thu 29 Oct.
- Fault 6, the keyboard stayed up after leaving the title, over the date grid and over the week once the editor closed. Compose's `hide()` did nothing once focus had cleared. c7279a9 hides it through the window, and a touch on the pane leaves the title before the pane acts on it; 3a73ffa and d91ec64 tidy it (the handler stays keyed, since removing it mid-press cancelled the tap underneath). Re-checked: one tap on a Who card chooses the person and puts the keyboard away.
- Fault 7, with "From before" showing and the keyboard up, the first ✕ only left the title. Gone with fault 6; a9e99fc pins one tap on close asking to discard.

For the end-of-v1 design review:
- Copying a suggestion from a series that is still running makes a duplicate that clashes with itself.
- The toast for an event over several days or past midnight gives no dates or times ("Added Late gig.").
- Undo's refusal reads oddly for an admin, beside the role line "Adult — can add and change any event".
- The clash wording; the lane bar showing dates only; the "Too long" tag staying after the event is shortened again; the Ends grid opening on the end's month.

## Plans 9c-1, 9c-1b and 9c-1c: on the tablet (2026-10-22, evening)

- Release from 145dc7e installed with `install -r` (household kept); mapping in `culvery-notes/mappings/mapping-145dc7e.txt`.
- Doorbell, 2026-10-21: logcat reaches back only to the afternoon of the 22nd and usage stats to 20:49 on the 21st, so the 13:10, 16:20 and 18:03 rings can't be read; the Door tab's history doesn't reach 13:10 either. Lead only: Android keeps the Ring app in standby bucket 40 ("rare") between notifications, lifted to 10 for ten minutes by each one. On Android 11 that shouldn't hold back Ring's high-priority pushes. The 22 Oct 18:07 ring and motion arrived as notifications. Next missed ring: note the minute and read logcat the same day.
- Home's speed, cold start (stop, start, screenshots about every 0.8 s), three runs: splash by 0.2 s; Music's card by 1.5 s; Today filled by 1.3–1.5 s (once still empty at 1.8 s); Lights read "Looking for the lights…" until 2.2, 2.5 and 2.9 s. Home filled by 2.2–2.9 s, the Hue bridge's first read the slowest part. Return from the Calendar tab, three runs: filled in the first frame, about 1 s after the tap command (most of it the command itself).
- Each relaunch shows Android's "App is pinned" dialog; expected without device owner (release.md §6). Stopping Culvery while the lock screen sits behind it lets the lock screen's 5 s timeout put the tablet to sleep; a test artefact, not a fault.
- At the wall (the user, a quick look, not the full Step 3 list): everything seemed fine. The full Step 3 checks are still to do.
- At the wall, 2026-10-23 (the user): the Step 3 checks all passed, done lightly rather than thoroughly; household use is the main testing from here, so faults may still show up there. Fault A didn't recur.

Fault found:
- Fault B (Plan 6, Sonos), Favourites lists "Discover Sonos Radio" and "Trending now", which do nothing when tapped. **Fixed 2026-10-23:** they are Sonos Radio shortcuts with no link to play, now left out.

## From Plans 9c-1b and 9c-1c
- **Choosing the destination calendar per event:** every new event still goes to the household's one destination calendar.
- **Skipping one date of a series** from the event's details.
- **An undone create whose drain delete is lost on restart:** `UndoneKeys` lives in memory, so after a restart the create can still land; if it does, its title is remembered too. Related (final review M2): an Undo that races a drain create landing in the same moment leaves the event on the week until the next sync, and the key stays in `UndoneKeys` until restart.
- **Home slow to fill:** cold start 2.2–2.9 s to Home filled on the tablet, the Hue bridge's first read the slowest part (Task 16, above); the return from the Calendar tab is quick. Decide whether Lights should show its last known rooms while it connects.
- **Hiding a calendar can hide a title another visible calendar still has** (final review M1): hiding folds nothing back, so a title supplied by the hidden calendar's event drops out of "From before" until the visible calendar's event next changes or the next full sync. Re-supply on hide, as `forget` does. **Fixed 2026-10-23.**
- **A phone's counted series is expanded in full** on every detail update (final review M3, `Repeats.kt:28`); cap it or work out the last date directly.
- **End-of-v1 design review:** 9c-1b's notes (the plan's "Notes for the end-of-v1 design review" and the ledger's "provisional for the design review" lines) and this plan's (the walk-through list above; the ledger's copy at `culvery-notes/sdd-ledger-plan-9c1c.md`).

## Left out of Plan 9c-1c on purpose (2026-10-22)
- **Choosing the destination calendar per event:** an event still saves to the household's one destination calendar. Picking another calendar for one event is a later change.
- **A year-long fetch of past events:** the tablet still keeps about a day of past events. Title suggestions use a remembered list that sync builds up over time, so "From before" starts sparse and fills in over the following weeks.

## Plan 9c-2 (Redesign: the wizard and Settings): emulator walk-through (2026-10-23)
- **The wizard** was walked from cleared app data and is fine. It was a light pass by the user; the duplicate-name and taken-colour checks were not reported one by one.
- **Settings** are fine: the list panel, the titles, People and its sheet, Calendars, the slider rows on Door, Display and Music, and the closing ring.
- **Home location** with Wi-Fi and data off: the reason shows under the field, with no red ring.
- **"Use for new events"** can't show with the sample calendars, because the only writable one is the main calendar. Check it on the tablet with real calendars.
- **Not tried with TalkBack:** focus moving to a refused field in the person sheet, and "N towns found" being spoken from the collapsed status line. Check both on the tablet.
- **No faults.**

## Plan 9c-2 and the Sonos and calendar fixes: on the tablet (2026-10-23)
- **The release from 85c49493** (9c-2 plus the fixes branch) is installed with `install -r`. The mapping is at `culvery-notes/mappings/mapping-85c4949.txt`.
- **The user found it all good:** Settings, Sonos Favourites without the two shortcuts, and the playlists showing and playing in a room. The logs show no Culvery errors; the one native crash was Google Play services' zygote.
- **Not tried (TalkBack was off):**
  - focus moving to a refused section of the person sheet, and whether its line is spoken twice;
  - TalkBack on a locked role row or a taken swatch;
  - "N towns found" spoken from Home location's status line.
  The user will raise them if they show in use.
- **Not tried either:** "Use for new events" with real calendars, and a new Sonos playlist appearing on the next open.

## Left out of Plan 9c-2 on purpose (2026-10-23)
- **Settings › Calendars keeps "Family"** for the household's calendars; "Family" or "Everyone" is for the design review.
- **The calendar editor's title field keeps its own ring:** folding it into the shared text field's error ring is deferred.
- **A colour the editor refuses names "someone else":** the sheet's list of taken colours is the one it opened with, so a colour taken since then has no owner's name. Building the list from the live household instead is a later change.
- **The Home location field never turns red** for a failed search, and the Hue address field never does for a failed connect: they show the reason under the field, because the text isn't wrong.

## From Plan 9c-2
- **End-of-v1 design review:**
  - people rows' names at 18 sp, not the handoff's 19;
  - 35 dp under a page title;
  - Show's group width and the person pill's gap, read from 5c;
  - the Set PIN pill clipped by a few px at the sheet's scroll edge on an 800 dp screen;
  - "When the doorbell rings, lower music to" wrapping to two lines;
  - the Repeats rows a few dp taller, taking the radio row's sizes;
  - the person pill on Settings › Calendars is capped at 140 dp, which leaves a calendar's name about 27 dp at font 1.3 in the wizard column.
- **Sonos playlists:** the sheet removes duplicate favourites using the favourites read just before. It relies on that order, which `MusicActions` keeps.

## Left out of Plan 10 (the Shopping list) on purpose (2026-10-23)
- **Who added an item:** Google Tasks doesn't record it, so there is no "added by" label and no "added from phones" footer on Home's card.
- **Todoist:** Google Tasks is first, behind a provider seam so Todoist can replace it.
- **Waitrose:** no link; the house's shop rules are judgement calls.
- **The One-tap tray:** not built; Shopping is widened into its space in Home's utility row until it exists.
- **Quantities, prices, aisles, categories, more than one list:** not in v1.

## Plan 10 (The Shopping list): emulator walk-through (2026-10-23)
- **All nine steps work:** adding, suggestions and favourites, ticking with Undo, a tick then an add of the same item, Forget, Home's card with "+n more · Open Shopping", a phone's add within the minute's check, Stop using, and Clear suggestions.
- **Fixed at e9c1d5de:**
  - Forget, Clear, Stop and turning on all showed "Enter your PIN to connect calendars and services." Forget and Clear now have their own permission and say "…to forget Butter" and "…to clear suggestions";
  - adds past the limit were refused without a word, and the next item was typed onto the end of the box. The limit is now 3 a second and 60 a minute, with "Adding too fast. Wait a moment, then add {item} again.";
  - the per-second toast can't be reached through adb, so only the unit test shows it.
- **Notes, for the tablet or the design review:**
  - a ticked item shows as a favourite chip while it is still struck in the list;
  - an undone item comes back at the top of the list. Check whether Google Tasks does the same;
  - when a ticked item leaves, about a second later, the rows move up, so a quick second tap can land on the wrong item;
  - with the keyboard up, the toast covers the chip row, and the keyboard covers most of the list;
  - Home's card on its own splits 16 items 15 and 1, and the tab splits 4 items 2/2/0;
  - the one-frame flicker under "To watch" below was not seen.

## Plan 10 (The Shopping list): on the tablet (2026-10-23, evening)
- **The release from 511b3758** is installed with `install -r`. The mapping is at `culvery-notes/mappings/mapping-511b375.txt`.
- **The user found it all good:** turning it on with Google's Tasks permission, adds and ticks both ways between the wall and a phone, Undo reaching the phone, an add made offline reaching the phone once back online, the Disconnect question naming Shopping, the favourites, and Lights and Music side by side.
- **One fault:** the keyboard is hard to dismiss on the tablet.
- **The log scan** (2026-10-26, the log reaching back to 2026-10-23 14:31): no lines under GoogleTasks, ShoppingSync or ShoppingChecks, since a release logs only warnings and errors, and no item text anywhere in the log.

## Plan 10 (The Shopping list): after the tablet (2026-10-26)
- **The keyboard fault is fixed** at 0ac43289: a touch outside the add box, or Done on an empty box, closes the keyboard; Add and Done with text keep it up for the next item.
- **The final review** (With fixes; no item lost or doubled) found two Important faults, fixed at the user's word:
  - an add Google refuses stalled the queue without a word. Now the tab, card and Settings say "Google Tasks refused one item. Tick it off on the list to send the rest.", and ticking it off (after its 8-second Undo) sends the rest;
  - each minute's check held the lock across its reads, so with the internet down but Wi-Fi up, taps waited seconds. Reads now go without the lock and are kept only if nothing was sent meanwhile.
- **Also fixed:** queued changes go as soon as a check reaches Google again; an item a phone ticked no longer comes back on the wall; the account email stays out of `toString`.
- **Declined:** an internal constructor for `GoogleService`, so the log allow-list's names are enforced rather than promised (both call sites pass fixed names).
- **Merged to main** at 91f4054b (fast-forward, not pushed); the gate and the convention tests pass on main. The release is on the tablet with `install -r`; the mapping is at `culvery-notes/mappings/mapping-91f4054.txt`. Not yet checked there: the keyboard fix and a refused add's line.

## From Plan 10
- **End-of-v1 design review:**
  - Home's Shopping rows are the handoff's 31 dp, under the house's 48 dp touch height (the row is the target);
  - the Undo strip is the house toast, bottom-centre, not a strip across the tab's foot;
  - the chip row never wraps; chips that don't fit are left off;
  - Home's card shows "{n} items", with no "added from phones" footer;
  - Lights and Music at 343 × 212 dp side by side, against their 701 × 285.5 dp look without Shopping;
  - Lights squeezed in that row with a problem line: its gaps drop, the line is one line ending in "…", and the slider sits about 1 px above Holiday mode;
  - the card's + is drawn at 48 dp, as on Lights and Music, not the handoff's 40 dp in a 48 dp tap;
  - Settings › Shopping says "Not updated yet" before the first read, and shows "Allow Google Tasks in Settings › Shopping" on that page itself.
- **To watch:** a row added on the wall may vanish for one frame as Google answers (two Room flows); check on the walk-through before fixing.
- **Ideas the simplify left out** (each would redesign tested behaviour): one persisted "ticked" table in place of the add's exclusions, the pass's tick set and the sent-adds memory; backoff kept on the connection instead of per row; skipping a list check when the last one was under 15 s ago.

## Plan 11a (Home Assistant, the hoover, the heating link): emulator walk-through (2026-10-26 and 27)
- **Work:** Home without a link; linking (a public `http://` address, an unreachable one, a bad token, then the real address and token behind the Admin PIN; "Linked.", the token field emptied, the hoover and thermostat picked, the thermostat line); the tray beside Shopping and, with Shopping off, at the row's left, with "Docked · {n}%" and the row's spoken labels (read from the accessibility tree, not TalkBack); a Child's PIN refused for Start; the offline line and recovery without a tap (the AVD's network off, not Home Assistant stopped); a deleted token on Home and Settings, and a new one linking again; None for the hoover removing the tray, and choosing it again bringing it back.
- **Not run, by the user's ruling:** the hoover was never started, so an Adult's Start, "Starting…", "Cleaning", "Going home" and the dock return are unchecked, and the capture has no Start or return in it. The vacuum reported only `docked`.
- **The capture** (`culvery-notes/ha-capture.txt`, no Start): every entity id and friendly name redacted; no address or token in it.
- **Fixed:**
  - Home's hoover row cut the token line at two lines; a problem line now wraps in full (08ad2dd1);
  - Settings › Other integrations showed the token line three times and sent you to the page you were on; it now says it once, "…Paste a new one below, then Check.", and the device sections don't repeat a link-wide problem (26f82647, aea2af9c). The spec's sentence stays on Home.
- **Not reproduced:** a slow "Can't reach" line and the keyboard reopening after Check. Both were adb taps landing on the keyboard, which Escape doesn't close; the line shows about 4.5 s after Check.
- **Left on the AVD:** the Home Assistant link with a live Culvery token (Settings has no way to remove a link). The token stays: the tablet uses it too (the user, 2026-10-27).

## Plan 11a (Home Assistant, the hoover, the heating link): on the tablet (2026-10-27)
- **Installed:** the release from a0c5b956 (mapping `culvery-notes/mappings/mapping-a0c5b95.txt`). The install closed Culvery and the tablet went to Samsung's launcher, so Culvery isn't the home app at the moment.
- **Work:** linking with the address and a token behind the Admin PIN; the hoover and thermostat picked; the thermostat line matches the Nest app; Home's tray beside Shopping with "Docked · 100%" and Start.
- **Not run, by the user's ruling:** Start from the wall, and the row following the hoover off the dock and back. Still unchecked anywhere, along with the cleaning and returning states the fixtures keep from before the capture.
- **The log scan:** the Home Assistant tags wrote nothing (a release logs only warnings and errors, and there were none). The whole log, 37,807 lines, has no address, token or device name in it.
- **Fixtures:** rewritten from the emulator's capture (a0c5b956). The household's vacuum has no `battery_level` attribute; its battery is the separate sensor, which is what the app reads.

## Plan 11b (Holiday mode): emulator walk-through (2026-10-27)
- **Set-up:** the debug build from 7544e223, installed with `-r`. The AVD has no Home Assistant link, so Eco and the hoover are never among the steps; Hue is linked but out of reach from the AVD. Airplane mode was on from turning on to turning off (the user's ruling), so no lights could change, and off again at the end.
- **Work:**
  - the Lights tab's button reads "Holiday lights";
  - the tile first in the One-tap tray;
  - a fresh PIN asked with Alex signed in; a Child's PIN refused ("That PIN can't do this. Ask a grown-up."); an Adult's opens the sheet;
  - the sheet with no multi-day event (tomorrow chosen, "Pick the day you're back.") and with a 27–31 Oct all-day event ("From the calendar: Cornwall, ends Saturday.", Saturday 31 October);
  - Change date: today and before can't be picked, 25 January (90 days) is the last day;
  - the steps listed: Holiday lights, the doorbell, the screen;
  - turning on: the screen dark at once, black with no clock; a tap wakes it; the tile ON with "Back Sat 31 Oct" and the lights' offline line under it;
  - a ring recorded with no card and the rail badge counting it;
  - the clock moved to Friday 10:00 and Saturday 00:01: still on, nothing run (no hoover or Eco step without a link); at night the screen sleeps black, never the night clock;
  - turning off with an Adult's PIN: the tile back to plain, no line (Holiday lights never came on), the record cleared on disk, a ring raising the card again.
- **Not seen:** "Turning on…" (offline, the run ends at once); Settings › Lights' Holiday lights section (shown only with a paired bridge); the hoover at 10:00 and Eco off at 00:01 against a real link (unit-tested); the chime.
- **Debug clock only, not a fault:** moving the clock back from Saturday 00:05 to the real time left the door recording only and Today missing its later events until the app restarted. Holiday mode on and off with the clock left alone brought the card back, so it's the clock jumping back, which only the debug offset does.
- **As intended (the user, 2026-10-27):** after about 20 minutes idle with the sheet open, the screen dimmed, the sheet closed and Sam was signed out, as other sheets do.
- **Shell rings:** "There is a ring at your Front Door" reads as an unknown alert (still recorded); "Someone is at your Front Door" reads as a ring.

## Plan 11b (Holiday mode): on the tablet (2026-10-27)
- **Installed:** the release from f4ea65e8 with `-r` (mapping `culvery-notes/mappings/mapping-f4ea65e.txt`); Culvery came back in front, pinned.
- **Smoke test only (the user's ruling):** Holiday mode was not turned on, so the lights, Eco, the hoover at 10:00, Eco off at 00:01 and the quiet doorbell are unchecked on the tablet. The first real holiday is the check, alongside the Away check below.
- **Seen:** the Holiday tile first in the tray above the hoover row; tapping it asks for a PIN "to turn Holiday mode on and off" (cancelled); the Lights tab and Home card read "Holiday lights · Off".
- **The log scan:** no crash or ANR since the install; the Holiday and door tags wrote nothing (a release logs only warnings and errors); Culvery's lines hold no address, date, name or event title. The log is kept in `culvery-notes/plan11b-tablet-log.txt`.

## From Plan 11b
- **End-of-v1 design review:** the mode tile's size against the handoff; the sheet's layout against the mockup; no way out of the date grid without picking a day; "Pick the day you're back." stays after a day is picked; the tile and sheet colours are provisional.

## From Plan 11a
- **End-of-v1 design review:**
  - the tray's edge at 1 dp (the header tray's), not 2 px;
  - one row at the tray's top, the rest empty until 11b;
  - the utility row's right part empty when there's no Shopping;
  - Coming up gives way to the tray;
  - the hoover row's status wraps to two lines (a problem line in full);
  - the Start pill at the house's 48 dp, not 36.
- **The first time Holiday mode is used** (spec §2 decision 13, §8.2.1): Home/Away Assist stays on for now. After the back day, read Home Assistant's history for the thermostat: did Assist put Eco back after Culvery cleared it at 00:01? If it did, the user decides between turning Assist off and Culvery doing more.
- **For the 11b plan (from the final review, 2026-10-27):** `start()` returns NotStarted for an already-cleaning, gone or unavailable vacuum (M2); `HomeAssistant.link` is null until the DataStore loads, so a call at app start reads as not linked (M3); `calling` throws TOKEN_REFUSED with no link saved (M4).
- **Small, from the fix wave's re-review:** with the socket live, a failed list read on Settings shows each device's "has no…" text instead of the can't-reach line; a refused token or block after one good read during a confirm ends as NotConfirmed (the link problem is still recorded); every followed id counts as live once any socket event arrives; no test of a failed read before Start while the socket is down.
- **The PIN pad's reason when Shopping is turned off:** "Stop using the sample list" asks for a PIN "to connect calendars and services", though it disconnects. Older than Plan 11a; a one-line copy change.

## Plan 12 (smart plugs): the revision's walk-through (2026-10-28)
- **Set-up:** the debug build of the revision on the emulator, linked to Home Assistant with one TP-Link plug.
- **Work:**
  - the stored plug choices kept their shape across the upgrade;
  - Settings › Other integrations lists only the TP-Link plug, main switch only; hiding and showing it keeps Holiday's choice;
  - the Plugs tab's row and Edit chips work; Edit ends after 2 idle minutes;
  - with the user's go, the plug switched off and back on through the PIN; "Switching…" shows only after the PIN; a Child's PIN is refused;
  - during a Home Assistant restart the row read "Can't reach Home Assistant", then On, and never gone;
  - offline: no switch button; Holiday on and off gave the heating line only, stored no plug run, and nothing was retried back online;
  - TalkBack reads each row and each Settings switch once, with the plug's name;
  - the captures hold no names or ids; power readings are blank.
- **Fixed after the walk-through:** the registry was read 5 times in about 20 seconds of tab and Settings use; a reconnect now skips the read when the last good one is under 5 minutes old.
- **For the end-of-v1 design review:**
  - "Checking…" was never seen on the device (Home Assistant came back with the plug loaded); unit-tested;
  - the Settings Plugs section sits tight under the thermostat line, and plug names show as upper-case labels;
  - the plug read "On · 0 W" all session, probably idle; check against a working load;
  - a tap on a plug while a mode is switching it (up to 30 seconds) does nothing and says nothing; a toast or the row's "Switching…" would tell the family (final review, 2026-10-29).
- **Known, from the final review (2026-10-29):** if a mode's own switch hasn't confirmed and someone switches the plug by hand to the mode's state before the 5-minute retry, ending the mode puts it back over their switch. The plug's state alone can't tell their switch from the mode's late one; a narrow window, left as it is.

## Plan 12 (smart plugs): on the tablet (2026-10-28)
- **Installed:** the release from be27f7d8 with `-r` (mapping `culvery-notes/mappings/mapping-be27f7d.txt`). The tablet came back on its home screen; Culvery was opened again and is in front, not pinned (it pins only with setup complete and the kiosk not exited, so the kiosk was probably exited earlier; left as it was).
- **Seen:** the user showed the plug in Settings › Other integrations; the Plugs tab appeared on the rail; one plug, off, matching the Tapo app (its evening schedule); header "0 of 1 on · Home Assistant"; Holiday on Ignore; no padlock.
- **Not checked (the user's ruling):** the watts against the Tapo app (the plug was off, and switching it wasn't wanted); switching from the tablet; the router plug (not discoverable yet). Holiday mode with plugs waits for its first real use (spec §8.3).
- **The log scan:** no crash or ANR since the install; the plug, Holiday and capture tags wrote nothing (a release logs only warnings and errors); Culvery's lines hold no plug id, name, address or token. The logs are kept in `culvery-notes/plan12-tablet-log.txt` and `plan12-tablet-pid-log.txt`.
- **From main (2026-10-29):** the release from the merged main at 136d5080 installed with `-r` (mapping `culvery-notes/mappings/mapping-136d508.txt`); Culvery opened again from the home screen, still not pinned. The Plugs tab: one plug, on (its morning schedule), "1 of 1 on · Home Assistant", Holiday on Ignore. No crash or ANR.

## Adding a Tapo plug to Home Assistant (2026-10-29)
Newer Tapo firmware uses TP-Link's TPAP sign-in, which Home Assistant's TP-Link integration can't do yet. What worked for two new P100s:
1. **Third-Party Compatibility on** in the Tapo app (Me › Third-Party Services) before setting the plug up. Without it, Home Assistant says "Unsupported device … encrypt_type='TPAP'".
2. **Factory reset** if Home Assistant then rejects the right email and password: hold the button about 5 seconds until the light blinks amber quickly, remove the plug from the Tapo app, and set it up again with compatibility already on. Turning compatibility on after setup, or power-cycling, left the plug with sign-in details Home Assistant couldn't use. A reset keeps the firmware.
3. **Add by IP address** in Home Assistant (Add Integration › TP-Link Smart Home) rather than from discovery, with the Tapo account's email exactly as registered.
4. **Keep the firmware:** decline Tapo app updates on plugs that work; Tapo can't go back to older firmware.
5. **Culvery:** open Settings › Other integrations and show the plug. If it isn't listed yet, close and reopen the screen once Home Assistant has finished adding it.
- **Not used:** HACS Tapo integrations (the main one fails on TPAP too, and Culvery only lists plugs from the built-in TP-Link integration).
- **For the next plug bought:** a Matter "M" model or a Kasa plug avoids TPAP; Matter would need Culvery to list plugs from the Matter integration.

## Plan 13 (Party mode): emulator walk-through (2026-10-29)
- **Set-up:** the debug build of c9c71c2c on the emulator. It had real Sonos and Hue connections saved, so the walk-through ran on the debug sample house only. Step 12 ran in airplane mode, so the real plug (Off in Holiday's column) and the Nest weren't touched; the hoover stayed docked.
- **Worked:**
  - Settings › Party mode: music pick, a speaker switched off and on again, a scene for one room, the plugs line;
  - the Plugs tab's "Party mode" column, with Edit offering Ignore / On / Off; real plugs left on Ignore;
  - the tile: a Child's PIN refused; the sheet lists the music and the scene; Cancel changes nothing;
  - on: the sample speakers grouped and played; the scene came on; the tile read "On";
  - off: the group broke back up and stopped; the room went back; no line;
  - hand changes: a regroup left the music alone at turn-off; a changed scene left the room alone;
  - the samples down: the music and lights lines on turn-on; the off lines on turn-off, gone after 10 minutes;
  - nothing chosen: the "nothing to do yet" line; it turns on and off;
  - a force-stop mid-party: the tile still reads "On" after reopening;
  - each mode refuses while the other is on, with its line and no PIN pad.
- **Faults, fixed in a639e6cd and re-checked on the emulator:**
  - the hoover's tile sat between Holiday's and Party's; Party's now comes straight after Holiday's;
  - "Turn Party mode off first." came back under Holiday's tile each time Party turned on again, with no tap; a refusal is now forgotten once the other mode is off.
- **Not faults:**
  - no off lines when the turn-on changed nothing;
  - the put-back after a restart can't be seen on the samples, which live in memory and reset on a force-stop; unit-tested.
- **Side effect:** switching the samples on and off clears Lights' main room, left-out rooms and Holiday lights in the emulator's debug data.

## Plan 13 (Party mode): on the tablet (2026-10-29)
- **Installed:** the release from dd73cc2a (branch plan-13-party-mode) with `-r` (mapping `culvery-notes/mappings/mapping-dd73cc2.txt`). Culvery was opened from the launcher and pinned itself; Android's "App is pinned" notice was dismissed with OK.
- **Seen:** the One-tap tray shows Holiday mode, then Party mode ("Off"), then the hoover.
- **Not done yet:** Settings › Party mode against the household's real speakers, rooms and scenes (read-only, with the user); a real party run (only on the user's go), which also checks the speakers' regroup timing and a coordinator that already leads others.
- **The log scan:** no crash or ANR; the Party, Holiday, music and lights tags wrote nothing (a release logs only warnings and errors).
- **From main (2026-10-29):** merged with `--ff-only` at cbad52aa, the gate green on main; the release installed with `-r` (mapping `culvery-notes/mappings/mapping-cbad52a.txt`). Culvery is running and in front, but the tablet's screen went off after the install and sits on Android's lock screen; it wasn't unlocked. No crash or ANR; the Party tags wrote nothing.

## Plan 13 (Party mode): left for later (final review, 2026-10-29)
- **End-of-v1 design review:** signed off by the user (2026-11-03).
- **For the first real party:** how long the speakers take to show a regroup; how a speaker that already leads others behaves when it joins; whether the stricter settle in grouping costs time.
- **Known, small:**
  - a speaker group that held a party room and a room left out of the party goes back whole, undoing a hand change made during the party to the left-out room;
  - speaker groups waiting to go back have no age limit, so if Sonos stays unreachable for days they go back days late;
  - the off sheet says "Put the plugs back as they were." when Party's plugs step switched nothing (`leave` then does nothing);
  - Settings › Party mode's fallback says "Hue didn't do that" where Music's says it can't reach Sonos (no real path reaches it);
  - a speaker that doesn't answer reads as paused, so turning off leaves the party music as changed by hand;
  - a music start that fails puts the groups back and drops that put-back's result quietly;
  - spec §4.2 step 2 should say a room that was off goes back off before the remembered scene is tried.

## Plan 14 stage 1 (Halloween): on the tablet (2026-10-29)
- **Installed:** the release from dded360e (branch plan-14-seasonal-themes) with `-r` (mapping `culvery-notes/mappings/mapping-dded360.txt`). Halloween shows by the date: pumpkin mark, Creepster clock, cobweb on Today, moon and bats in Home's header band.
- **Seen with the user:** the look reads as finished across the room; the haunted organ plays from Settings › Door › Play chime with "Follow the theme" and sounds right.
- **The bats' cost:** awake on Home, 632 frames in 48 s (about 13 fps); 50th percentile 19 ms, 90th 21 ms, 99th 65 ms, against a 16 ms aim for the 90th. Most frames count as "slow issue draw commands", which suggests more than the sky is redrawn each step. GPU 90th percentile 9 ms. Asleep (display off), no frames in 30 s. Left for after stage 2: a frame of 20 ms at 13 fps doesn't stutter, and the heat log stayed at thermal 0, battery 23.6 °C.
- **The log scan:** no crash or ANR; no placeholders or addresses.
- **Known:** a ring just after a restart, before the household clock is read, plays the classic chime even during Halloween; never silence.
- **The bats' cost, fixed (2026-10-30):** each sky step made the tablet replay all of Home's drawing. Home now sits in its own cached layer and the sky is sized to the header band. The release from 7434ef82, installed with `-r` (mapping `culvery-notes/mappings/mapping-7434ef8.txt`), gave 733 frames in 60 s; 50th percentile 9 ms, 90th 11 ms, 99th 16 ms; janky frames 1.5% (from 55%); slow issue draw commands 7 (from 324); GPU 90th percentile 6 ms. Day Halloween looked right on the tablet after it. Heat log at thermal 0, battery 26.7 °C; no crash. The rail and status bar still redraw on each step; not worth a layer at these numbers.

## Plan 14 (seasonal themes): from main (2026-10-30)
- Merged with `--ff-only` at 7de2c7b4, the gate green on main; the release installed with `-r` (mapping `culvery-notes/mappings/mapping-7de2c7b.txt`). Culvery pinned itself and Android's "App is pinned" notice was dismissed with OK. Halloween shows by its dates; no crash; heat log at thermal 0. Not pushed.

## Plan 14 (seasonal themes): not in this build, on purpose (2026-10-30)
- **For the Christmas plan:** the doorbell sound as part of a theme's look (today it's the Haunted organ's own choice in Settings › Door); the big clock's colour in the look (Home picks the accent); the sky choosing its own part of the header; other cards taking a theme's corner art (only Today does).
- **End-of-v1 design review:** Halloween signed off by the user (2026-11-03).
- **By design (spec):** themes change the tablet only, never lights, plugs or speakers; the night clock stays as it is; no "never show" switch; a preview is the only manual way in, and it ends at midnight.

## Plan 14 (seasonal themes): emulator walk-through (2026-10-30)
- **Set-up:** the debug build of 269bb2bb on `culvery-5` with `install -r`, airplane mode on and the debug sample house; the debug sample Admin PIN for Settings. Airplane mode doesn't survive a restart (the emulator boots from its saved snapshot), so turn it on again each time.
- **Worked:**
  - Halloween by day and by night (status bar preview): Home, every tab, New event, the PIN pad and Settings in Halloween's colours; the emulator matched the screenshot baselines;
  - the pumpkin, the cobweb, the moon and drifting bats; the Creepster clock; the header still from 10:39 to 10:40;
  - the night clock (15:00–15:30 on this emulator) unchanged, no frames drawn;
  - the bats still under the PIN pad and Settings (0 frames) and with animations off (0 frames), drifting again when animations came back (about 11 fps);
  - outside the dates (the clock moved to 23:58 on 31 Oct): at 00:00 on 1 November Home was Culvery's own look again, with no restart;
  - Preview Halloween outside the dates: "Showing now. It ends at midnight.", Halloween at once, Play chime played the organ (88,200 frames, the organ's length); off: the classic chime (70,560 frames); on again and the clock past midnight: it ended and the switch read off;
  - Settings › Display's dates: 20 Oct – 2 Nov saved; 31 Oct then 24 Oct refused with its line and Save off; "Put back 24 Oct – 31 Oct"; "Next: Halloween from 24 October" outside the dates;
  - Settings › Door: Classic chime, Haunted organ and Follow the theme each played the right sound.
- **Fault, fixed in ca286883 and re-checked on the emulator:** the dates sheet opened on next year's month (October 2027 during Halloween 2026) with nothing picked. It now opens on the saved dates' month, this year's while they're running or still to come, with them picked.
- **Not checked:** a sample ring. The debug build has no way to fake a Ring press (the listener takes Ring's own notifications); the ring path is unit-tested, and the first real ring during Halloween is the live check.
- **Notes:**
  - the tablet's own blue light filter is on (scheduled), and Samsung screenshots include it, so the tablet's colours read warmer than the app draws them;
  - Settings' Close took a tap near its left edge but not its middle; see "Lost taps" below;
  - Android's screen dump hangs while the bats drift (it waits for a still screen), so the walk-through used screenshots only.

## Plan 14 (seasonal themes): left for later (final review, 2026-10-30)
- **End-of-v1 design review:** Halloween signed off by the user (2026-11-03).
- **For the Christmas plan:** a range starting 29 February starts on 1 March in common years, but "Next:" and the dates sheet say 28 February, and saving unchanged rewrites the start to 28 Feb. Only reachable by picking 29 Feb. **Fixed in Plan 21 (2026-11-11).**
- **Known, small:** on a cold start the default dates apply for a few milliseconds before the settings are read. A household that moved Halloween could see a flash, and a ring in that moment would play the organ. Leave it unless it shows on the tablet.
- **The plan against the code:** the bats cross in 45 s in 2 lanes (the plan said 90 s and 4 lanes), from the Task 9 ruling that moved the sky into the header band.

## Plan 15a (review: small screen changes): emulator walk-through (2026-10-30)
- **Worked:** Home's tray as a grid with the Scene pill; the Calendar's 8 weeks and Settings › Calendars' "Weeks ahead in the Calendar"; Door's Clear history and "Keep door history for" with the shorter-keep confirm; Lights and plugs on one tab. Plug tiles can't show on the AVD (Home Assistant isn't linked there), so they were checked in screenshots only.
- **Faults, fixed in 0c5afe11 and re-checked:** long plug names wrapped beside the pill (the pill now sits under the name at the bottom right); the Party sheet's nothing-to-do line pointed at plug choices that can't be set yet.
- **Left for 15b:** Settings' Close overlaps Tablet lock (fault 3).
- **State left on the AVD:** Door keeps 7 days; Calendar weeks 8 (the tap back to 8 wasn't checked); Halloween 24–31 Oct; the night clock still 15:00–15:30.

## Plan 15a (review: small screen changes): on the tablet and from main (2026-10-30)
- Merged with `--ff-only` at 0c5afe11; the release installed with `-r` (mapping `culvery-notes/mappings/mapping-0c5afe1.txt`), no DebugClock. Culvery pinned itself.
- **Seen, nothing switched:** the Lights tab's plug section under the rooms: four tiles with the name over the state and the pill at the bottom right, the padlock above one plug's pill, and an unreachable plug reading "Can't reach this plug." with no pill.
- **The log scan:** no crash or ANR; only the install restart and a heat line at thermal 0.
- Not pushed.

## Plan 15a (review: small screen changes): left for later (2026-10-30)
- **For 15b:** in a plugs-only house the plugs copy still says "Lights tab"; Settings' Close overlaps Tablet lock.
- **Door:** the Door tab loads every stored event, not only those it shows; `DoorSettings.prefs`' `.catch` ends the flow, so the keep-change collector stops after one read failure; `DoorStore`'s `keepFrom` parameter shadows the top-level `keepFrom()`; dates use `Locale.UK` "EEE d MMM", which may print "Sept" on newer Android (check in September).
- **Calendar:** `rememberWeekShown` clamps in a `SideEffect`, so › stays enabled for one frame after the weeks shrink; `WeekViewState.maxWeeksAhead` defaults to 8 and should be required; no test of the editor's beyond-the-weeks toast at 4 weeks; `WEEKS_AHEAD` is a public const in an internal file; the weeks rows show in Settings › Calendars only once a calendar is connected, not in the wizard step.
- **Home and Lights:** `HhTrayGrid` has no guard for more than three rows, and `TrayRows` can go negative under two gaps; `LightsCard` takes all of `HouseActions` but uses only All off; `plugsSummary` joins every section's summary, not only shown ones; a section's watch starts even when none is shown; no host-level plugs-only test.
- **Tests:** Door and Lights UI tests with 5 s waits time out now and then under the full gate's load (DoorTabTest, DoorSettingsPageTest, DoorRecorderTest, LightsCapabilityTest); they pass on re-runs.

## Plan 15b (Settings and Modes): emulator walk-through (2026-11-03)
- **Rulings, built and re-checked on the emulator:**
  - Turn on now sits at the right end of a mode page's title row.
  - Holiday's sheet matches its page: no lights line without chosen Hue automations, and the same heating, hoover and doorbell lines.
  - A tray tile's refusal line runs full width under its row.
  - Inline confirm cards (Delete mode, Disconnect) scroll themselves into view.
  - PLUGS gets an empty-state line and the usual section gap. When Home Assistant offers no plug, the line says where to show one first.
  - A saved light row opens the light choice with its current choice picked.
  - Holiday's page: LIGHTS WHILE AWAY keeps only the Hue part, and heating, hoover and doorbell go under ALSO WHILE AWAY.
  - The tray's row gap equals its column gap, and empty rows close up at the top.
  - Music says "20% of its volume".
- **Kept as they were:** the Speakers sub-label; tap-then-explain on Turn on now and Delete mode.
- **Dropped:** F1 and F2 (the page scroll was the user's own touch); the "Party mode" label flash (not real, since Modes has no tab).

## Plan 15b (Settings and Modes): on the tablet (2026-11-03)
- **Installed:** the release from 005005f8 with `-r` (mapping `culvery-notes/mappings/mapping-005005f.txt`), no DebugClock.
- **Approved:** Taekwondo (the screen stays awake); Party mode's plugs after the move; the tray.
- **Taekwondo, changed after the check (20312986):**
  - The description always shows as text.
  - Detailed mode reads the Korean name, then the English name and the description in English. Its switch says "Also reads the English name and description aloud."
  - With no Korean voice, the screen says how to install one. The tablet has none yet, so it reads the romanised names in an English voice.
- **Doorbell ring during a Taekwondo run, fault:**
  - The ring was recorded in the Door tab at 11:39, but no door card showed, so nothing stopped the run.
  - Logcat: Culvery was in front; no record or alert warnings. The user says it wasn't night and Holiday was off.
  - 25654dfc logs a warning naming why a ring got no card (not in front, night or not known yet, Holiday on, or a repeat of a ring already recorded). Its release is on the tablet (mapping `mapping-25654df.txt`).
  - **Still to do:** ring during a run and read the tablet's log at that time.

## Plan 15b (Settings and Modes): from main (2026-11-03)
- Merged with `--ff-only` at 25654dfc and pushed, with 15a. The tablet runs this release.

## Plan 15b (Settings and Modes): left for later (final review, 2026-11-03)
- **For the end-of-v1 design review:**
  - The nothing-to-do line uses the danger colour.
  - A light chip's fill matches its row's.
  - Section labels sit 7 dp under the row above.
  - "HOME ASSISTANT" repeats the page title.
  - The Modes and module screenshot rigs draw different gaps and label sizes from Settings.
  - Mia's "can only look" line takes 3 lines at half width.
  - The "no Korean voice" line is red-tinted.
- **Modes, known, small:**
  - A plug locked between a no-PIN tap and `begin` is left out with no line, and the house test pins a fake line (M1).
  - A stored mode's turn-off isn't bound to the mode tapped (M3).
  - The wall's turn-off checks the PIN before `leave`, with no lock between (M4).
  - A mode page's "Needs a PIN" doesn't show a held locked plug (M5).
  - After the move, an off Party record with speakers still waiting has no tile for its line (M7).
  - With no Holiday module, the shelf still keeps a place for Holiday (M8).
  - "Turn {mode} off first." shows while the record is unread.
  - "Show on Home" flickers off while its place loads.
  - A plug locked later never saves needsPin.
  - Plugs are read twice, so a failure is logged twice.
  - A wall `begin` refusal is swallowed by `ModePlugs.attempt`.
  - A turn-on before the first tick skips other modes' leftover plug runs.
  - The shelf's upstream throwing past `retryWithBackoff` leaves the room null for good.
- **Settings:**
  - Close gives the Admin session a fresh 120 s, up to 90 s longer than before (M9).
  - A narrow race can leave Settings on 120 s until the next touch.
  - A stale deep-link id's fallback is untested.
  - KioskPage, PeoplePage and OtherIntegrations file names no longer match their pages.
  - Not re-checked at font 1.3: Close against the last row (15a's fault 3).
- **Taekwondo:**
  - Detailed may start off if tapped before its setting is read.
  - The Hangul line-break setting applies to every Hangul line, and move 21's "와" should attach to the word before it (the instructor's note). Check word wrapping on the tablet.
  - MovesTest checks 5 of 32 moves.
- **Simplify, not done:**
  - needsPin as one snapshot;
  - parallel Hue room commands and mode steps;
  - `options()` calling Home Assistant per plug;
  - one spacing local for Settings;
  - the Dimens consolidation;
  - a shared mode sheet scaffold;
  - App settings composing every section at once (only if the tablet janks).
- **From 15a, still open:** in a plugs-only house, some copy still says "Lights tab" (Holiday's lights lines; Add a plug's list).

## Plan 16 (birthdays): on the tablet (2026-11-03)
- The next family birthday's event was checked as yearly, all-day and tagged; nothing needed changing. Its untagged duplicate is on Family, so it gets no look.

## Plan 16 (birthdays): from main
- Merged with `--ff-only` at 3f3b5ce6. The tablet runs this release (mapping `mapping-3f3b5ce.txt`).
- **Final review, left for later:** rename `Preview.Birthday` (it shares the look's name); draw confetti straight from its parameters if a burst ever stutters on the tablet.

## Plan 16 (birthdays): emulator walk-through
- All eight checks passed on `culvery-5` with the debug sample household; no faults.
  - A tagged yearly all-day birthday gives the person's look by night and by day, on every tab, a sheet, the PIN pad, a toast, Settings and the door card.
  - Two events for one person give one greeting; two people give one line in the first person's colour.
  - A one-off, a Family event and a timed yearly party give no look.
  - On a Halloween date the birthday look wins. The doorbell's Follow the theme reads only the seasonal theme: checked in the code and its test, not heard (the emulator has no sound out).
  - The preview shows the first person's look and line, and off clears it; Halloween's preview turns it off; past midnight it ends and both switches read off.
  - Waking from the dark screen drops confetti, gone in about 3 s; coming back to Culvery and a night-clock tap give none.
  - Animations off: no confetti and still balloons. Culvery reads Android's animation setting when it comes back to the front, which is when the setting has just been changed.
  - A ring as the screen wakes shows the door card with no confetti.
- **Changed from the walk-through (the user's call):** balloons at 50% opacity, down from 85%. Starting each an eighth of a lap in was tried and undone: the band is too short for four evenly spaced balloons, so it only moved which ones were clipped.
- **For the end-of-v1 design review:**
  - With animations off, one balloon sits below the band and one behind the bunting.
  - The music card's volume pill shows a stripe in the accent colour (hide it while nothing plays, or make it a mute button).
- **Simplify, not done:** the wake as Display state; the birthday-or-seasonal choice in one place; the greeting width measured in the header's layout.

## Plan 17 (bins): emulator walk-through
- All seven checks passed on `culvery-5` with the debug sample household and the sample council (made-up address and postcode).
  - Setup lists two addresses, shows the next collection, and adds "Mid Sussex bins"; the sample calendar stays.
  - One chip per day with a stripe per bin, by day and by night; a four-bin day has four stripes in the order Food, Garden, Recycling, Waste.
  - A colour chosen in Settings reaches the chips at once.
  - An unknown bin name shows as the council wrote it, with a neutral stripe, and is listed in Bin colours.
  - A page with no collections section shows "Can't read the bin dates." on the Settings row and the Calendar tab, the last dates stay, and a good page clears it.
  - Update now reads at once; a timer pass after a good read reads nothing.
  - No address, postcode, Track value or council URL in logcat.
- **Fixed from the walk-through (the user said fix all):**
  - The setup card moves above the keyboard; the keyboard's key moves from house to postcode and then searches.
  - The bin icon is the size of the chip's meta line; a four-bin title shows in full.
  - Grey is out of the ink set (the neutral stripe means unknown); night Black is a dark grey with a lighter edge.
  - Update now on the bins calendar's card in Settings.
  - The setup hint shows only on the search step; the address list has a "Which address?" heading.
  - Unknown bin names stay in Bin colours once seen.
  - The music card's volume is hidden while nothing plays (the 2026-11-03 fault below), brought in from `music-idle-volume`.
- **For the end-of-v1 design review:**
  - The setup card's address lines cut off at the end ("…, WEST…").
  - Night Black's edge is close to the neutral stripe (about 1.4:1); the fill is clearly darker.
  - The setup hint is drawn by the provider now, 14 sp, a little further from the title.
- **Left as is:** opening App settings shows "No town chosen yet" and no people for a moment before they load (not bins).
- **Design note for later:** the calendar engine treats every answer as fresh, so the bins provider keeps its own copy and re-reports a stored failure; the engine owning read timing (and Update now as a flag on the sync request) would remove that.

## Plan 21 (Christmas): emulator walk-through (2026-11-11)
- **Set-up:** the debug build of b8f9ce0b on `culvery-5` with `install -r` and the debug sample household; the debug sample Admin PIN for Settings; the clock moved with `DebugClockReceiver`.
- **Worked:**
  - Preview Christmas by night and by day (status bar preview): Home, Calendar, Lights, Door, New event, the PIN pad, a toast ("Added …" with Undo in red) and Settings in Christmas's colours; Door's "Clear history" in amber;
  - the snow behind the clock and the date, the lights twinkling, the Mountains of Christmas clock, the snowed-in mark, the holly;
  - the preview ended at midnight (23:59 to 00:00) and the switch read off;
  - inside the dates: 12 December Christmas with no preview; 1 January still Christmas; 6 January 23:59 to 7 January 00:00 ended it with no restart;
  - outside both themes' dates (11 November): "Next: Christmas from 1 December";
  - Christmas's dates sheet in January: opens on December with 1 Dec picked, January runs to the 6th; 20 Dec – 2 Jan saved, then "Put back 1 Dec – 6 Jan";
  - 29 February: Halloween saved as 29 Feb – 10 Mar on a 2028 clock ("Next: Halloween from 29 February"); on a 2027 clock the sheet showed 1 March picked, "The saved first day is 29 February, which in 2027 is 1 March." and Save off; "Next: Halloween from 1 March"; put back to 24 Oct – 31 Oct;
  - Halloween unchanged under its preview; the birthday preview on 12 December showed the birthday look over Christmas;
  - frames: Christmas awake about 12 fps (61 in 5 s); 0 with animations off, under Settings, under the PIN pad and asleep; about 12 fps again after each;
  - Settings › Door's Play chime with Follow the theme: the music box with Christmas showing (105,840 frames, its length), the classic chime without (70,560); the music box is in the sound buttons' list (Settings › Modes).
- **Note:** the emulator's `animator_duration_scale` was unset after an earlier walk-through, and Android counted animations as off: no sky moved, Halloween's included, until it was set to 1.0. Left at 1.0. If a sky won't move on the emulator, check `adb shell settings get global animator_duration_scale` first.
- **Note:** restarting the app clears `DebugClockReceiver`'s offset.
- **Put to the user, not fixed:** the clock face's "0" reads like a small raised "o" ("12:oo"); the Today card's holly is faint by day and barely shows by night; the lights run across most of the header (about 33 bulbs).

## Plan 21 (Christmas): on the tablet (2026-11-12)
- **Set-up:** release builds on the SM-T510, each installed with `-r`: 99c6fa1e (mapping `culvery-notes/mappings/mapping-99c6fa1.txt`), then 998c903b (`mapping-998c903.txt`), then 3e329513 (`mapping-3e32951.txt`), the build left on it; `grep -c DebugClock` on each mapping gave 0. The user turned on Preview Christmas. An install restarts the app, and the preview doesn't survive that, so the user turned it on again after each one.
- **Seen:** Home by day in Christmas: snow, lights, the snowed-in mark, the Mountains of Christmas clock, the holly sprig on the Today card's top-right corner.
- **Frame cost, 60 s awake on Home** (`dumpsys gfxinfo`; pass: 90th percentile ≤ 12 ms and janky frames < 5%):

  | | 18 flakes (99c6fa1e) | 9 flakes (998c903b) |
  |---|---|---|
  | Frames | 724 | 724 |
  | 50th / 90th / 99th percentile | 10 / 13 / 18 ms | 10 / 13 / 17 ms |
  | Janky frames | 4.1% | 3.0% |
  | Slow issue draw commands | 17 | 18 |
  | GPU 90th percentile | 6 ms | 6 ms |

  Halving the flakes didn't move the 90th percentile, so the flakes aren't the cost. Christmas has about twice Halloween's slow draw commands (7 after its fix), and its sky covers the whole header, not a band. **Ruling (the user, 2026-11-12): 18 flakes back, 13 ms accepted.** A 13 ms frame at about 12 fps doesn't stutter. If it's ever worth chasing, try trial builds with the lights off, then with the snow off. Heat log at thermal 0, battery 25.3–25.5 °C; no Culvery crash (one Bluetooth crash in the system at 05:16).
- **The snow's seed:** the scatter test now checks 24 moments across the fall, not three. The first seed (21) lined up at one of them, so the seed is now 94: its worst correlation across the fall is 0.25, with at least 9 up-and-down turns.
- **Asleep (3e329513):** Culvery went to sleep on its own after about 4 min untouched; 0 frames in the next 30 s, and the screen stayed dark.
- **The user's checks (2026-11-12):** Play chime with Follow the theme played the music box; the holly's size suits as built (`hollyUnit` 1.3 dp). The night look is the user's to see in use.
- **Preview after an install:** an install restarts the app and the preview is held in memory only, so it goes off; turn it on again after each install while checking.

## From Plan 21
- **For the end-of-v1 design review: warnings against the weather.** The spec asks for the warning and weather colours to be at least 35° of hue apart. Christmas passes; three sets don't, and are left as they are on the user's ruling:

  | Set | Night | Day |
  |---|---|---|
  | Normal | 34.2° | 35.9° |
  | Birthday nights that keep the normal warning colour | 34.2° | – |
  | The pink birthday | 22.4° | 26.7° |
  | The orange birthday | 72.6° | 75.5° |
  | Halloween | 58.4° | 60.6° |
  | Christmas | 164.2° | 162.2° |

  The test pins the normal and birthday sets at these values.
- **For the end-of-v1 design review:** the editor's Clash tag and the free-check "busy" line use the weather colour, so they turn ice blue under Christmas. Moving them to the warning colour would change the normal look too.
- **Accepted, as for Halloween:** a ring right after a cold start, before the clock is read, plays the classic chime even in December; edited Christmas dates may show the defaults for a moment after a restart.
- **Faults put to the user, not fixed:** the clock face's "0" reads like a small raised "o" (the user: leave it); the lights run across most of the header, as the bunting does (by design).
- **Frame cost:** 13 ms at the 90th percentile, accepted (see "on the tablet" above).

## Plan 21 not in this build, on purpose
- Corner art on cards other than Today (a Plan 14 leftover).
- A real sleigh-bell recording (item 9).
- Sound pads on Sonos (item 7).
- Birthdays overriding a doorbell set to one sound (item 10).

## Plan 22 (Reminders) not in this build, on purpose
Spec `docs/superpowers/specs/2026-11-17-culvery-22-reminders-design.md`. Item 41 covers the first.
- Reminders made on a phone or read from Google. The route weighed: a "Reminders" calendar in the house account, each event a reminder at its start time. Google Tasks keeps a due date but no time, and Google's own event reminders belong to each account.
- A repeat that ends on a date (the picker has Keeps going, or Stops after 2 to 52 times). A phone event's own "until" is followed but can't be made on the wall.
- One date of a series skipped or moved on a phone isn't followed by its reminder.
- A reminder isn't told when its event's title or people change.
- Google's "this and following events" makes a new series, so a reminder doesn't follow onto it; the old series ends and the reminder ends with it.
- An event moved on a phone beyond the stored weeks loses its reminder: the wall can't tell that from a deletion.
- A sound chosen per reminder, a chime that repeats, or a spoken reminder.
- Anything drawn on the night clock or the dark screen (Plan 8's ruling stands).
- Reminders shown on the calendar or on a Home card.
- Night-holding in the alert layer for every capability (see "From Plan 8"). Reminders applies its own rules.

## Plan 22 (Reminders): emulator walk-through (2026-11-18)
- **Set-up:** the debug build of df912e2e on `culvery-5` with `install -r` and the debug sample household; the debug sample PINs; the clock moved with `DebugClockReceiver` (`--es at HH:mm`); each step waited on its log line (`Reminders` and `DisplayState` tags).
- **Worked, all 11 checks of the plan:**
  1. A one-off: `due 1`, `card up 1 of 1`, `chime`, and the card.
  2. Later, then 30 minutes on the card and `chime` again; Done cleared the row.
  3. Weekly: the card and `chime` on two Thursdays a week apart.
  4. Bins, with the sample council: `bins due`, "Bins out tonight" with Food and one stripe, `chime`; the night clock and `held night` at 00:01; "Bins out today" and `chime` at 07:00, after the morning's read no longer listed that day; `bins cleared` at 12:00 with no card. The Bins row switched off and on again with an adult's PIN at Save changes.
  5. Night: `due 1`, `held night`, the night clock untouched; a tap showed the card with no chime; the clock came back a minute later; the card and `chime` at 07:00.
  6. Door quiet hours (21:00–07:00): the card at 21:15 with no chime.
  7. Day, dark screen: `Screen AWAKE`, the card and `chime`; `Screen ASLEEP` two minutes later with the card unanswered; a tap showed the card with no new chime.
  8. A ring over the card: `held ring`; Got it brought the card back with no chime.
  9. A child: "Mia can add reminders for Mia only." when saving for Sam; saved for Mia; the next form had every other tile locked; "Mia can only change reminders they made." on an adult's reminder.
  10. Holiday mode: `due 1`, `held holiday`, a dark screen; turning it off showed the card with `chime`.
  11. A restart with the card up: `due 1`, `card up 1 of 1`, no chime.
- **Also seen:** a save within two minutes of a PIN asked for none; a time already passed is refused with "Pick a time that hasn’t passed."; Delete reminder asked for a PIN and showed "Reminder deleted.".
- **Note:** the emulator's night hours were saved as 15:00–15:30 from an earlier walk-through, so the first pass at check 4 saw no night at 00:01. They were set to 22:00–07:00 for the checks and put back. Settings left open also holds the wall awake, so close it before a step that needs the night clock.
- **Note:** after Later the log shows `card up` and `chime` but no second `due 1`: a snoozed reminder still counts as waiting, so the count never dropped. The plan's check 2 expected the line.
- **Note:** the door card's time is the real time, not the moved clock's (the ring's own stamp).
- **Put back:** the clock, the reminders made, the Bins row on at 18:00, the sample council disconnected, night hours 15:00–15:30. Quiet hours and Holiday mode were left as found. One sample ring stays in the Door history.

## Plan 22 (Reminders): second emulator walk-through (2026-11-19)
- **Set-up:** the debug build of 7283bfdd on `culvery-5` with `install -r`, after deleting the emulator's `reminders.db` (its tables were redefined at version 1); the debug sample household and PINs; the clock moved with `DebugClockReceiver`; the sample calendar changed with `DebugSampleEventReceiver` (a title with a space needs quoting for the device's shell: `adb shell "am broadcast ... --es title 'Two words'"`).
- **Worked, checks 12 to 18 of spec 10.8, and 1, 2 and 9 again:**
  - 12. A reminder every week on Thursday and Friday: the card and `chime` on Thursday, again on Friday, then "Thu 09:35" as its next.
  - 13. A reminder every month on the 3rd Friday: a month on, `due 3` was three reminders with one card each; the monthly one showed once.
  - 14. An event made on the wall, every week on Thursday and Saturday: on the week on both days; the toast read "Added ..., every week, on Thu, Sat."
  - 15. Add reminder from a one-off event; the event moved an hour: "Changes saved. Its reminder moved too.", `event moved`, the row at the new time. The event deleted: "Event and its reminder deleted.", `event gone`, the row gone.
  - 16. Add reminder from the repeating sample event: the form opened with its name, its time and "Every Thursday" chosen; the card then read "Change reminder".
  - 17. A sample event deleted from the calendar's side: `event gone` and the row gone within seconds.
  - 18. Signed out, a one-off for an hour ago: "Pick a time that hasn’t passed." and no PIN pad. A child's own tile shows its tick and no padlock; the others keep theirs.
  - 1 and 2. A one-off: the card and `chime`; Later, 30 minutes on, the card and `chime` again; Done.
  - 9. The child: refused for everyone ("... can add reminders for ... only."), saved for themself, and refused on the family's reminder ("... can only change reminders they made.").
- **Seen, not a check:** a repeat whose next time is weeks away reads as a weekday and a time ("Fri 09:40" for a date four weeks off). Fixed the same day: a time more than six days from today shows its date ("Fri 15 Jan 09:40").
- **Item 20 is ruled and done (2026-11-19):** the release built from 9ca5850a is on the tablet; the item is off the numbered list.

## From Plan 22
Left by the final review (2026-11-17), none blocking:
- The music's volume isn't put back if the chime's caller is cancelled while it waits for the music to lower (schedule the restore in a `finally`).
- The card can show the plain "Reminder" fallback for one frame before its words arrive.
- No test that an alert's wake is ignored when Culvery isn't in front.
- `tools/fonts/README.md`'s size figure is stale.
- Tests to strengthen: the waiting-bins branch of `tabOf`, the midnight case, `anErrorInAPass`'s assertion, the save fallback's log line.
- A signed-in session can outlive its two minutes across a sleep; it fails closed.
- The form's screenshot baselines are 1330 dp tall, not the tablet's 800 dp.
- The debug clock: `at` wins silently over `add` when both are given.

Left by the second pass (2026-11-18), none blocking:
- The date grid's day cells are read twice by TalkBack.
- The reminder form is a long scroll.
- Quick picks for a several-day series offer only one weekday.
- A reminder whose event's connection is removed stays, and no longer follows anything.
- A sync cut off by a restart can leave a reminder that no longer matches its event.
- A reminder with its own monthly-by-date repeat keeps its day of the month when its event moves.

Left by Part 2's simplify pass and whole-branch review (2026-11-19), none blocking:
- A full read can't tell a series whose only stored date was skipped on a phone from a deleted series, so its reminder goes. (An incremental read can, and keeps it.)
- A yearly or other widely spaced series whose times change on a phone after this year's date has passed loses its reminder: "no start time" means both "no date left" and "the next date isn't stored".
- A reminder form left open while a phone moves its event writes the old times back when saved.
- With two coming dates stored, moving the earlier one on a phone can change the series' usual time, and a following reminder moves with it.
- A reminder with its own repeat and a phone's "last weekday of the month" rule keeps its weekday when its event moves a day.
- The Add reminder button doesn't go as time passes, only on the next read of the calendar; a tap after the start gets the toast.
- Moving an event into the past says "Changes saved." though its reminder was deleted.
- A change saved on the wall and then cut off by a crash before Reminders hears of it is lost to the reminder.
- Code, not seen at the wall: one "how the event stands now" function for the editor, the sync and the queue; one guard for a read that began before a wall write, shared by the stored copy and Reminders; "gone" only for a real delete (an accepted new repeating event is an exception today); "first date not yet started" and "an all-day event starts at its day's end" are each written on both sides of the seam; the shared picker carries three calendar-only parameters and a fixed "As the event:" line; no index on the series id (needs a migration); `RecordingReminders.Changed.toString` hides what differs; a Kotlin annotation-target warning in `RemindersActions.kt`.

## Plan 23 (duplicate birthdays): the cause and the tablet checks (2026-11-19)
The tablet ran the release from 9ca5850a. Everything was read over adb; nothing was changed on the tablet or at Google. What was read is in `culvery-notes/plan23/`.

**Item 42 (birthdays often show twice in the calendar), the cause**
- The house calendar holds two events for one person's birthday. One is the yearly all-day event the family made, tagged for that person. The other is Google's own "birthday" kind of event, made in Google Calendar in February 2025: private, starting in the birth year, with Google's "…'s birthday" title. The tablet's calendar store marks it as that kind.
- Culvery shows both because it leaves out one kind of Google event only, working locations (`GoogleEvents.kt`, `isGone`). Nothing is drawn or synced twice.
- It is the only such pair today: 35 yearly birthday events, one person with two. Another person's birthday falls on the same day, so that day showed three birthday chips. The next seven weeks on the wall show each birthday once.
- It comes back for any birthday added with Google Calendar's Birthday button.
- Recommended: leave Google's birthday kind out of the wall, as working locations are. A birthday that exists only as that kind would then not show (none does today). Google refuses most changes to that kind, so the wall can't tag one anyway. The other choices: hide one only when the same day has another birthday event for the same first name (needs the kind stored, so a database change, and name matching); or no code, and the extra event is deleted in Google Calendar.

- Ruled by the user 2026-11-19 ("all as suggested"): leave Google's own birthdays out. Built so that only birthdays go; anniversaries and other dates Google files under the same kind stay. Spec `docs/superpowers/specs/2026-11-19-culvery-23-duplicate-birthdays-design.md`.
- Left by the plan review, none blocking: a reminder added from a Google birthday keeps its link after the event leaves the wall (as for a declined date of a series today); such an event's title can stay among the title suggestions for up to a year.

- Built 2026-11-19 (11e24090, tidied in f65ac4a): the gate green; the final review said ready to merge. Left by it, none blocking: no test of a wall delete or change of a Google birthday the tablet still holds (it answers "gone" without calling Google; working locations have the same gap); the anniversary is tested on a full read only.
- Emulator walk-through, 2026-11-19: the debug build on `culvery-5` with the sample household. Home's Today card and the Calendar tab's week read as before, and the filtered log (`Culvery`, `AndroidRuntime`) stayed empty. The sample household doesn't read Google, so this shows only that nothing else changed; the tests are the proof of the fix.

- **Item 42 is ruled and done (2026-11-19):** the release built from f65ac4a is on the tablet (mapping `culvery-notes/mappings/mapping-f65ac4a.txt`), installed with `install -r` with the user there to unlock it; Culvery came back in front and pinned. The item is off the numbered list. Nothing shows the fix on the wall today: the doubled birthday's next date is a year away.

**Item 18, lost taps:** 17 single taps (each rail tab, Later week seven times, Add reminder, the form's Close) each did their job first time, at the tablet's font scale of 1.1. Settings' Close wasn't tried: Settings needs a PIN. The real tablet has no sample list, so "Stop using the sample list" doesn't exist there.

**Item 19, how long screens take to fill**
- Home after a restart, from the lock screen clearing: the splash until 1.3 s; Home drawn at 1.4 s with Today empty and Lights and Music still looking; Today and Music filled by 1.6 s; Lights by 1.8 s. Culvery had been started about 8 s earlier behind the lock screen, so this is the least a cold start takes, not a fresh measurement of it. October's figure was 2.2 to 2.9 s.
- Home to the Calendar tab: drawn within about 0.6 s. Back to Home: about 0.1 s.
- Not timed: the Calendar tab straight after a restart, and Settings › Calendars, Home location and People (Settings needs a PIN).

**Item 40, opening Culvery from outside the home screen**
- On the tablet Culvery is not the home app: Samsung's launcher is, and Culvery runs as an ordinary pinned app. So the hand-over to the home screen's Culvery (`KioskLifecycle.handOverToHome`) never runs there.
- With Samsung's launcher in front, an open as a launcher sends it brought Culvery to the front. Settings' Open wasn't tried; it takes the same path.
- The emulator's fault needs Culvery as the home app, so it can't show on the tablet as it is set up.

**Seen on the way (item 32)**
- Stopping the pinned Culvery over adb unpins it and puts the tablet on Android's lock screen. Culvery opened behind the lock screen isn't drawn until the tablet is unlocked (51 s in one run).
- After the unlock, Samsung's pin request showed in one run and not in the other, which left Culvery in front and unpinned. A normal open after that showed "App is pinned" and pinned it. So an update over adb needs someone at the tablet to unlock it, and a check that it pinned.

**Plan 22's first walk-through, W2 and W5**
- W2, today's date below the fold in the reminder form: the same on the tablet. With four people and Everyone, the form shows the month's name and the weekday letters; the whole date grid is below the fold.
- W5, a refusal toast over the form's button: not tried. The toast needs a child's PIN at Save.

## Plan 24 (Recipes): emulator walk-through (2026-11-23)
- **Set-up:** the debug build of 54e1ba08 on `culvery-5` (Android 11) with `install -r` and the debug sample household; the sample Admin's PIN.
- **Worked, every check of the plan:**
  1. Recipes on the Shopping tab opens the list: "Chicken traybake", "Sunday chilli" and the sample's unreadable link, shown by its site with "Reading…" for its first minute and a warning mark after.
  2. "Chicken traybake": three to buy ticked, three cupboard and optional unticked, "Serves 4", "Add 3 to the list". With Red onions left off and Paprika ticked, Add put Chicken thighs, Peppers and Paprika at the top of the list in the recipe's order, with "Added 3 from Chicken traybake." The favourites row did not change.
  3. Opened again: those three read "On the list" and can't be ticked; Red onions is ticked; the button reads "Add 1 to the list".
  4. The unreadable recipe: "Couldn’t read this page. Add the ingredients to its note in the Recipes list in the sample list." and Try again, which read it again and came back to the same line.
  5. "Sunday chilli" at font size 1.3: twelve to buy and five cupboard in three columns, nothing cut off, "Add 12 to the list".
  6. The log held four lines and no recipe's words: `read 3`, `page failed (NO_RECIPE)` twice (the pass and Try again), `read 4`. No crash.
- **Also checked, beyond the plan:** one invented file put in the app's `recipes` folder. Settings › Shopping then showed "Add recipes from this tablet"; pressing it asked for a PIN, showed "Added 1 recipe.", and the recipe was in the list. This is the path the final review found would crash on Android 11 before its fix.
- **Seen, not faults of the checks, for a ruling:**
  - The PIN pad for "Add recipes from this tablet" reads "Enter your PIN to connect calendars and services." and asks on every press, seconds after the PIN that opened Settings.
  - Close on a recipe goes to the Shopping tab, not back to the Recipes list.
  - A recipe waiting or unreadable whose title is its link shows only the site ("example.com"); the warning mark has no words beside it in the list.
  - Changing the system font size while a recipe was open dropped back to the Shopping tab.
  - The emulator's `adb shell` could not write to the app's `recipes` folder (the file went in through the emulator's root mode). Whether `adb push` can on the tablet is not known until it is plugged in.
- **Fixed the same day and tried again on the emulator (build bb91bf75):**
  - The PIN pad for "Add recipes from this tablet" reads "Enter your PIN to add recipes." and the PIN that opened Settings covers it; still an Admin's action.
  - Close on a recipe goes back to the Recipes list.
  - A recipe that couldn't be read says "Couldn’t read" or "Can’t reach" after its mark in the list, and TalkBack reads it after the name. With a very long name the name is cut short, not the words.
  - A keyboard left up (seen on the tablet: add an item on the Shopping tab and walk away) is put away, and its field loses focus, when the wall sleeps or goes to its night clock. It does not come back on waking.
- **Ruled and fixed (640cf7ee):** typing into any field counts as using the wall, as a touch does; a change the app makes to a field does not. On the emulator, a letter every 30 seconds for three and a half minutes kept the wall awake and the keyboard up; it slept two minutes after the last letter and the keyboard went.
- **Seen in the build, to watch:** `DoorSettingsPageTest.aShorterKeepConfirmsThenAsksAFreshPin` and `DisplaySettingsPageTest.aPreviewEndingAtMidnightTurnsTheSwitchOff` each failed once in a full run and passed on every run after; neither involves this work.
- **Cut from the spec, as planned:** no amounts on the shopping list; no adding up across recipes; no editing a recipe at the wall; nothing on the Home card; no inventory.
- **Put back:** the font size (1.0); the test file removed. The sample list keeps nothing across a restart.

## Plan 24 (Recipes): on the tablet (2026-11-24)
- **Set-up:** the release from f6e46498 (branch plan-24-recipes) on the SM-T510, installed with `-r` over the 19 Nov release (mapping `culvery-notes/mappings/mapping-f6e4649.txt`; `grep -c DebugClock` gave 0). The tablet went to Android's lock screen after the install; once the user unlocked it Culvery was in front and pinned.
- **Starter files:** `adb push` wrote the ten files from `culvery-notes/recipes/starter/` to the app's `recipes` folder (Android 11), which the emulator's `adb shell` could not do. The plan said eleven files; ten were written.
- **Worked (the user, at the wall and on a phone):**
  1. Settings › Shopping › "Add recipes from this tablet" added the ten, and the Recipes list shows them.
  2. Taming Twins lets the tablet in, where it refused the scripted fetch. "Slow cooker pulled pork" (its file held the link only) read as Serves 8, four to buy, seven cupboard and optional. It showed "Reading…" for about two minutes first: the 60-second settle, then up to a minute until the next check. The user took that for stuck.
  3. A new link added on a phone was read at the wall.
  4. A line fixed in a note on the phone reached the wall.
  5. A book recipe typed with no link shows.
  6. A recipe's items added at the wall reached the phone.
- **Read wrong:** the pulled pork page's "Reserved liquid from cooking, 8 tbsp" came in under To buy.
- **The log, ten minutes from the install:** no Recipes, RecipesWeb or GoogleTasks warning, no crash, and no recipe's name, site, link or ingredient in any of the app's lines. Heat at thermal 0, battery 25.9 °C.
- **Asked for (the user, 2026-11-24):** a slightly prettier Recipes list.
- **Not ruled:** whether item 25 comes off the numbered list.

## From Plan 24
Left by the final review and its re-review (2026-11-23), none blocking:
- TalkBack has no words for an unreadable recipe in the list (an icon with no description); it needs copy.
- `If-Match` on the write was not tried; the re-read before the patch is in use, as the spec allows.
- Try again counts against the ten pages an hour and takes its turn in list order.
- A long recipes pass can hold the shopping list's own check for about two and a half minutes.
- A starter file named `.TXT` in capitals is ignored; one whose note is over 8,192 characters is skipped silently.
- A page with two recipes can lose its second if a pass ends between the write and the add.
- A Recipes list deleted in the middle of a pass lets the rest of that pass fetch pages and throw the writes away (one pass only).
- The 1,024-character title cut can split an emoji in a name with no spaces.
- A 2 MB page of deeply nested JSON objects might run the app out of memory (an estimate, not measured).
- Remaking the Recipes list at the same moment as adding recipe files can put the old list's id back.
- "read N" is not logged again when a list that was gone comes back with the same count.
- The shopping tests' JVM crashed twice in Java's JIT compiler (JDK 17.0.12, C2) during the build; unit tests only.
- The Taming Twins starter file holds its link only: the site refused the fetch.

## Plan 24b (Recipe photos): emulator and tablet (2026-11-24)

- **Emulator (`culvery-5`, debug, sample household):** three cards, the traybake with its drawn picture, the other two with the bowl; the traybake opens; nothing cut off at font 1.3; after a restart the picture is there at once; the log holds `photos kept 1` and no name.
- **Found on the emulator and fixed (82733550):** a card with a real photo was about 211 dp tall, not 108. The card's intrinsic height asked the picture for its own height; the screenshot tests' stand-in picture was too small to show it. The picture now adds nothing to the card's height, and a test with a 640×480 picture pins it.
- **Tablet set-up:** the release from 82733550 on the SM-T510, installed with `-r` (mapping `culvery-notes/mappings/mapping-8273355.txt`). After the install Samsung's launcher was in front; Culvery was opened over adb and was in front but **not pinned** (`mLockTaskModeState=NONE`). To check at the tablet.
- **The eleven recipes:** seven had photos within about a minute (four bbc.co.uk, two bbcgoodfood.com, tamingtwins.com); the two gousto.co.uk ones got theirs after the app was restarted. None sideways, none black-backed. The user: "looks great!"
- **No photo:** the two theguardian.com recipes, `photo missed (PAGE)` each: the page refused the tablet or gave no recipe. Not tried again for a week.
- **A new link from a phone (marionskitchen.com):** its card arrived at once and then sat on "Reading…" for over three minutes: the photo catch-up had used the hour's ten page reads. After a restart (which forgets the count) it was read and failed, `page failed (NO_RECIPE)`: "Couldn't read". So this site is unreadable by Plan 24's reader, and a photo arriving with a new card was not seen on the tablet.
- **Restart:** the photos were on the cards within two seconds of opening Recipes.
- **Log:** no crash, no recipe name. `photos kept` is an info line, so a release build doesn't show it.
- **Not checked:** that no note changed at Google (the user to glance at one in Google Tasks).

## From Plan 24b

1. **Photo catch-up starves a new recipe.** After an install, or whenever several recipes are due a photo, the photo step can use all ten page reads and a new link waits up to an hour on "Reading…". Fix to consider: keep some of the hour's reads back for take-in (say photos may use seven).
2. A "Couldn't read" card with a two-line name is four lines and a few dp taller than its neighbours, so its column sits a little lower than the others.
3. The Guardian gives no photo (and marionskitchen.com no recipe): worth a look at what those pages send the tablet.
4. A failed picture fetch waits the week, like a page with no picture; the reviewer suggested a day. An unreachable page backs off one hour, keyed by recipe, so a corrected link waits out the hour.
5. EXIF rotation is ignored; none seen sideways so far.
6. Left by the tidy pass: a shared picture decode in `core` for music, door and recipes; file clean-up driven from the photo rows in one place; a photo-fetch interface apart from the page reader.
7. Small: `unreachedAt` entries are never pruned; a kept row whose file has gone shows the bowl until the link changes; the card's hairline is painted over by the photo at its left edge; a transparent PNG is kept on black; the list decodes each kept file each time it is drawn.

## Plan 24b, second round: the read cap, page-text recipes, Not checked (2026-11-24)

Asked for by the user after the walk-through (design §10). Built, reviewed, and on the tablet the same day.
- **Emulator (debug d0f8bf73, upgraded over the version 3 database):** the sample's fourth recipe shows "Not checked · 3 to buy"; its screen has the line and Mark as checked; the toast "Marked as checked"; the card then reads "3 to buy". No crash.
- **Tablet (release d0f8bf73, mapping `culvery-notes/mappings/mapping-d0f8bf7.txt`):** after the install the tablet was on its lock screen; the user unlocked it. Still not pinned (`mLockTaskModeState=NONE`).
- **The marionskitchen.com recipe:** the user tapped Try again and it was read from the page's text: 9 to buy, 6 cupboard, the Not checked line and button showing. No warning in the log, no crash.
- **Seen there:** three lines kept their amount in the name ("500g (1 lb) cherry tomatoes", "2 cups (about 300g) cooked shred…", "500g (1 lb) store-bought gnocchi, f…"): the ingredient reader doesn't split an amount followed by brackets. They would go on the shopping list with the amount in the name.
- **Not seen yet:** its card on the list (photo, "Not checked · 9 to buy"), and Mark as checked on the tablet.

## Plan 25 (Cooking): build, emulator and tablet install (2026-11-24)

Design `specs/2026-11-24-culvery-25-cooking-design.md`, plan `plans/2026-11-24-culvery-25-cooking.md`, branch `plan-25-cooking` (commits d1589b81..e316fa48). Plan 24 and 24b were merged to main first (fast-forward, ce3317ea, not pushed).
- **Built:** three tasks, each reviewed clean; a tidy pass; a whole-branch review (no Critical or Important) and one fix wave, re-reviewed clean. The gate passes.
- **Emulator (debug, upgraded from the version 4 database):** Add puts the recipe first with the Cooking tag and "3 still to buy" ("Not checked · 3 still to buy" for the page-text sample); ticking its items on the Shopping tab brings "Ready to cook"; Cooked shows "Taken off Cooking" with Undo, and Undo puts it back; Cooking is kept over a restart. No crash, no names in the log.
- **Tablet (release e316fa48, mapping `culvery-notes/mappings/mapping-e316fa4.txt`):** installed with `-r`; the database upgraded, the twelve recipes and their photos show, and Culvery came back pinned (`mLockTaskModeState=PINNED`). No crash, no warnings.
- **Not seen yet on the tablet:** two recipes that share an item; ticking from a phone; Cooked.
- **Known and accepted:** Ready is worked out each time, so a same-named item put back on the list counts again; an add that can never be sent is dropped by the sync and so counts as bought; while the list has not been read since a cold start a cooking card counts everything it needs.
- **Left for later (small):** the Recipes list re-reads every note when the shopping list changes (fine at this size); the font 1.3 cooking test doesn't assert the name; no test for the ink colour or the check mark.

## Plan 26 (Reolink doorbell): build, emulator and tablet (2026-11-26)
- **Built** on `plan-26-reolink-doorbell` (cee7c7ee..518b1432): the Door feature takes its connect steps and status from the doorbell's provider; `core/homeassistant` listens on its own socket whatever the screen shows and fetches a camera picture; `provider/door-reolink` replaces `:provider:door-ring` in the app (Ring's module stays in the repo). Task reviews, a whole-branch review with one fix wave, and a simplify pass; the gate is green.
- **Emulator (`culvery-5`, debug, the sample doorbell):** a ring raised the card at once and its picture joined two seconds later; movement made a row with its picture and no card; rows carry no device name. Send one with `adb shell "am broadcast -n uk.co.siland.culvery/uk.co.siland.culvery.provider.door_reolink.SampleDoorbellReceiver -a uk.co.siland.culvery.debug.DOORBELL --es kind ring"` (`motion` for movement).
- **Tablet (release 518b1432, mapping `culvery-notes/mappings/mapping-518b143.txt`):** installed with `-r`, no crash and no warnings. The user: both steps ticked, no picture line, "everything works as expected - also much more responsive than ring was". So ruling 6's matching holds on the real doorbell (firmware v3.0.0.7261_26092204). Culvery was not pinned after the install (`mLockTaskModeState=NONE`).
- **Not measured or not tried:** seconds from press to card and to picture; a press on the dark screen and on the night clock after hours idle; a Home Assistant restart with Culvery running (the fix for a half-started Home Assistant is tested, not seen on hardware); battery life with a picture per movement.
- **Rulings made in the build:** the listening has its own socket (the plan's shared one could lose a millisecond press); the picture's second try waits 3 s; a capability may not depend on `:core:homeassistant` (a new boundary rule); Settings › Door opening and a return to the front re-read the registry and the states (nothing is sent to the doorbell).
- **Left as they are:**
  - "Last heard from Reolink" shows Ring's last time until the first Reolink event.
  - Clear history while a ring's picture is pending brings the card back with a second chime (Ring did the same).
  - A Visitor entity disabled in Home Assistant leaves the found step unticked with no status line, retried every 60 s.
  - Each read fetches all of `/api/states` for three `device_class` values, and reads fire on every socket reopen and return to the front; trim to the doorbell's own entities and to "nothing found yet".
  - The two sockets clear each other's problem line; `DoorStep`'s three `opens` fields want one optional action; Ring's "can't fully read" rule still sits in `DoorHealth`; `RingProvider.refresh()` can overlap; `RingProviderTest` uses Robolectric's deprecated `addResolveInfoForIntent` (the user, 2026-11-26: leave it).
- **After the SD card went in (2026-11-26):** the doorbell was switched off, given a card and switched back on before it went on the wall; press and movement still arrived. The picture then failed: Home Assistant answered 500 after about 10 s, twice, while the doorbell woke. **Changed (ee37436e):** the picture is asked for again 3 s after each failure until 60 s from the event; with that build the picture came, late. Whether the card causes the delay isn't proven. The 8 GB card first showed 1.21 GB (an old layout); erased whole on a Mac and formatted in the Reolink app, it shows 8 GB. A late picture logs the warning "No card for a ring: it repeats a ring already recorded"; it is the normal path and wants quietening.
- **Deferred by the user:** video to the NAS with an auto-delete cycle; an SD card in the doorbell for now.

## To check when the tablet is next plugged in
- **Lost taps (Plan 11a walk-through, 2026-10-26):** on the emulator, a tap on Shopping's "Stop using the sample list" and one on Settings' Close seemed to do nothing the first time. Settings' Close overlapped Tablet lock (Plan 15a's fault 3). 15b's shorter list should clear it; not re-checked at font 1.3. The emulator was slow; check whether it happens on the tablet before treating it as a fault.
- **Doorbell missed (2026-10-21, about 13:10):** the Ring doorbell was pressed but the tablet showed no ring and no motion. Pull logcat for Culvery's Ring listener around that time (notification received? card shown? chime?), check the Ring app's notification settings and the Plan 5 notification shapes, and whether the parental restrictions on the tablet were active then (they already cut Hue and the calendar in the evenings). A later ring the same day (about 16:20) came through fine, so it is intermittent, not a broken listener; compare the two in logcat. A third, unexplained ring event at about 18:03 the same day: read it in logcat too (what notification arrived, and what the tablet did with it).
- **Home slow to fill (9c walk-through, 2026-10-22):** on the emulator, Home's cards took a moment to fill after opening. Time it on the tablet (cold start and return from the Calendar tab) before deciding whether anything needs fixing. The same walk-through saw it on the Calendar tab after a restart, Settings › Calendars, Home location and People (fault 1); time those too.

## Bugs (2026-10-23)
The open faults after the redesign phase. Details are in the plan sections above.
- **M2:** an Undo racing a drain create leaves the event on the week until the next sync; `UndoneKeys` is lost on restart.
- **M3:** a phone's counted series is expanded in full on every detail update (`Repeats.kt:28`).
- **Home slow to fill:** 2.2–2.9 s from a cold start, with the Hue bridge the slowest. One option is for Lights to show its last known rooms while it connects.
- **Doorbell missed (21 Oct; again 23 Oct at 16:02), cause found:** Android holds at most 25 notifications per app. Nothing on the wall clears Ring's, and Culvery's listener doesn't cancel them, so Ring's motion and ring notifications pile up. Once 25 are held, Android drops every new one ("Package has already posted or enqueued 25 notifications. Not showing more. package=com.ringapp"), and Culvery never sees the ring. On 23 Oct the tablet held 25 Ring notifications, most of them motion; posts were dropped at 15:12, 15:23 and 16:02. **Fixed 2026-10-23 (34b60d4a):** `RingNotificationListener` clears each Ring notification once read, and clears leftovers when it connects. The release from 34b60d4a is on the tablet (mapping `culvery-notes/mappings/mapping-34b60d4.txt`); the tablet held 0 Ring notifications after the install, down from 25. Rings now reach the tablet: one was recorded at 11:39 on 3 Nov. That ring showed no card; see Plan 15b on the tablet.
- **Not tried yet:** "Use for new events" with real calendars, and a new Sonos playlist appearing on the next open.
- **TalkBack checks from 9c-2:** dropped; the user will raise them if they show in use.
- **Accented letters broken on the Music card (seen 2026-10-30):** on the tablet, Home's Lounge card showed a Polish track title with Ż and ą as stray marks (the Ż's dot above the line, ą as an apostrophe). Either Sonos sends the text mangled, or the card's font or line height clips marks above and below the letters. Compare the raw title from Sonos with what's drawn before fixing.

- **Music card volume squashed (seen 2026-11-03):** when nothing plays, Home's Lounge card shows "Shuffle everything" in Next's place and the volume pill (`MusicCard.kt:61`, `weight(1f)`) is squeezed to a green stripe. The user suggests a mute button instead; Culvery sends no mute to Sonos yet. **Fixed 2026-11-04 (51766191), ruled 2026-11-09 (Plan 20, item 16):** the pill is hidden while nothing plays, with no mute button; "Shuffle everything" has its full padding (1e4583ad).

## Feature ideas (2026-10-02, after v1)

**Each its own spec → plan cycle; not in 4c, 4d or 4e**
- Sleep and wake: Plan 8, spec `docs/superpowers/specs/2026-10-19-culvery-8-sleep-and-wake-design.md` (night clock, camera wake-up in the day, brightness by the time of day — the SM-T510 has no light sensor — and heat logging).
- Bin collections from Mid Sussex District Council: no iCal feed, only a per-property tracker page (`mop.php?Track=…`). A read-only scraper provider fetching daily, mapped to Family, with "can't read" shown on the calendar's row (4c's per-calendar health), since the page can change without notice. The `Track` value identifies the property: store it as connection config and keep it out of logs. Check UKBinCollectionData's Mid Sussex scraper as a reference. Stopgap: repeating events in the family's Google calendar.
- Sonos (the user, 2026-10-14): Plan 6, spec `docs/superpowers/specs/2026-10-15-culvery-6-sonos-design.md`.
- Philips Hue (the user, 2026-10-14): Plan 7, spec `docs/superpowers/specs/2026-10-16-culvery-7-hue-design.md`. Holiday mode drives it.
- Shopping list (the user, 2026-10-14): its own spec; no detail yet.
- Doorbell ring tones (the user, 2026-10-15): a list of chimes to choose from in Settings › Door, perhaps switching itself for Christmas and Halloween.
- Sound buttons (the user, 2026-10-15): buttons that play a short sound on the wall, such as the Imperial March or a sad trombone ("wah wah wahhh"). On a birthday, one button switches to "Happy Birthday" (the user, 2026-11-03; the tune is out of copyright in the UK, so generate it).
- Holiday mode (the user, 2026-10-14): Plan 11b, spec `docs/superpowers/specs/2026-10-26-culvery-11-hoover-heating-holiday-design.md` (asks when you're back; heating off Eco at 00:01 that day, a clean the day before; Arlo left for later). Originally: saves power (puts the tablet to sleep) and drives other services while the family is away: Hue lights to their holiday setting, Arlo's settings, the thermostat to eco. Needs the Hue, Arlo and thermostat links first, and Sleep and wake for the tablet's part.
- Thermostat, Nest (the user, 2026-10-19): Plan 11a, through Home Assistant, spec `docs/superpowers/specs/2026-10-26-culvery-11-hoover-heating-holiday-design.md`. Originally its own spec; so far: if the last day of a holiday is in the calendar, override Nest's away mode (so the house is warm for the return). Holiday mode sets it to eco/away.
- Reminders (the user, 2026-10-16): its own spec. One to include: the night before a bin collection, which bins go out (the user, 2026-11-04, from the Plan 17 brainstorm; Plan 17 only shows collections on the calendar).
- Family slideshow (the user, 2026-10-16): its own spec; no detail yet.
- Event celebrations (the user, 2026-10-16): Plan 16 does birthdays only, spec `docs/superpowers/specs/2026-11-03-culvery-16-birthdays-design.md`. Other occasions are for later.
- Voice control (the user, 2026-10-16, a question): its own spec; no detail yet.
- Party mode (the user, 2026-10-15): one switch that sets the house up for a party: music on (Sonos), chosen smart plugs on, and so on. Like Holiday mode, it drives other services, so it needs their links first (Sonos from Plan 6; smart plugs have no link yet). Its own spec; no detail yet.
- Eufy robot vacuum (the user, 2026-10-16): start the Eufy robovac from the wall. Plan 11a, through Home Assistant, spec `docs/superpowers/specs/2026-10-26-culvery-11-hoover-heating-holiday-design.md`.
- Multi-day events (the user, 2026-10-16, a calendar tweak): easier to create on the wall, and more recognisable on the week view and Home (for example one bar across the days rather than a chip per day). Builds on "Adding events, later" under Plan 2b-2 (the Until… chip). Folded into Plans 9b and 9c (the user, 2026-10-20; spec 9 §2.1).
- Seasonal themes (the user, 2026-10-19): its own spec; no detail yet. Doorbell ring tones already note switching for Christmas and Halloween.
- Sonos room grouping (the user, 2026-10-19): group and ungroup Sonos rooms from the wall (Plan 6 left grouping in the Sonos app). Its own spec; no detail yet.
- The October 2026 redesign's speculative designs (the user, 2026-10-19), in `docs/design/2026-10-redesign/handoff.md` and `notes.txt`, to use when each feature is built: the Shopping list card (note 12); the One-tap tray and Settings › Home buttons (notes 13, 17) with Party mode, house Holiday mode (lights, heating, door chime), Start hoover and sound pads; the family slideshow and idle screen (note 14); multi-day events as bars across the week and "Day 2 of 3" on Home (note 31); Door's Clear history and auto-clear (done in Plan 15a), the latest-picture panel, Mark all seen and See full size (notes 30, 32); Music's Pause everywhere. Open decisions: the slideshow's place when every card shows, the night clock's grey and size, the placeholder sounds and actions.
- A home hub on the NAS (the user, 2026-10-15): Home Assistant set up on the DS225+ on 2026-10-26 for Plan 11 (the hoover and the Nest). Running one (for example Home Assistant) is possible if it helps. It could bridge Sonos, Hue, Arlo, the thermostat and smart plugs, with Culvery's providers talking to the hub instead of each device. Weigh it in each service's brainstorm; not needed for Sonos (Plan 6 talks to the speakers directly).
- **Sonos playlists (2026-10-21):** show the household's Sonos playlists on the wall, either inside Favourites or behind their own button on the Music tab. **Done 2026-10-23:** a Playlists section in the Favourites sheet.
- **The thermostat as an everyday control (the user, 2026-10-26):** Plan 11 uses the Nest only for Holiday mode; it may later become an extra control on the wall (temperature, boost).
- **A new name for Settings › Modes (the user, 2026-11-05, from the Plan 18 brainstorm):** Plan 18 puts the sound buttons on the Modes page, so it now sets up the whole One-tap tray and "Modes" no longer fits. Brainstorm a name (the redesign's was "Home buttons") at the end-of-v1 review.
- **The Home Assistant token's reach (from Plan 11a):** Culvery's Home Assistant token reaches everything the Culvery user can see. To narrow it: put the NAS and the tablet on a guest or IoT network, move Home Assistant to https://, and hide entities from the Culvery user where Home Assistant allows.
- **Ring through Home Assistant (2026-10-26, from the Plan 11 brainstorm):** if rings keep going missing, Home Assistant's Ring integration could replace reading Ring's notifications. It's unofficial and needs the Ring sign-in on the NAS.
- **Tapo smart plugs (the user, 2026-10-27):** next after Holiday mode; Party mode follows once the plugs are linked. Brainstormed as Plan 12 (spec docs/superpowers/specs/2026-10-27-culvery-12-smart-plugs-design.md).
- **A small rail redesign (the user, 2026-10-27, from the Plan 12 brainstorm):** the rail is filling up as each device adds a tab (Plugs is the next); a small redesign is likely soon.
- **Plugs in Holiday lights (the user, 2026-10-27, from the Plan 12 brainstorm):** maybe let Holiday lights (mimic presence) switch chosen plugs too, such as a lamp on a plug.
- **Recipes into the shopping list (the user, 2026-10-27):** extend Shopping with a curated list of recipes; tapping one has Culvery read the recipe page for its ingredients and add them to the shopping list.
- **A cupboard inventory (the user, 2026-11-23, from the Plan 24 brainstorm):** "this recipe requires 250g flour, based on previous purchases should we already have that?" Plan 24 only shows cupboard items as optional. Culvery knows what was added and ticked and when, with no quantities or pack sizes, and nothing of what is typed straight into Waitrose. Its own spec; no detail yet. The user's idea for it (2026-11-23): Grocy on the NAS as a ready-made database and API that Culvery drives and nobody opens. The shopping list keeps it up to date, each cupboard item has a minimum (flour 250g), and the result is a guide, not an exact count. Grocy's API has stock add and consume, a minimum per product, "add missing products to the shopping list" and "consume a recipe" (from a generated reference of its demo's API, not checked on a real install). Open for its brainstorm: the usual pack size bought per item, matching the wall's names to products, what counts as using something up, and whether the record sits in Grocy or in Culvery's own database.
- **A status tab (the user, 2026-10-28, from the Plan 12 walk-through):** "maybe we need some sort of status tab that's where extended detail like this lives": one place for the fuller story behind the short lines on tiles and rows, such as every Holiday step that failed or was missed, which plugs did not go back, and the Home Assistant link's state. Tiles keep one short line and point there. Its own spec; no detail yet. Would also give the rail redesign a case to weigh.
- **A Modes settings tab with custom modes (the user, 2026-10-29, from the Plan 13 walk-through):** **Done in Plan 15b (2026-11-03).** one Settings page for Holiday and Party mode, where the family can also add their own modes (each with its own plug, music and lights choices and a tile in the One-tap tray). Its own spec; no detail yet. Would fold the Party mode settings page and the Plugs tab's per-mode columns into one place.
- **Plan 18 left for later (2026-11-05):**
  - Pads on Sonos (the user chose the tablet speaker for now).
  - A Christmas seasonal theme, which would make Christmas music box Follow the theme's sound in December. **Done in Plan 21 (2026-11-12).**
  - A real sleigh-bell recording for Christmas, if the family finds one with a licence that allows it (generated sleigh bells didn't convince).
  - Birthdays override a doorbell set to one sound? Today only Follow the theme switches to Happy Birthday.
- **Plan 18 deferred minors (2026-11-05, from the build's reviews):**
  - Generators: the WAV normalise and write tail is copied across `tools/sound/*.py`; Happy Birthday sits about 92% of the chime's loudness (peak cap beats the RMS target).
  - SoundLibrary: the first folder read can overwrite a faster refresh; before it lands, a chosen tablet file shows "Not on this tablet any more"; a read failure in the init scope is unhandled; the shared-name check is case-sensitive; a capitalised `Halloween/` folder is ignored; same-named files drop the subfolder one.
  - SoundPlayer: a tablet doorbell that fails after starting gets no classic fallback; `prepare()` runs on the caller's thread; a stop tap during a pad's open is ignored and the sound then starts (a few ms); a pad tapped during the doorbell's own open relies on the pad gate.
  - Pads: the block state can be up to 60 s stale (ticker not minute-aligned); pads look playable before the first gate read; no 150 ms press flash anywhere (pads match the other tiles); Settings' Play failure is silent.
  - A hand-edited `builtin:happy_birthday` would ring at the door; `goneName` duplicates the door's `goneFileName`.
  - Tests: door module tests and StoredModePageTest are flaky under full-project load; some fixtures (`testSounds()` IO reads, `DoorQuietnessTest` waits) want timeouts; `home_tray_full` passes 4 modes and is silently cut to 2; small style nits (import order, a fully-qualified Context, a long lock comment).
  - `culvery-notes/sounds/prepare.sh`: hard-coded chime path, a silent abort on an empty source, single-pass loudnorm (±0.5 LU).

- **A shorter pause after ticking off a shopping item (the user, 2026-11-05):** a ticked item stays on the list, struck through, for a bit too long before it goes. It lasts as long as its Undo toast, `TOAST_WITH_ACTION_MS` (8 s, `core/plugin/.../Overlays.kt`), which every toast with an action shares, so shortening it for Shopping alone needs its own value (10 ruling 10 ties the row to the Undo).
- **November 2026 review: power, heat, battery and security (2026-11-06):** the full report is private, in `culvery-notes/culvery-review-2026-11.md`; security details stay there, not in this public file.
  - **Decision 9 measured:** camera wake-up off 4.5 %/h, on 7.6 %/h (people walking past, 6 wakes in 2 h), the night clock 4.2 %/h; no heat (thermal status 0 throughout). The drain test was met (+3.1 %/h), the heat tests weren't. **Ruling (the user): keep camera wake-up on by default and fix its cost** in a later plan:
    - P1: polling never stops while the screen is dark, at night or on Holiday. Sonos is polled every 2 s on a new connection each time, about 470 MB in and 290 MB out a day on the home network.
    - P2: open the camera at the lowest resolution and frame rate the HAL offers, and log what it got.
    - P9: the camera hits a device error about every 10 minutes some afternoons and evenings, then stays closed for `CAMERA_RETRY_MS` (5 min); log the error code and retry sooner after a device error.
  - **Power findings still to rule on:** P3 (the hidden Home screen keeps drawing; measured small), P4 (no backoff when a device or the internet is down; a log line every 2 s), P5 (bins can miss a day after an overnight internet cut), P6 (Hue full read every 60 s with new TLS handshakes), P8 (the Home Assistant socket stays open around the clock).
  - **Security findings to rule on:** October's I1–I3 and M1–M12 re-checked, and N1–N13 new since 9990fee, ranked in the private report.
- **A theme's playlist in place of Shuffle everything (the user, 2026-11-24):** "selected a theme playlist to replace the 'shuffle everything' button". Read as (mine, to confirm at the brainstorm): each seasonal theme can have a chosen Sonos playlist, and while that theme is on, the Music card's Shuffle everything button plays that playlist instead. Its own spec; no detail yet. Builds on Seasonal themes and Plan 21 (Christmas).
- **A Tapo TD21 doorbell (the user, 2026-11-24, a question: "can we integrate that"):** checked on the web the same day, nothing tested on hardware.
  - **The ring and motion:** yes, the way Ring works today: the Tapo app on the tablet, a second door provider reading its notifications. The TD21 has no public or local API for the button press (TP-Link: "the Tapo API is not open to the public"); the Home Assistant Tapo integration lists an unconfirmed UDP 20005 broadcast.
  - **A picture with the ring:** unknown until a real Tapo notification is captured on the tablet (Check notifications in Settings › Door does this). Tapo's rich notifications with a snapshot have needed Tapo Care on other models.
  - **Live video on the wall:** no. The TD21 is battery-powered and Tapo keeps RTSP and ONVIF off its battery models; the wired TD25 got RTSP when hard-wired.
  - **To do before buying or building:** install the Tapo app on the tablet, capture a ring and a motion notice, and see what they carry. Its own spec if it goes ahead.
  - **Checked further (2026-11-24, web only):** on Tapo's other doorbells (D205, D130) a notification carries a snapshot only with a paid Tapo Care plan; nothing found for the TD21 itself, so assume the same. A Tapo hub (H200 or H500; TP-Link lists the TD21 as compatible) with Home Assistant's unofficial Tapo: Cameras Control integration is the other route: users report a D230 found through the hub and a live stream through go2rtc, with the hub dropping offline every few days and the battery draining fast; the press event through the hub is unconfirmed. Culvery would then read the door from Home Assistant, a new door provider, as "Ring through Home Assistant" above would.
- **A Reolink battery doorbell through Home Assistant (the user, 2026-11-24: no wiring at the door, and "I really want to avoid going back to Ring"):** checked on the web the same day, nothing tested on hardware.
  - Home Assistant's official Reolink integration lists the Battery Video Doorbell (2nd Gen) as working with a direct link, and the first Video Doorbell (Battery) through a Reolink Home Hub, Home Hub Mini or Home Hub Pro. It has a Visitor sensor for the press, pushed (webhook when direct, TCP push through a hub), polled every 60 s as a fallback.
  - A stream or a snapshot wakes the doorbell and uses battery; the docs warn against a stream on a wall panel that is always on. So: a snapshot at the ring, live video only when someone opens it, never a standing stream.
  - Culvery's side: a door provider that reads the Visitor sensor and asks for one snapshot from Home Assistant, in place of reading notifications. Its own spec. Supersedes the Tapo TD21 idea unless the user says otherwise.
  - Unknown until tried: how long the press takes to reach Home Assistant, how long a snapshot takes from a sleeping doorbell, and battery life with a snapshot per ring.
- **Cooking: the recipes we're making (the user, 2026-11-24, brainstormed):** "some way we can indicate that a recipe is currently on the shopping list and then remove it once its items are ticked off… differentiate between duplicate items for different recipes and also understand that some items might have been removed or added". Asked what it is for: "knowing what I was cooking"; and "just a set of recipes - no days". Settled so far: Add puts the recipe in a Cooking set and the tablet remembers the items it needed (ones already on the list too); the card says how many are still to buy, then "Ready to cook" once they are ticked or removed; a shared item counts for each recipe that needs it; Add again extends the set. Proposed, not yet confirmed (mine): a Cooked button takes it out, and it drops out seven days after it became ready; a "We're cooking this" button for a recipe with nothing to buy; a Cooking section at the top of Recipes and perhaps a line on Home's Shopping card; remembered on the tablet, not in Google Tasks. Its own spec and plan.
- **Amounts with brackets (from Plan 24b's tablet run, 2026-11-24):** "500g (1 lb) cherry tomatoes" is not split into a name and an amount; teach the ingredient reader an amount followed by a bracketed alternative.
