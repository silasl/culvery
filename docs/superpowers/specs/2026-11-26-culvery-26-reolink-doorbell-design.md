# Culvery 26: the Reolink doorbell — design

**Date:** 2026-11-26. **Follows:** Plan 5 (`2026-10-14-culvery-5-ring-doorbell-design.md`, the Door feature), Plan 11 (the Home Assistant link), Plan 19 (power). **Branch:** `plan-26-reolink-doorbell`, from `main` at cee7c7ee, in the one checkout (no worktree). Calls marked **(my call)** were not put to the user.

## 1. What and why
The household has replaced its Ring doorbell with a Reolink Battery Video Doorbell (2nd Gen), added to Home Assistant with its Reolink integration and no hub. The user: "a ring gets picked up by the tablet and shows a thumbnail as per the current Ring behaviour"; "This is replacing the Ring so you can disable the ring integration for now."

Ring reaches the wall through the Ring app's notifications on the tablet. The Reolink has no such route worth using: its press is a sensor in Home Assistant, and its picture is a camera entity there. So the Door feature gets a second kind of doorbell, heard through Home Assistant.

**Tested by the user on the real doorbell (2026-11-26, firmware `v3.0.0.7261_26092204`):** the Visitor sensor turns on at each press with the doorbell asleep beforehand, and after a Home Assistant restart. The "Snapshots fluent" camera entity, off by default, is turned on and shows a picture.

## 2. Goals, non-goals, anti-goals
- **Goals:**
  - A press shows the ring card, chimes and is kept in the Door tab, exactly as a Ring press does today.
  - The picture is added to the card and the row when it arrives.
  - Movement at the door is kept in the Door tab with its picture, as Ring's is.
  - Settings › Door shows the Reolink's connect steps and says when the doorbell can't be heard.
  - Ring is left out of the app; its module and tests stay in the repo.
- **Non-goals:**
  - Two doorbells at once, or choosing between them on the wall.
  - Live video, two-way talk, or the doorbell's recordings.
  - Video to the NAS (the user: "let's skip the video storage for a while"; an SD card for now).
  - Changing any of the doorbell's settings from the wall.
  - Catching up on a press that happened while the connection was down (§5.5).
- **Anti-goals:**
  - A press missed or late because the screen was dark (Plan 19's anti-goal stands).
  - A request to the doorbell that isn't caused by a press or movement: nothing may wake it on a timer or because a screen is open.
  - The picture, the doorbell's entity ids or names, or the Home Assistant address or token in a log.
  - The Door feature's own code naming an app, notifications or Home Assistant: those belong to the providers.

## 3. Decisions (the user, 2026-11-26)
1. The Reolink replaces the Ring; Ring is disabled for now.
2. Through Home Assistant, not the Reolink app's notifications.
3. Each doorbell supplies its own connect steps (approach 1 of §7).
4. Movement is recorded with pictures. ("surely the doorbell itself is doing that anyway")
5. A press while the connection is down is lost; Settings › Door says when the doorbell can't be heard.

## 4. What the user sees
### 4.1 A press
Nothing new: the ring card ("Someone’s at the door"), the chime, quiet hours, night and Holiday mode all behave as in Plans 5, 8, 9 and 11. The card comes up at once without a picture; the picture appears on it when it arrives, as Ring's does. If no picture arrives the card and the row stay without one.

The card and rows carry no device name: there is one doorbell, and Home Assistant's name for it ("Reolink Video Doorbell") says nothing a household needs. **(my call)** The words already cope with an empty device.

### 4.2 Movement
A "Movement" row in the Door tab with its picture, and the dot on the rail, as today. No card and no chime.

### 4.3 Settings › Door
The page keeps its sound, chime, quiet hours and history sections. Its last section is the doorbell's own, headed "Reolink":

```
REOLINK
Last heard from Reolink: Thursday 09:58
✓ Home Assistant linked
✓ Doorbell found in Home Assistant
```

- **Steps** (each ticked when done; neither is tappable **(my call)**):
  - "Home Assistant linked". Not done: "Link it in Settings › Home Assistant."
  - "Doorbell found in Home Assistant". Not done: "Add the Reolink doorbell to Home Assistant with its Reolink integration."
- Both done connects the doorbell and the Door tab shows, as Ring's two steps did.
- **"Last heard from Reolink"** is the last press or movement.
- **No "Check Reolink’s notifications" switch:** that switch is for a doorbell read from notifications.

### 4.4 When something is wrong
One line, on the Door tab and in Settings › Door, the first that applies:
1. Home Assistant's own problem, in its existing words (`problemLine`): can't reach it, offline, token refused, blocked, certificate changed, not linked.
2. "Culvery can’t find a Reolink doorbell in Home Assistant. Add it there, then check Settings › Door."
3. "Home Assistant can’t reach the doorbell. Check its battery and its Wi-Fi." (its Visitor sensor reads `unavailable`)
4. "The doorbell’s battery is at 12%. Charge it." at 15% or less. **(my call:** a flat battery is how this doorbell fails silently.)

In Settings › Door only, with no picture source: "Rings show without a picture. Turn on the doorbell’s ‘Snapshots fluent’ camera in Home Assistant."

### 4.5 Words that say "Ring" today
- Clear history's question ends "Ring keeps its own copies." It becomes "{service} keeps its own copies."
- "Notice from Ring" and "Culvery can’t fully read Ring’s notifications" stay as they are: only a notification-read doorbell produces them, and Ring's old rows keep their label until they age out.

## 5. How it works
### 5.1 Finding the doorbell
From Home Assistant's entity registry (as the plugs are found, Plan 12 §4.1), among entries whose platform is `reolink`:
- **the press:** the binary sensor whose translation key is `visitor`. Its device is the doorbell.
- **movement:** the same device's `motion` and `person` binary sensors.
- **the picture:** the same device's snapshots camera entity ("Snapshots fluent", else "Snapshots clear"). A stream camera is never used: asking it for a picture can start a stream and keep the doorbell awake. With no snapshots camera there is no picture source (§4.4).
- **the battery:** the same device's battery sensor.

With more than one Reolink doorbell, the first by entity id is used and the count is logged. Read again whenever the connection opens, and when Settings › Door opens.

The registry's display list already gives each entry's platform and translation key (`HaJson.registry`, used by the plugs). Culvery's token is not an administrator's (Plan 11), so nothing here may need an admin-only call.

**To be read from the real thing first:** the translation keys themselves are from Home Assistant's source as I remember it, not from this household's registry. The plan's first task captures the real rows on the tablet (keys and domains only; they are the integration's constants, not the household's) and the matching is written from that. The household's entity ids today, for the fixtures: `binary_sensor.reolink_video_doorbell_visitor`, `…_motion`, `…_person`, `sensor.reolink_video_doorbell_battery`.

### 5.2 Hearing a press with the screen dark
Plan 19 ruling 3 closes the Home Assistant socket while the screen is dark. **That ruling is amended: while a doorbell is found, the socket stays open in the dark, following only the doorbell's entities.** With the screen lit it follows those and whatever the screens watch, as now. A refused token still stops everything until a Check.

Cost: one idle connection with a ping every 30 s. It is not measured here; the next power run (Plan 19 §8.3) will show it.

Nothing new keeps the app alive in the dark, and no service or permission is added. The wall's "dark" screen is a black layer with the display still on and Culvery in front (Plan 19 non-goals: no truly dark screen), so Android does not doze; before Plan 19 the same socket ran all night (its finding P1). The walk-through's dark-screen press (§10) is the check.

### 5.3 What counts
- **A ring:** Visitor going to `on`. Each change Home Assistant sends is seen: none is dropped inside Culvery because `on` and `off` arrived close together.
- **Visitor stays `on` for milliseconds** (the user, from Home Assistant's history, 2026-11-26). Home Assistant sends one message for each change on the existing subscription (`subscribe_entities`; read in its `websocket_api/commands.py`, which neither merges nor delays them), so `on` and `off` arrive as two messages and the subscription stays. The risk is inside Culvery: `HomeAssistant.entities` holds only the latest state, and a reader of it would see `off`, `off`. The doorbell's changes must reach the provider one by one, never through a latest-value holder. The plan's first task confirms on the tablet that a press arrives as two messages.
- **Movement:** Motion or Person going to `on` while both were off. One event until both are off again. The doorbell's own sensor has already woken it, so the picture request costs it little (decision 4); no further limit on movement events.
- **When the connection opens**, an entity already `on` counts as a ring or movement now, unless this run of the app already recorded that same unbroken `on`. So a reopen never doubles an event; a tablet restart during a press can, once, and that is accepted. **(my call)**
- A ring during movement is its own event.
- The time is the tablet's clock when the change arrived.

### 5.4 The picture
- At each ring and each movement event, one request to Home Assistant for the camera entity's current picture (`GET /api/camera_proxy/<entity>`), with the link's token and pin as every other call.
- It waits up to 30 s (a sleeping doorbell takes 10–30 s to wake, by Home Assistant's notes; after a press it is already awake). It tries again 3 s after each failure, and nothing after 60 s from the event. **(my call; changed 2026-11-26: on the real doorbell Home Assistant answers 500 after about 10 s while it wakes, and two tries lost pictures)**
- JPEG or PNG up to 4 MB; anything else is no picture.
- It is scaled and kept as Ring's pictures are (640 px, `files/door/`), and joins the event already recorded (the store merges within two minutes).
- The picture is never written to the log or the debug capture.

### 5.5 What is lost, and accepted
- A press while the socket is down (Home Assistant restarting, Wi-Fi out, the tablet restarting) is not recorded.
- The picture is of the moment Home Assistant answers, a second or more after the press.
- Unknown until the walk-through: how long the picture takes after a press, and whether a picture requested at a movement event comes back fresh.

### 5.6 Ring
`:provider:door-ring` stays in `settings.gradle.kts` so it builds and its tests run, and is moved to the new provider contract. The app no longer depends on it, so its notification listener leaves the installed app. Putting it back is one line in `app/build.gradle.kts`. The Door feature still takes the one provider it is given.

On the tablet the Door tab is already connected and keeps its Ring history until it ages out; Ring's rows keep their device name beside Reolink's rows without one. "Connected" stays as it is today: set once every step is done and never unset, so unlinking Home Assistant later leaves the tab and shows the status line. The stored notification-check time is left alone and does nothing.

## 6. The provider contract
`DoorProvider` stops asking "is the app installed?" and "may Culvery read notifications?". A provider supplies:
- its descriptor (name, icon), as now;
- its connect steps, each with a title, a line and whether it is done, and optionally the Android screens a tap opens (Ring's notification access);
- its status line once connected, or none;
- whether it offers the notification check switch (Ring: yes; Reolink: no).

`DoorHealth` keeps its job (connect when every step is done; one status line) without knowing what the steps are. Ring's three status lines and its unrecognised-run rule move behind Ring's provider or stay in the Door feature as the notification-read case; the builder chooses, so long as Ring's behaviour and tests are unchanged.

## 7. Approaches
1. **Each doorbell supplies its own steps (chosen).** A moderate rework of Settings › Door and `DoorHealth`; a later doorbell slots in.
2. **Reolink answers Ring's questions.** "App installed" means "Home Assistant linked". Least code; the Door feature's code then says things that aren't true, and the Ring-only switch needs a special case anyway.
3. **A separate settings page for Reolink.** Nothing shared changes; the chime, quiet hours and history settings are duplicated.

For hearing the press: Home Assistant (chosen, decision 2) against the Reolink app's notifications on the tablet, which would reuse Ring's path but depends on Reolink's cloud push and an unverified picture.

## 8. Constraints
- No new library or permission.
- `core/homeassistant` gets one new call (a picture) and the always-followed entities. Every existing rule holds: failures are `HomeAssistantException`, logs name the call and outcome only, the pin is honoured, nothing follows a redirect.
- Logs: counts, call labels, class names. LogHygieneTest covers each new line.
- Shown words go through the Door's and the provider's words files; curly apostrophes; the copy scan's rules hold.
- `door.db` and `door_settings` are on the household's tablet and are not reshaped.
- Debug builds get a way to raise a sample ring and movement with a bundled picture, since the emulator has no Home Assistant (as `FakeRings` did for Ring).

## 9. Tests
- **Finding:** the fixture registry gives the four entities; no Reolink; a Reolink camera with no Visitor; two doorbells; no camera entity.
- **Counting:** a press; `on` then `off` in one message; a reopen while still `on`; `unavailable` to `on`; movement with Person joining Motion as one event; a ring during movement.
- **The picture:** arrives and joins its event; arrives after the card closed; too big; the wrong type; times out then succeeds; fails twice; nothing requested without an event.
- **The socket:** open in the dark with only the doorbell's entities; the union when lit; closed in the dark with no doorbell; a refused token stops it.
- **Settings and health:** each step done and not; connecting when both are done; each status line and their order; the battery line at 15 and 16; no check switch for Reolink; Ring's page unchanged (its existing tests and baselines).
- **Screens (Roborazzi):** Settings › Door for Reolink, connected and not, light and dark, font 1.3.
- **The gate:** `./gradlew testDebugUnitTest verifyRoborazziDebug :build-logic:convention:test :app:assembleDebug --continue`.

## 10. The walk-through
- **Emulator:** the sample ring and movement; the card, the picture joining it, the Door tab; Settings › Door.
- **Tablet, with the user, before the doorbell goes on the wall:**
  - install with `-r`; the Door tab still there with its Ring history; Settings › Door shows Reolink with both steps ticked;
  - press with the screen lit: time the card and the picture;
  - press with the screen dark, and on the night clock;
  - press in quiet hours: a card, no chime;
  - walk past: a Movement row with a picture;
  - restart Home Assistant: the status line shows, then clears, and the next press arrives;
  - the log holds no ids, names or addresses.

## 11. Left to the builder
- The contract's exact shape (§6) and where Ring's notification-specific lines live.
- How the always-followed entities are held in `HomeAssistant`: narrowing the one socket in the dark, or a way that reaches the same behaviour.
- How a press already recorded is recognised on a reopen (§5.3).
- The debug sample's mechanism.
- Measures within `DoorDimens`.
