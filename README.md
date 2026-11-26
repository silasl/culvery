# Culvery

A wall-mounted Android tablet app for running a family home. Built as a set of modules so new services (calendars, lights, cameras…) plug in without touching the rest of the app, and nothing about a particular household is baked in.

- Design reference: `docs/design/house_hub_handoff/`
- Spec: `docs/superpowers/specs/2026-09-23-culvery-v1-design.md`
- Plans: `docs/superpowers/plans/`

## Build and run

Requirements: JDK 17, Android SDK platform 35.

```bash
./gradlew assembleDebug testDebugUnitTest
./gradlew :app:installDebug
```

Use `testDebugUnitTest`, not `test` — release unit tests don't include the Compose test activity.

A release build is signed with your own key, shrunk by R8, and logs only warnings and errors: `./gradlew :app:assembleRelease` once the signing properties are set (`docs/setup/release.md`). Without them, any release task stops at once and says what to set; debug builds and the tests never need them. To time a release build's start-up, install the signed release on a running emulator or tablet, then run `tools/measure-release.sh [serial]` (default `emulator-5554`): it does warm-up starts, then times each start until Home has drawn its cards, and counts Play services crashes.

A fresh install opens the setup wizard before anything else: Welcome, Home location (town search, through Open-Meteo), You (the first Admin and their PIN), Household, Connect a calendar, Review calendars, Done. Each step saves as it goes, so a restart resumes where setup stopped; after the first Admin exists, a restart asks for their PIN once. An install from an earlier build that already has an Admin goes straight to Home. To run setup again, clear the app's data (`adb shell pm clear uk.co.siland.culvery`).

In debug builds Welcome also offers **Use a sample household**: **Alex** (Admin, PIN 1234), **Sam** (Adult, PIN 2468), **Mia** (Child, PIN 1357), London, and a "Sample calendar" connection showing the design hand-off's week, with its "Family calendar" as the main calendar. The sample calendar keeps changes in memory and forgets them when the app restarts. Release builds offer no sample and include no sample calendar.

Once a home location is set, Home's header shows the weather now and the Forecast card shows today and the next two days, from Open-Meteo every 30 minutes (5 minutes after a failed try); offline, both carry on from the last forecast for as long as it covers today, and after a change of town the old town's weather is never shown. If the first forecast for the home can't be fetched, the card says "No forecast yet — check the tablet’s Wi-Fi." until a fetch gets through. The clock, the date and the theme follow the household's time zone, and the theme turns dark at that day's sunset and light at sunrise (07:00 and 19:00 until today's sun times are known, and on a day without a sunset).

To see what the tablet does while a calendar can't be reached, a debug build can take the sample calendar offline and bring it back: `adb shell am broadcast -n uk.co.siland.culvery/.DebugOfflineReceiver --ez offline true` (or `false`). Changes made meanwhile show as syncing and are sent once it is back. This switch is debug-only and reached only over adb; it has no counterpart in the app's UI.

To connect a real Google account, first set up a Google Cloud project with an Android client for your debug key (`docs/setup/google-calendar.md`), add the family's Google account to the device (Settings › Accounts), then connect it in the wizard's Connect step, or later in Settings › Calendars (Admin PIN). Connecting removes the sample calendar, with its events and queued changes, for good. Settings › Calendars says who each calendar is for, shows or hides it, picks the main calendar ("Use for new events"), and disconnects (dropping its queued changes; Google keeps the grant until you remove it, see `docs/setup/google-calendar.md`). A calendar hidden on the tablet stays hidden until it is ticked or unticked again in Google Calendar. Release builds offer Google Calendar only, through a second Android OAuth client for the release key (`docs/setup/google-calendar.md` §4). Connecting and reconnecting always ask for an Admin's PIN. A calendar is mapped to a person when its name contains theirs as a whole word, so a name that is also a common word ("May", "Will") can map a calendar like "May half term" to that person; change it in Settings › Calendars. A calendar the account still lists but whose events Google refuses shows on its own row in Settings › Calendars with **Hide this calendar**; its connection stays healthy.

The Calendar tab shows this week and steps ahead a week at a time, up to three weeks on; it comes back to this week after 2 minutes untouched (never while TalkBack is on) and at midnight. Any later date can still be added through **Pick date…**.

## Screenshot tests

Compose screens are checked against PNG baselines with [Roborazzi](https://github.com/takahirom/roborazzi) under Robolectric at the tablet's 1280×800 dp.

```bash
./gradlew testDebugUnitTest verifyRoborazziDebug   # the standard gate: unit tests, then compare against the baselines
./gradlew compareRoborazziDebug                    # write *_compare.png diffs to <module>/build/outputs/roborazzi/
./gradlew recordRoborazziDebug                     # accept the current rendering as the new baselines
```

Baselines live in `<module>/src/test/screenshots/` and are committed. Re-record only after looking at the diff. The baselines are recorded on Windows: Robolectric's native graphics render slightly differently on other operating systems, so record and verify on Windows. Don't rely on `./gradlew check`: it also runs release unit tests, which cannot run Compose tests.

DM Sans is a variable font: `Font(resId, weight)` alone leaves its `wght` axis at the file's default, so every weight would render the same. Each `Font` in `core/ui`'s `Type.kt` sets `variationSettings` explicitly — don't drop that when adding weights.

## Modules

| Module | Purpose |
|---|---|
| `:app` | Activity, kiosk mode, nav rail, Home grid, wiring only |
| `:core:ui` | Design tokens, DM Sans, Material Symbols, shared components |
| `:core:plugin` | `Capability`, `SetupStep`, `SettingsPage`, `HomeCard`, `HeaderItem`, `Daylight`, `HouseholdClock` (the one minute ticker, in the household's zone), `FirstDraw`, `HomeApp`, `ProviderDescriptor`, `Connection`, `ConnectionHealth`, `ShellNavigator`, `OverlayHost`, `Toaster`, `Startable` |
| `:core:google` | The Google sign-in the calendar and the shopping list share: `Authorizer`, `TokenSource` (scopes per call), `GoogleAccounts`, `rememberGoogleScreens`; Play services, nothing stored |
| `:core:homeassistant` | The Home Assistant link the hoover and the heating share: the saved address and token (`HomeAssistantSettings`), the address rule, a reader for its answers (`HaJson`), a redacted debug capture |
| `:core:house` | The seams Holiday mode and Party mode reach the lights, heating, hoover, speakers and calendar through (`HouseLights`, `HouseHeating`, `HouseHoover`, `HouseMusic`, `MultiDayEvents`, `HouseMode`, `HousePlugs`, `BinCollections`), the modes that can list plugs (`HouseModeInfo`), the switches that keep two modes from being on together (`HouseModeSwitch`), and the `holiday.mode` and `party.mode` permission names; no behaviour of its own |
| `:core:household` | People (with role and PIN hash), Family, home location, the household's time zone (`HouseholdZone`) — `household.db` |
| `:core:access` | Permissions, PIN hashing, lockout, 2-minute session, PIN pad |
| `:core:setup` | The first-run wizard, two-pane Settings, the core pages (Home location, People, Tablet lock), `SetupState`, `LocationSearch` |
| `:capability:calendar` | Calendar contract (read and write), `calendar.db` cache and outbox, 5-minute sync, event editor, Home cards, Calendar tab, event detail and add/edit sheets |
| `:capability:calendar-testkit` | `CalendarProviderContractTest`, the tests every calendar provider must pass |
| `:capability:weather` | Weather contract (`WeatherProvider`), `weather.db` (the last forecast, for the place it was fetched for), the 30-minute fetch, the header item, the Forecast card, today's sun times (`Daylight`) |
| `:capability:music` | Music contract (`MusicSystem`, with grouping and regrouping speakers), the saved household (`music_settings`), the Music tab, lowering for the doorbell, `MusicHouseSeam` (`HouseMusic`: Party's group and putting it back) |
| `:capability:lights` | Lights contract (`LightsSystem`), the saved bridge (`lights_settings`), the Lights tab, Holiday lights, `LightsModes` (a mode’s scene, on-at-a-percent or off choices, put back only where the bridge still shows them as left) |
| `:capability:shopping` | Shopping contract (`ShoppingProvider`), `shopping.db` (the connection, the last read, the queue of unsent changes, what is learned), `ShoppingLock` |
| `:capability:reminders` | Reminders: `reminders.db` (the reminders, the bins reminder and the collection it keeps), the engine that shows a card on the wall, chimes and holds it for night, Holiday mode and the door ring, the Reminders tab at rail position 25 with its add and change forms and the bins sheet, the `reminders.add`, `reminders.add.self`, `reminders.change`, `reminders.change.own` and `reminders.bins` permissions; depends only on `:core:*` |
| `:capability:hoover` | Hoover contract (`HooverSystem`), the chosen hoover (`hoover_settings`), the words for its states, the `hoover.start` permission, the Hoover capability (no tab) |
| `:capability:heating` | Heating contract (`HeatingSystem`), the chosen thermostat (`heating_settings`) |
| `:capability:plugs` | Plugs contract (`PlugSystem`), the added plugs, each mode's Leave, On or Off and the notes that put plugs back (`plug_settings`), `PlugsHouse` (`HousePlugs`), the `plugs.switch` and `plugs.manage` permissions, the Plugs tab (55) |
| `:capability:holiday` | Holiday mode: its record (`holiday_settings`), `HolidayHouse` (turning on and off, the scheduled steps and their retries, `HouseMode`), the per-minute scheduler, the back date picked from the calendar, the `holiday.mode` permission |
| `:capability:party` | The stored modes, Party mode first: the modes store and the on mode's record (`party_settings`), `StoredModesHouse` (turning a mode on and off, what to put back after a restart, the plugs retry), `StoredModeActions` (one tap, a PIN only where needed), `ModesShelf` (up to four modes in the tray), the tiles, Settings › Party mode, the `party.mode` permission; depends only on `:core:house` |
| `:provider:calendar-fake` | Debug-only sample calendar (the hand-off's week, relative to today) |
| `:provider:calendar-google` | Google Calendar API v3 over OkHttp; sign-in and tokens through Play services, nothing stored |
| `:provider:heating-homeassistant` | The thermostat from Home Assistant: its state and Eco line, `setEco` with its 30-second check, the Thermostat picker |
| `:provider:plugs-homeassistant` | The plugs from Home Assistant: each switch's state and watts (the sensor found by name), the switch with its 30-second check, the list of switches to add |
| `:provider:hoover-homeassistant` | The hoover from Home Assistant: its state, the battery sensor found by name, Start with its 30-second check, the Hoover picker |
| `:provider:shopping-google-tasks` | The shopping list in Google Tasks over OkHttp: a list called Shopping, found or made when it is turned on; sign-in through `:core:google` |
| `:provider:weather-openmeteo` | Town search (geocoding) and the forecast through Open-Meteo (no key) |

Rules, enforced when Gradle configures the project (`build-logic/convention/src/main/kotlin/ModuleBoundaries.kt`):
- `:core:*` depends only on `:core:*`.
- `:capability:X…` depends only on `:core:*` except `:core:homeassistant` (only providers talk to Home Assistant) and its own family (`:capability:calendar-testkit` → `:capability:calendar`). Never on a provider, not even in tests.
- `:provider:X-…` depends only on `:core:*` and `:capability:X`, plus `:capability:X-testkit` in test configurations.
- `:app` may depend on anything.

Breaking a rule fails the build with `Module boundary: <from> must not depend on <to>`. Each module that stores data owns its own database file.

`calendar.db` stores user configuration (connections, mappings, the main calendar) and queued changes (the `outbox` table; the `event` table is only ever a copy of what the provider has). Since v5 each calendar also remembers its tick in the service when last seen, so the daily refresh changes whether it shows only when that tick changes. A queued change's 48-hour age doesn't count time its connection spent waiting for sign-in, so a lapse over a weekend drops nothing. Every schema version bump ships a hand-written Room `Migration` in `db/Migrations.kt` with a `MigrationTestHelper` test in `CalendarMigrationTest`; never use destructive fallback. `CalendarMigrationTest` runs that helper with the driver-based `AndroidSQLiteDriver`, because androidx.sqlite 2.6.x's default driver mis-handles Windows paths. Room exports each schema version to `<module>/schemas/`, and those files are committed.

## Adding a capability

1. Create `capability/<name>/build.gradle.kts` with `id("culvery.android.library")`, `id("culvery.android.compose")`, `id("culvery.hilt")`, and depend on `:core:plugin` (plus `:core:access` if it has actions).
2. Implement `Capability` (tab, icon, `order`, `hasTab`, Home `cards()`). Card and tab UI move the shell through `LocalShellNavigator.current.openTab(id)` / `.openSettings()`. Sheets open through `LocalOverlayHost.current.show { … }` (draw them with `HhSheet`). Draw buttons with `HhButton` (say what it sits on: `on = ButtonSurface.Bg` on a page or a sheet), list rows with `HhListRow` and section labels with `HhSectionLabel`, all in `:core:ui`, so the role, the 48 dp target and the contrast come with them. Short messages go through the injected `Toaster`, from the code that knows the outcome (a view model or an `@ApplicationScope` job), so the toast still shows if the sheet has closed. Background work (sync loops) is a `Startable` bound `@IntoSet`; the app starts it once at launch. A capability can add wizard steps and Settings pages by returning `SetupStep`s and `SettingsPage`s from `setupSteps()` and `settingsPages()` (`:core:setup` places them by `order`: core steps 0–399, capabilities 400 and up, Done 1000; Settings pages Home location 0, People 100, Other integrations 480, Tablet lock 900). Items on the right of Home's header come from `headerItems()` (placed by `HeaderItem.order`: weather 10, then indoor climate 20).
3. Bind it: `@Binds @IntoSet abstract fun bind(impl: MyCapability): Capability` in a Hilt module.
4. If it has actions, implement `PermissionSource` and bind it `@IntoSet` too; call `AccessControl.authorise("<name>.<action>")` before acting.
5. `include(":capability:<name>")` in `settings.gradle.kts` and add it to `:app` dependencies.

No other module changes.

## Adding a calendar provider

A provider connects one kind of calendar service (Google, ICS, CalDAV…) to the Calendar capability. Nothing outside the new module changes except `settings.gradle.kts` and `:app`'s dependencies.

1. **Module.** Create `provider/calendar-<name>/build.gradle.kts`:
   ```kotlin
   plugins {
       id("culvery.android.library")
       id("culvery.android.compose")
       id("culvery.hilt")
   }

   dependencies {
       implementation(project(":capability:calendar"))
       implementation(project(":core:plugin"))
       implementation(project(":core:ui"))
       testImplementation(project(":capability:calendar-testkit"))
   }
   ```
   and `include(":provider:calendar-<name>")` in `settings.gradle.kts`.

2. **Implement `CalendarProvider`:**
   - `descriptor`: a stable, unique `id` such as `calendar.<name>` (it is stored with each connection, so never change it), a display name, a Material Symbols icon, and `features` (`READ`, plus `WRITE` if it implements `CalendarWriter`).
   - `ConnectScreen(existing, onConnected, onCancel)`: collect whatever the service needs and call `onConnected(Connection(id, providerId = descriptor.id, label, config))`. Use a new UUID for `id` when `existing` is null; when it is non-null the user is reconnecting that connection, so keep `existing.id`. Keep secrets out of `config`. Put the signed-in account in `config[CONFIG_ACCOUNT]` for Settings to show. Set `ProviderDescriptor.userConnectable = false` for a provider nobody should connect from Settings (the debug sample).
   - `sources(conn)`: the calendars in this connection, with ids that never change between calls. Set `shown` (ticked in the service) and `primary` (the account's own calendar, at most one): connecting maps every source by name to a person or Family, shows the ticked ones, and makes the primary the main calendar. A daily refresh follows later ticks, additions and removals.
   - `sync(conn, source, range, cursor)` must:
     - with `cursor == null`, return every event that overlaps `range` (local dates in `range.zone`, end exclusive), and only those, with `fullReplace = true` and, if the service supports it, a cursor for next time;
     - with a cursor, return only changes (`upserts`, `removedIds`) with `fullReplace = false`, or `fullReplace = true` only if the service forces a full resync (e.g. Google's HTTP 410). These incremental upserts MAY lie outside `range` (Google's `syncToken` can't carry `timeMin`/`timeMax`); after each pass the app deletes stored events that end before the window or start after what the last full sync read;
     - give timed events as `EventTime.Timed(instant)` and all-day events as `EventTime.AllDay(date)` with an **exclusive** end date (a one-day event on the 23rd ends on the 24th);
     - expand recurring events into occurrences with distinct `remoteId`s and `recurring = true`;
     - throw `NeedsSignInException` for auth failures and `UnreachableException` for network failures, or `SourceGoneException` (an `UnreachableException`) when the service refuses this one source while the connection still answers (the app marks that calendar's row in Settings › Calendars "Can't read this calendar" with **Hide this calendar**, refreshes the connection's calendar list the first time, and keeps syncing the other calendars), and nothing else. Set `recurrenceRule` to the series' RRULE line when you know it: the detail sheet describes it ("Every week").
   - `sources` and `sync` must be main-safe and cancellable: no uninterruptible blocking I/O. The app calls them on `Dispatchers.IO` under a 60-second timeout and treats a timeout as unreachable.
   The app handles storage, the sync schedule (every 5 minutes and on start), the range and error display. The tablet shows yesterday to 28 days ahead; a full sync (`cursor == null`) reads that window and 42 days more, and the app passes the cursor back only while what that full sync read still covers the window, in the same time zone, so a full sync comes about every six weeks.

3. **Writing (optional).** If the service can write, declare `Feature.WRITE` and implement `CalendarWriter` (often on the same class):
   - `providerId` equals `descriptor.id`.
   - `create`, `update` and `delete` write to one source. `forPerson` and `createdBy` are household person ids to store with the event (Google: `extendedProperties.private`), and the next sync must return them unchanged. Never write names.
   - `update(…, fields)` changes only the given `EventField`s (`TITLE`, `TIMES`, `FOR_PERSON`) and keeps everything else, the `createdBy` tag included (Google: a PATCH of just those keys). The tablet sends only what the person touched, so a change made on a phone to anything else is kept.
   - `find` returns the event as the service holds it, or null when it doesn't exist or was deleted.
   - `EventDraft.forPersonColor` is the person's colour; use it if the service can colour events (Google: the nearest `colorId`).
   - Throw `WriteRejectedException` for a permanent refusal (including a source that is unknown or read-only), `NeedsSignInException` for auth failures, and `UnreachableException` for network failures and for "try later" answers (Google: 429, 403 rate limits, 5xx). Nothing else.
   - Deleting an event that is already gone succeeds (Google: treat 404 and 410 on a delete as success).
   - `create` takes a client key: use it as the event's id, so the returned `remoteId` equals it, and when a create repeats a key already used on that source, return the event that key made instead of making a second (Google: `events.insert` with `id = clientKey`; a 409 means it exists, so fetch and return it). The app sends a create again with the same key when it never heard back, so this is what stops duplicates.
   - A create never recreates a deleted event: when the key belonged to an event since deleted, throw `WriteRejectedException` (Google: the 409's event is cancelled). Nor does an update: if the service would accept a change to a deleted event (Google answers a PATCH on one with 200), look the event up first and refuse with `EVENT_GONE`.
   - Every call must return promptly when its caller is cancelled: cancel the network call with it (OkHttp: enqueue inside `suspendCancellableCoroutine` and cancel from `invokeOnCancellation`), and keep the calls main-safe (read bodies off the main thread).

   Bind it next to the provider: `@Binds @IntoSet abstract fun writer(impl: MyCalendarProvider): CalendarWriter`. The app writes only to the household's main calendar (the `master` flag in `calendar.db`), and only non-recurring events. It tries the writer for 10 seconds, then queues the change and retries with backoff (30 s, 1 min, 2 min, then every 5 min), delivering each event's changes in order. A change still queued after 48 hours (not counting time the connection waited for sign-in) is dropped with a toast.

4. **Register it** in the module:
   ```kotlin
   @Module
   @InstallIn(SingletonComponent::class)
   abstract class MyCalendarModule {
       @Binds @IntoSet abstract fun provider(impl: MyCalendarProvider): CalendarProvider
   }
   ```

5. **Prove it** with the shared contract suite in `src/test`:
   ```kotlin
   class MyCalendarProviderContractTest : CalendarProviderContractTest() {
       override fun provider() = …            // a provider backed by recorded fixtures, not the network
       override fun connection() = …
       override fun range() = DateRange(start, start.plusDays(16), zone)
       override fun sourceWithEvents() = …
       // Optional: leave any of these out (they default to null) and the matching check is skipped.
       override fun outOfRangeEventTitle() = …
       override fun recurringTitle() = …
       override fun simulateAuthFailure() = { … }
       override fun simulateUnreachable() = { … }
       // WRITE providers only; the ten write checks fail if these are missing.
       override fun writer() = …
       override fun writableSource() = …
   }
   ```
   Run `./gradlew :provider:calendar-<name>:testDebugUnitTest`. `:provider:calendar-fake` and `:provider:calendar-google` (through a fake Google server on `MockWebServer`) are worked examples. The suite has no cancellation check: prove it in the provider's own tests against its HTTP double, as `GoogleApiTest.cancellingTheCallerCancelsTheHttpCall` does.

6. **Ship it**: add `implementation(project(":provider:calendar-<name>"))` to `app/build.gradle.kts` (or `debugImplementation` for debug-only providers).

## Tablet lock (kiosk mode)

Release builds pin the app to the screen (Android "screen pinning") once setup is complete, so the first Google connection happens outside it. Setup's Done step, and Settings › Tablet lock, offer **Choose home app**, which asks Android's own question: with Culvery as the default home app, a reboot, a power cut or a crash comes back to Culvery, and every return to the front pins it again. Culvery keeps a single instance on screen once it is the home app. **Settings › Tablet lock › Use other apps** (Admin PIN, always asked) unpins it and says so in a toast; as the home app it stays in front with the system bars showing, and pins again once it has left the front and come back. **Change home app** (Admin PIN, always asked) gives the tablet back its normal launcher, and unpins Culvery while Android's dialog shows. While Google's account chooser shows during Connect or Reconnect, Culvery leaves screen pinning and pins again when it is back in front (as device owner it stays pinned: Google Play services is allowed in only while the chooser is open; Choose home app and Change home app unpin in both setups).

On Android 15 (seen on the API 35 emulator; earlier versions not checked), screen pinning asks "App is pinned" after every restart before it pins, and anyone can tap "No thanks". Making Culvery the device owner avoids the prompt, so it is the recommended setup for a wall tablet.

Screen pinning can also be undone by holding **Back + Overview**. To stop a child doing that, on the tablet: set a screen lock (PIN), then turn on **Settings › Security › Other security settings › Pin windows › Ask for PIN before unpinning**. Unpinning then drops to the lock screen.

The wall tablet should be set up with Culvery as device owner, on a freshly reset tablet (`docs/setup/release.md` §6): it then pins with no confirmation and no exit gesture, and stays in lock-task while Google's account chooser is open. Undoing that needs a factory reset. With screen pinning instead, it unpins while Google's account chooser shows. In both setups Choose home app (an Admin signed in) and Change home app (a fresh Admin PIN) unpin Culvery while Android's dialog shows, and a Home or Overview press from that dialog leaves it unpinned until it next comes to the front; that gap is accepted, with no re-pin timer, so do the home-app step once at setup and sign out afterwards.

## PINs

- Everyone can have their own 4-digit PIN. PINs must be unique in the household because the PIN identifies the person. The pad submits on the 4th digit.
- Each person has one of eight colours, and no two share one; so a household has at most eight people. Every household must keep at least one Admin with a PIN.
- Viewing never needs a PIN. Changing things does.
- A session lasts 2 minutes after the last PIN-checked action; while Settings is open, every touch in it (its sheets and PIN pads included) restarts the 2 minutes, or 10 minutes while an open sheet has unsaved changes. 20 seconds before Settings closes it shows "Settings closes in 20 seconds. Touch the screen to stay." With TalkBack on, moving between items counts as a touch, and Android's "Time to take action" (Settings › Accessibility) can make every wait longer, up to 10 minutes, and never shorter; the PIN pad's wait follows it too. During setup the first Admin stays signed in until Done, or until 10 minutes pass without a touch; the wizard then asks for their PIN to carry on. While someone is signed in, the status bar shows their name and role and a **Sign out** link. Settings closes when the session ends.
- A sheet or picker left open over Home or the Calendar tab closes after 2 minutes untouched, or after 10 minutes with unsaved changes ("This closes in 20 seconds. Touch the screen to keep your changes." 20 seconds before). A PIN pad cancels after 2 minutes untouched. Google's connecting card never closes by itself.
- Calendar changes follow the roles: Admins and Adults can add events for anyone, and change, delete and choose who any event on the main calendar is for; a Child can add events only for themselves, edit or delete only events they added (and can't move one to someone else), and can't choose who an event is for. A refused change says why in a toast and signs the person out, so the next tap asks for a PIN. Events from other calendars, and repeating events, can't be changed on the tablet, and an event over several days can have only its title and who changed.
- Using other apps (Tablet lock), changing the home app, connecting or reconnecting a calendar, adding or removing someone, changing a role and setting, changing or removing a PIN always ask for a PIN, even mid-session; renaming, recolouring and reordering people don't. Changing your own role or PIN, or removing yourself, signs you out.
- 5 wrong or refused PINs lock the pad for 30 seconds, doubling each time up to 16 minutes (a lock set further ahead than that, after the clock went back, has expired). Only a PIN that is allowed to do the thing clears the count. A PIN that is right but not allowed to do the thing ("That PIN can’t do this. Ask an Admin.") names no one and counts towards the lockout like a wrong one.
- This is kid-proofing, not strong security.

**Forgotten PIN:** an Admin can reset anyone's PIN in Settings › People. If every Admin has forgotten theirs, clear the app's data (Android Settings › Apps › Culvery › Storage › Clear data). That wipes all configuration and starts setup again.

## Reminders

A reminder is a few words, who it is for, a day and a time. It can repeat with the same choices as a calendar event: doesn’t repeat, every week, every 2 weeks, every month on the nth weekday, every year, or every day. With every week or every 2 weeks, seven day chips let you pick several days ("Every week, on Mon, Wed"). Calendar events repeat on chosen days too.

**From an event:** every event’s card has **Add reminder**, which opens the reminder form filled in from the event. Once the event has one, the button reads **Change reminder**. An event has one reminder. Bin collections have their own and don’t show the button.

**What follows the event:**
- Delete the event on the wall or on a phone, and the reminder goes with it.
- Move the event, and the reminder moves too, keeping its gap before the event.
- Change a repeating event’s time or repeat on a phone, and the reminder follows (one with its own repeat only shifts).

**What doesn’t:**
- One date of a series skipped or moved.
- A change of title or people.
- Google’s "this and following events", which makes a new series; the old one ends and its reminder ends with it.

Deleting a reminder leaves its event alone.

## Home Assistant

Settings › Home Assistant links Culvery to a Home Assistant on the home network: its address and a token made for Culvery. Check saves the link after an Admin PIN.

**Linking over https:** turn on https in Home Assistant, type its address starting `https://` with the port you chose, and press Check. The PIN pad shows the certificate's fingerprint; check it matches Home Assistant's own, then enter an Admin PIN to trust it. Culvery then recognises this Home Assistant by that certificate, and the page says "Linked over https." with the fingerprint. An address starting `http://` is refused while an https link is saved. If the certificate changes, the rows say so; press Check, compare the new fingerprint and enter an Admin PIN to trust it.

**Forget this Home Assistant:** a quiet button on the page while linked. It asks a fresh Admin PIN, then removes the address, the token and the certificate, so the link can be set up again over http or https. The devices picked on the page are kept.

## Privacy

Open-Meteo (town search and weather; no key, no account) receives the town typed into the search, and then the home's coordinates and time zone with each forecast request, every 30 minutes. Beyond the tablet's IP address, which any web request reveals, nothing that identifies the household or its people is sent to it. Neither the town, the coordinates nor the time zone is written to the app's log.

Google Calendar is asked only for the fields the tablet shows, compressed, about every five minutes per calendar; a full read happens when a calendar is connected, after a change of time zone, or about every six weeks. A release build logs only warnings and errors, naming exception types, HTTP codes and internal ids: never a person, calendar, account, town, coordinates or time zone.

## Homepage and privacy policy

`docs/index.html` and `docs/privacy.html` are served by GitHub Pages from `main` `/docs` at https://silasl.github.io/culvery/ once the repository is public and Pages is on. Google's OAuth Branding uses those two URLs, with `silasl.github.io` as the authorised domain.

## Licences

DM Sans: SIL Open Font License (`core/ui/licenses/OFL-DMSans.txt`). Creepster: SIL Open Font License (`core/ui/licenses/OFL-Creepster.txt`), for the Halloween clock; from google/fonts at commit 6157dfaa640ca5738b4d1a7070fe389c3036d7fc, `Creepster-Regular.ttf` sha256 402aeb734586c74aecd3dbdc454589b1fb12e2e1c71f782fd019ae68066d9f44. Cherry Bomb One: SIL Open Font License (`core/ui/licenses/OFL-CherryBombOne.txt`), for the birthday clock; from google/fonts at commit 3dd78844021e948ceb633d1dcee3f7885561b5d9, `CherryBombOne-Regular.ttf` sha256 9596c6793eb0335057d655b13751ce7ccb50ef0cd15cb52c58465fb62de2bb8f. Mountains of Christmas: Apache License 2.0 (`core/ui/licenses/Apache-MountainsOfChristmas.txt`), for the Christmas clock; from google/fonts at commit 85402ba9968a3ac7e32e4a5be29abc1298f52a3a, `MountainsofChristmas-Bold.ttf` sha256 4c6126f43c650c81d236fd04ffc2fccbc3f37438c304cafad6894a835c2250ef. Material Symbols: Apache 2.0 (`core/ui/licenses/Apache-MaterialSymbols.txt`), subset to the glyphs Culvery uses (`tools/fonts/README.md`). The app icon is the project's own artwork (`tools/icon/`). The generated `.dc.html` files and `support.js` in `docs/design/house_hub_handoff/` are kept locally, not in the repository.
