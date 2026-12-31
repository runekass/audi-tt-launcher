# Hardware tests: XTRONS IMHP94TTA

2026-12-21: the debug APK was installed from a FAT32 USB stick. The owner reports that it works as
expected. Individual checks below stay blank until confirmed one by one. Do them parked.

On the Android 14 emulator, choosing TT Launcher as home app and returning to the original
launcher by uninstalling both work. The XTRONS firmware may behave differently.

## 1. Device details
With USB or wireless debugging enabled, run from the Mac:
```sh
ADB=~/Library/Android/sdk/platform-tools/adb
$ADB shell 'wm size; wm density; getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.build.display.id; getprop ro.product.cpu.abi; grep MemTotal /proc/meminfo'
$ADB shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
$ADB shell pm list packages
```
If debugging is unavailable, photograph the head unit's About screen. The launcher's own Settings screen
shows the resolution, density and text size on its last line.
Do not commit serial numbers, Bluetooth addresses or phone names.

| Item | Result |
|---|---|
| Resolution / density | |
| Android version / API level | |
| Firmware build | |
| CPU type / memory | |
| Original launcher package | |

## 2. First run
Android may show a one-time "Viewing full screen" tip. Tap **Got it**.

| Check | Result |
|---|---|
| APK installs and opens from the app list | Pass, 2026-12-21 |
| Landscape, full screen, nothing cut off | |
| Text readable in daylight; dock easy to hit | |
| Clock is right after ignition off and on | |
| Shortcut opens an ordinary app (for example Maps) | |
| XTRONS radio, Bluetooth and settings apps appear in **Choose app** and open | |
| **Apps > Play Store** opens the store, or explains that it is missing | |
| **Apps > Video** lists the video apps, and each one asks before opening | |

## 3. Home app selection
First write down the original launcher package from step 1.
1. Tap **Settings > Home app** in the launcher, or open Settings > Apps > Default apps > Home app.
2. Select TT Launcher and press the head unit's Home button.
3. Turn the ignition off and on, and note which launcher appears.

**Way back:** choose the original launcher on the same screen. If that screen cannot be reached,
run `adb uninstall no.kasseth.ttlauncher`; Android then falls back to the original launcher.
Confirm that `adb` works before step 2.

| Check | Result |
|---|---|
| Home app screen exists | |
| TT Launcher can be selected | |
| Choice survives ignition off and on | |
| Original launcher can be restored | |

## 4. Profiles
Install the new APK over the old one; do not uninstall first, since that erases saved pages.

| Check | Result |
|---|---|
| Update installs, and existing pages are under Driver | |
| Switching profile shows that profile's pages | |
| With **Always ask**: chooser appears after a short ignition off/on (1 minute) | |
| With **Always ask**: chooser appears after a long ignition off (overnight) | |
| Each theme is readable in sunlight and not too bright at night | |

## 5. Bluetooth calls and music
Use the original XTRONS Bluetooth app. Photograph its screens, with phone names covered.

### 5a. Pairing a phone and seeing it in the launcher (do this first)
The big unknown: whether the XTRONS pairs phones through Android's own Bluetooth, which the launcher can
read, or through a Bluetooth chip of its own, which it cannot. Everything else about phones depends on it.
Write only Yes/No and what you saw here, never a phone's name or address.

| Check | Result |
|---|---|
| Settings > Profiles > Manage > I am parked > **Phones** on Driver: the screen opens with **Pair a new phone** at the top | |
| **Allow** in the first row: Android asks about "nearby devices"; after Allow the row goes away | |
| **Pair a new phone** opens a Bluetooth page: Android's own, the XTRONS Bluetooth app, or Android settings (note which) | |
| A phone paired earlier in the XTRONS Bluetooth app is listed in the launcher's Phones screen | |
| Pair a phone from **Pair a new phone**, come back: the phone is listed without restarting the launcher | |
| Tapping the phone and music icons lights them red, and they are still lit after a restart | |
| After forgetting the phone in Bluetooth settings, it stays listed as "Not paired with the head unit now" and can be unlinked | |
| If no phone is ever listed: does Android's Bluetooth page (Settings > Android settings > Bluetooth) show the phone? (Yes means a launcher bug; No means the XTRONS uses its own chip) | |
| 2026-12-23, iPhone paired in the car: not listed in Phones (Rune). Still to note: which Bluetooth page pairing used, and what the Phones screen says with this version | Not listed |
| 2026-12-25: all unpaired, the iPhone paired again from **Pair a new phone**: still not listed; an OBD2 scanner was listed as a phone (Rune) | Not listed |
| With this version: the OBD2 scanner is no longer listed as a phone (if it still is, note only its type, not its name) | |
| Which page **Pair a new phone** opened: Android's own Bluetooth page or the XTRONS Bluetooth app | |
| With this version and no phone listed, the Phones screen says how many other devices Android's Bluetooth has paired: "no paired devices at all" (pairing likely goes to the XTRONS chip) or "N other paired devices" | |

### 5b. What the head unit itself can do

| Check | Result |
|---|---|
| A connected phone has separate options for calls and music | |
| Two phones stay connected at the same time | |
| One phone plays music while the other takes a call | |

## 6. Map and directions
Needs a build from the Mac whose SHA-1 is on the Maps key; other builds show a blank map.
Check Google Play services first:
```sh
$ADB shell dumpsys package com.google.android.gms | grep -m1 versionName
```
On the emulator (2026-12-22) all of these worked, after Google Maps had been opened once and allowed
precise location. Without that, or with a position that has no road to the destination, Google Maps
offers only **Preview**.

| Check | Result |
|---|---|
| Google Play services installed (version) | |
| **Add widget > Live map** asks for location; **Precise** and **While using the app** | |
| Map appears and follows the car | |
| Right after the unit starts, the map zooms in on the car without waiting for the car to move | |
| **Position uncertain** appears in a tunnel or garage, and goes away outside | |
| Map is readable at night (it is light on older Play services) | |
| Tap on the map shows its round buttons, without opening Google Maps; they hide again about 8 s after the last tap, also in full screen and during a route | |
| 2026-12-25: driving without a route, the map jumped every 10 to 15 s before it centred on the car again (Rune). With this version: the map stays on the car | |
| With Record trips on, a drive with a tunnel: the recording has no `network` rows while the GPS works or in the tunnel | |
| Traffic colours show on the roads while the SIM has data | |
| With mobile data off, traffic disappears and "No traffic: offline" shows | |
| Standing still at a light, the map does not show "Position uncertain" | |
| **Add widget > Speed limit**: the sign matches the road signs on a drive (note any wrong ones, with place) | |
| Speed limit on a motorway with ramps, and on a road beside a parallel road | |
| Speed limit through a tunnel: stays, or says the position is uncertain | |
| On a road whose directions differ (E6 at Mastemyr: 80 north, 90 south), each way shows its own limit once moving | |
| Stopping on such a road (queue, red light) keeps the sign | |
| 2026-12-23 drive: the limits were right, but the sign often went grey (Rune) | Grey often |
| With this version the sign stays on with a bolt: green when known for the road, yellow when it is the last known limit while finding the current one, red with no GPS position or no way to fetch limits. Note how often it is yellow or red, and any place where the held limit was wrong | |
| Passing a ramp on the motorway keeps the motorway's limit with the green bolt; taking the ramp gives the ramp's limit | |
| The car's speed shows under the sign all the time, and is close to the speedometer (which reads a little high) | |
| Past a school at school times: the lower limit and "School zone now"; outside them the ordinary limit | |
| Past the same school on a public holiday that falls on a weekday: the ordinary limit, with no note | |
| Over the limit by more than its margin (default 3 km/h, the police's margin) for the set seconds (default 2): sign turns red, the speed turns red, one soft chime. With the amber icon, no warning | |
| After installing this version over the old one, Settings > Speed warning shows +3 km/h (older margins are reset once) | |
| The margins and the delay feel right on real roads (note any to change, and at which limit) | |
| Settings > Speed warning: "km/h", "%" and "Advanced" are easy to tell apart and to use parked | |
| The widget's sound button is easy to hit, and muting there shows in Settings > Speed warning | |
| The chime is heard over the radio, the radio dips and comes back, and it is not startling | |
| GPS speed under the sign compared with the speedometer (expect the speedometer a little higher) | |
| The speed under the sign does not go blank for more than a moment on an open road, and does not jump | |
| Staying a little over the limit: the sign stays red and does not flicker | |
| **Settings > Speed warning > Sound: Off** stops the chime; the sign still turns red | |
| Google Maps has its own location permission (Settings > Apps > Maps) | |
| Destination button starts directions with **Start**, not only **Preview** | |
| During directions, Home shows the launcher with Google Maps in a small window | |
| The small window can be moved off the dock buttons | |

### 6a. Guidance in the map widget (Navigation SDK)
Works on the emulator with the SDK's simulated drive (2026-12-24), including searching and ending a route
from the dock. Needs the key to allow the Navigation
SDK. Accept Google's terms yourself, parked: it says Google collects the GPS position and the route.

| Check | Result |
|---|---|
| The map still shows, dark and with traffic, after installing this version (it now runs on the Navigation SDK) | |
| The dock's **Navigation** opens the Navigation screen; **Read** beside the terms line asks "I am parked", then shows Google's terms | |
| **Search for a place** asks "I am parked"; a place name and a street address both give results, with the keyboard gone after searching | |
| Results come while typing, half a second after a pause, with the keyboard still open (Rune asked for this, 2026-12-25) | |
| **Go** on a result starts guidance and the place shows under Recent places next time | |
| A destination button starts guidance in the Live map widget: route line, turn arrow, distance, instruction | |
| The instruction is in Norwegian (it follows the unit's language) | 2026-12-25: not Norwegian, spoken or written (Rune) |
| With this version and Settings > Alerts > Spoken in **Norsk**: the instruction and Google's voice are Norwegian; with **English**, both English (the launcher's own screens stay English) | |
| "Arrive" with the time and distance shows at the bottom left, and Google's logo stays visible | |
| Voice guidance is heard, and how it mixes with the radio (note if it is too loud or cut off) | |
| A wrong turn gives a new route without a new count on the Navigation screen | |
| The round speaker button on the map mutes Google's voice at once, and **Spoken directions** on the Navigation screen shows the same; the next route stays muted | 2026-12-25: muted, Google still spoke after a destination was entered (Rune) |
| With this version: muted before the route, no word from Google from the start; muted during it, silent from then on | |
| The full-screen button puts the map over the whole screen above the dock and back, during a route too; Back and Home also put it back | |
| The layers button opens Default and Satellite beside it; the choice shows at once, also during a route, and is kept after a restart. Satellite stays readable in sunlight (note if not) | |
| During a route, the top map button opens Google Maps already navigating to the same place; only Google Maps speaks, and Home shows the ordinary map with the dock reading Navigation | |
| While guiding, the dock button reads **End route**; it asks once, and ending brings the ordinary map back | |
| Arriving ends the route by itself, and the dock button reads Navigation again | |
| The Navigation screen counts one route per route started | |
| **Navigation apps** lists Google Maps and Waze as the dock button did before | |
| The unit has 2 GB of memory or more (Android settings > About), which the SDK needs | |
| The app is not slow to start with the bigger APK (128 MB) | |

## 7. Internet radio and the unit's own audio
Works on the emulator (2026-12-22). Needs mobile data or Wi-Fi in the car. Install over the old version, as in
section 4, so favourites and pages are kept.

| Check | Result |
|---|---|
| A station plays from the radio widget and from the station list | |
| Sound comes through the car's speakers at a normal volume | |
| Playing goes on when another app, such as Google Maps, is in front | |
| Steering wheel Next and Previous change station | |
| A navigation prompt lowers the radio and it comes back | |
| A phone call silences the radio, and it plays live again afterwards | |
| Starting the XTRONS DAB app or Bluetooth music stops the internet radio | |
| Driving through a dead zone: **No connection, trying again…**, then playing again by itself | |
| After ignition off and on, the radio is silent and the widget shows the last station | |
| Podcasts: an episode plays, and steering wheel Next and Previous skip 30 s forward and 15 s back | |
| Podcasts: after ignition off and on, the episode starts again where it stopped | |

For the coming Audio widget: with DAB playing, and then Bluetooth music, check whether a media
notification appears, and whether the steering wheel buttons work in those apps. A notification suggests
that the app has a media session the launcher can show and control.

## 8. Cameras
The reversing camera is wired to the head unit. The dash camera is a FitCamX with its own Wi-Fi.
Do not write down the camera's Wi-Fi name, password or serial number here.

| Check | Result |
|---|---|
| Reverse gear with the launcher in front: the camera picture appears at once | |
| Reverse gear with the radio screen, Google Maps and the app list in front | |
| Out of reverse: back where you were, and the radio kept playing | |
| The XTRONS has a camera app or a setting to view the reversing camera without reversing (name it) | |
| How the head unit gets online in the car: phone hotspot over Wi-Fi, or a SIM card | Data SIM (Rune, 2026-12-22) |
| FitCamX model and app name, as shown on the box or in the app | FitCamX for Audi GD2-7708 (Model A); the phone joins the camera's Wi-Fi to use the app (Rune, 2026-12-22). App name: |
| The FitCamX app on the phone: live view, clip list and downloads work | |
| The head unit can join the FitCamX Wi-Fi in Android settings | |
| Joined to the FitCamX Wi-Fi: the internet radio keeps playing and the map keeps loading over the SIM | |
| The FitCamX app installs on the head unit from Play | Yes (Rune, 2026-12-22) |
| Live view and the clip list work in the FitCamX app on the head unit | |

## 9. Alerts
While parked: Settings > Alerts > Send test alerts, then Home. A test alert counts down from 300 m over
20 seconds.

| Check | Result |
|---|---|
| Settings > Alerts shows no "no voice" note with Norsk chosen (the XTRONS has a Norwegian voice) | |
| Road closed is spoken in Norwegian ("Stengt vei om 300 meter"), and in English after choosing English | |
| Speed camera chimes; the banner shows the sign, the name and the distance counting down | |
| With the radio playing: it drops during the sound and comes back at full volume afterwards | |
| With a podcast playing: it pauses during speech and carries on from the same place | |
| Two test alerts sent quickly: never two sounds at once; the critical one first | |
| Mute on the banner: no sound, the banner still shows, a crossed-out speaker by the clock | |
| Mute lasts This trip: after ignition off and on, the sounds are on again (the screen turning off ends it) | |
| During a route with Google's voice on: Road closed still speaks, Speed camera chimes | |
| The over-limit chime still plays, through the alert centre, and the mute silences it | |
| Alerts are heard with Google Maps in front (sound only, no banner) | |

## 10. Road position and tunnel mode
Turn on Settings > Trips > Record trips before driving, so the drives can be replayed later.

| Check | Result |
|---|---|
| After installing: no notification shows, and nothing new is asked | |
| The speed sign shows the limit as before, and turns green within a few seconds of driving off | |
| With Google Maps in front: driving over the limit still chimes | |
| Back in the launcher after a while in Google Maps: the sign is up to date at once | |
| A motorway with a ramp beside it: the sign does not jump to the ramp's limit while staying on the motorway | |
| Driving under a bridge or over one: the limit does not change to the other road's | |
| A divided road (E6, E18): the right limit for the direction driven | |
| A tunnel: the last limit stays with a yellow bolt and "No GPS: position estimated"; no chime inside | |
| A tunnel longer than 3 km: the position goes on moving to the end | |
| Out of the tunnel: green again within a few seconds | |
| Settings > Trips shows the trips; Copy to Downloads puts them in Download/TTLauncher | |

## 11. Road alerts from NVDB (Phase 3a)
Speed cameras, speed bumps, level crossings, pedestrian crossings, toll stations and wildlife.

| Check | Result |
|---|---|
| A speed camera: the banner comes about 15 s before, with the limit, the speed and the distance counting down, and one chime | |
| The banner goes as soon as the camera is passed | |
| A camera for the other direction on a divided road (E6, E18): no alert | |
| A camera in a tunnel (Operatunnelen): alerted although the GPS is gone | |
| Over the limit near a camera: one more chime; none with Speed camera Off in Settings > Alerts | |
| A speed bump: a chime about 6 s before | |
| A pedestrian crossing at 50 km/h: an icon, no sound; at 60 km/h or more: a chime | |
| A toll station: an icon, no sound | |
| A road beside a camera road, or a bridge over it: no alert | |
| Each type turned Off in Settings > Alerts: not alerted | |
| With Google Maps in front: the camera chime is heard | |

## 12. Average speed check (Phase 3b)
For example Ellingsøytunnelen or Eiksundtunnelen, and one in the open.

| Check | Result |
|---|---|
| About 15 s before the start: "Average speed check" with the distance, and one chime | |
| From the start: the distance left counting down, "avg N" after a few seconds, and "keep N" | |
| "keep N" is never over the limit, also when driving slowly | |
| Driving too fast for a while: "Slow down" without a number | |
| In a tunnel without GPS: it goes on, with "avg ≈N" and still a "keep N" (the limit from NVDB) | |
| Out of the tunnel: the distance left jumps to where the car really is, if the estimate was off | |
| No "Speed camera" banner at the start or end camera; the check stays the main banner throughout | |
| A speed bump or another camera along the check shows as an icon beside it | |
| In a queue on the check: the distance left does not run away | |
| After a long queue on the check: "keep" shows the limit, never "Slow down" | |
| The banner goes at the end of the stretch | |
| Turning off the road before the end: the banner goes within a few seconds | |
| The other direction on a divided road: no average speed check | |
| The average shown roughly matches the trip computer over the same stretch | |

## 13. Next speed limit (Phase 3c)
For example Rv 658 between Ålesund and Ellingsøytunnelen (60 and 80), and a 50 zone into a village.

| Check | Result |
|---|---|
| About 15 s before a lower limit: "New speed limit" with the new limit and the distance counting down | |
| Over the new limit when it is shown: one chime; under it: no sound | |
| A higher limit ahead: shown, no sound | |
| The banner goes once the sign is passed, and the speed sign then shows the new limit | |
| The new limit is where the real sign stands, give or take a car length or two | |
| A side road or a road beside with another limit: no alert | |
| The other direction on a divided road: only its own limits | |
| Near a speed camera: the camera has the banner, the new limit shows as an icon | |
| A school zone in school hours: its limit is the one shown ahead | |

## 14. Road messages from Statens vegvesen (Phase 4a-1)
Any drive with messages on the way: check [vegvesen.no/trafikk](https://www.vegvesen.no/trafikk) first for road works,
closures or a temporary limit on the route. Settings > Alerts shows how old the messages are.

| Check | Result |
|---|---|
| Settings > Alerts > Road messages: "Updated N min ago" while driving, N never above 5 or 6 with a network | |
| Without mobile data for 15 min: the row turns red with the age; after 30 min "Not checked" | |
| An accident or closure on the road ahead: spoken once, about 20 km before, then a chime about a minute before | |
| The same with messages 13 min old or more: a chime with "N min old", never speech | |
| Road works ahead: an icon early, a chime about a minute before, "here" while inside | |
| Animals, convoy driving, wind or flood ahead: a chime at both steps | |
| A message on a road beside or across the car's road: nothing | |
| A message for the other direction only (a one-way stretch of works): nothing | |
| A night closure seen in the daytime: nothing; seen shortly before it starts: "from 22:00" | |
| Inside a temporary limit with a number: the sign shows it grey (not live), no over-limit chime, no "next limit" | |
| Inside a temporary limit without a number: no sign, the note "Temporary limit, not given" | |
| After the temporary limit ends: the sign shows NVDB's limit live again | |
| An accident without an exact place on the car's own road number: a chime, "Accident on Fv 715, exact place unknown", and its place in words | |
| No stutter on the map when the messages are fetched (Oslo's are 2.8 MB) | |
| In a long tunnel: messages ahead still come | |

## 15. The new look and colours

| Check | Result |
|---|---|
| Settings > Theme: a tap on a theme or a colour changes the look at once, and it is kept after a restart | |
| Elegance in each of its six colours: all text readable in sunlight and at night | |
| Elegance: the glass tiles, top bar and dock show no stutter or lag when swiping pages | |
| The dock lights Media on the radio screen; Phone is dimmed | |
| The radio screen with the dock: the carousel, favourites and buttons still easy to hit while parked | |
| The speed under the sign is white in every colour, and red when over | |
| Sport and Neutral in their first colour look as before the update | |

## 16. Road messages on the route, and route changes (Phase 4a-2)
A drive with a route set in the Live map widget. Check [vegvesen.no/trafikk](https://www.vegvesen.no/trafikk)
first for closures or road works on the route. The counts are in the log under `RoadMessages`.

| Check | Result |
|---|---|
| Starting a route: no "New route" message | |
| Leaving the route on purpose: Google reroutes, and no "New route" message | |
| Google reroutes by itself for traffic or a closure: "New route, arrival HH:mm" with a chime for a few seconds; note whether Google asked first | |
| A reroute with a known closure on the old route: the closure is named with the new route | |
| Two reroutes within a minute: only one message | |
| A closure on the route more than 20 km ahead: given early with its distance | |
| A closure on a road crossing the route: nothing | |
| A planned closure that ends before the car arrives: nothing | |
| Road works on the car's road while routing: given once, also when the route and road both find it | |
| Log: "Messages near the route: near N, sure S, unsure U" on a real drive; note the numbers | |
| Mobile data for an hour of driving with a long route: about 3 MB or less | |
| No stutter on the map when the route boxes or shapes are fetched | |
| On a long drive the log's "route boxes N of M" stays at 3 or fewer and the fetches come about every 15 minutes, not every few kilometres | |

## 17. Ferry messages (Phase 4a-2)
A drive to a ferry with a message on it: check [vegvesen.no/trafikk](https://www.vegvesen.no/trafikk) for the
crossing first (Flakk-Rørvik is Fv 715).

| Check | Result |
|---|---|
| A cancelled ferry on the car's road: "Ferge innstilt" spoken once, "Ferry cancelled" with the crossing's name shown, about 20 km before the quay | |
| Some departures cancelled: a chime, "Some departures cancelled", nothing spoken | |
| A cancelled ferry on the route more than 20 km ahead: given early with its distance to the quay | |
| A delayed ferry: a chime, "Ferry delayed"; a changed timetable, fully booked, changed capacity or limits for long vehicles: an icon only, with its own text | |
| The distance counts down to the quay, not to the middle of the crossing | |
| A ferry message on a crossing the route does not take: nothing | |
| A ferry message marked "Annet" (other): nothing | |
| On board: no new alert for the same ferry | |

## 18. The media screen's layout

| Check | Result |
|---|---|
| A short tap on the large station starts the radio, another stops it; the menu's middle button shows which | |
| A long press on the large station adds it to the favourites, another removes it; a tap never does | |
| A tap on another station plays it, and the row slides to it; a swipe moves through the stations | |
| The wall slides smoothly on the XTRONS, with its mirror, in every theme, and the tiles stay on one curve | |
| The logos are smooth on the XTRONS, also small at the wall's ends; no jagged letters or tile edges | |
| The card's text is readable at a glance in sunlight: name, programme and song | |
| Favourites: five a page, ‹ › turn the page, and the page with the station playing is shown | |
| Podcasts: ⏪15 ▶/❚❚ 30⏩ in the card are easy to hit while parked; the progress moves | |
| Settings and Search in the media menu open, and Back returns | |
| Steering wheel Next and Previous still change station, and the carousel follows | |
| The dock's thin icons and names are easy to read in sunlight, and the chosen one stands out | |
| With a route running, the dock's light sits on Navigation, and its close icon is clear | |

## 19. Priority road and give way

Give way from NVDB is **unconfirmed** until Rune has seen it in the car. "Clear-cut" in the checks means
one candidate road, not proven right. The diamond is off by default: turn on Settings > Alerts > Priority
road (diamond) for these checks.

| Check | Result |
|---|---|
| Fv 720, S4D1 m 4408: the plate facing out (side V, one municipal road within 20 m) shows give way on that side road, driving towards Fv 720 only | Not confirmed. Street View (Rune, 2026-12-28): from Fv 720 he saw no give-way sign for the side road, only a sign about who goes first on the bridge (Hjørundkølen bru, KV1516 m 24-55). NVDB has plate 85712704 (202, facing out) there. He will look from the side road. |
| Fv 720, S2D1 m 8481: the plate facing out (side V, no car road within 20 m in NVDB) shows nothing; is there a road there? | Street View (Rune, 2026-12-28): there are signs, but the app shows nothing. Which road they are for is not known yet. |
| Fv 715, S9D1 m 2798: the plate facing out (side H, two private roads within 20 m) shows nothing; which road is the sign for? | Street View (Rune, 2026-12-28): there are signs, but the app shows nothing. Which road they are for is not known yet. |
| Advance give way (202 with a distance plate, 802): nothing shows where it stands; give way shows at its road's end, once, about 150 m before | |
| Give way appears about 150 m before, with its distance, never spoken, and goes when passed | |
| Nothing shows on the priority road itself, or driving out of the side road away from the junction | |
| The diamond shows on a priority road with a 206 sign, and is gone in roundabouts and when give way shows | |
| The diamond does not flicker at junctions on the priority road | |
| Where the real 206 or 208 signs are and the diamond is not (or the other way round): note the road and metre | |
| Stop (204) chimes once; end of priority road (208) shows as it is passed (none in Indre Fosen) | |

## 20. The media menu, edge buttons and status row

| Check | Result |
|---|---|
| The menu's Station, Stop/Play and Settings are easy to hit while driving; Stop/Play is lit while playing | |
| The round previous/next buttons step through every station, and the wall slides along | |
| The station list can be scrolled and tapped while driving; typing asks for "I am parked" | |
| The favourite playing stands out in sunlight; the bar's 48 dp is still easy to hit | |
| The Home corner and Back always lead out; with a route running, Home's dock still ends it | |
| The bars match Android's own status bar on the XTRONS's data SIM | |
| Without coverage the internet sign is crossed out, and comes back by itself | |
| With a route running, the arrival time and distance match Google's own | |
| Nothing in the row touches the tabs, also with "12:45 PM" and "1,234 km" | |

## 21. Adding and removing stations

| Check | Result |
|---|---|
| Settings → Hide a station: it leaves the wall, the search and the favourites bar; Put back brings it back | |
| Hiding the station playing: it plays on until another is chosen | |
| Add a station asks "I am parked" first; the search finds Norwegian stations over the car's data SIM | |
| Test stops the radio and plays the station; Save, Back and Home all start the radio again | |
| A saved station plays from the wall, the search and the steering wheel, also after ignition off and on | |
| An added station's logo shows, or its name when it has none | |
| Delete asks once; the station leaves every profile's favourites | |
| Without coverage, the search says the directory could not be reached; the radio's stations still show | |
| The keyboard leaves room for the search field and at least one result | |

## 22. Google place search

| Check | Result |
|---|---|
| Navigation → Search for a place (parked): the Google Maps logo shows at once, above where the suggestions come | |
| Typing a place name gives Google's suggestions over the car's data SIM; a far place such as "Oslo" is still found | |
| Choosing a suggestion starts the route at once; the map says "Finding the route to" the words typed, never Google's name | |
| The route goes to the right place (started by place ID) | |
| The recent place shows the label with the small Google Maps mark and no address; Go starts it again | |
| Rename (asks "I am parked" first) changes the label; a second place typed the same gets a number | |
| Without coverage: the search says it could not be reached; Go on a recent Google place says it cannot be found right now, or that no route was found, and guesses nothing | |
| After the free calls are used up, or if Google refuses, the note shows and the address lookup answers, without the logo | |

## 23. The place search's look

| Check | Result |
|---|---|
| The field, the list and the logo strip look like the picture, readable in daylight and at night | |
| A tap anywhere on a row starts the route; the clear button empties the field at the first tap | |
| With the keyboard open, at least one row and the logo strip show above it | |
| Without coverage, the address lookup's answer or "could not be reached" shows without the Google Maps logo | |
| The Navigation screen's rows and Rename have the same look; Rename's Save, Cancel and Done work | |

## 24. The launcher's own keyboard

| Check | Result |
|---|---|
| In the place search, the stations, the podcasts and the names, our keyboard opens and Android's (XTRONS's) never does as well | |
| The keys look like the picture and are easy to hit on the touch screen, also between keys and at the edges | |
| Typing is quick enough: no letters lost when typing fast, and none typed twice | |
| A held backspace deletes on after a short wait, then faster | |
| Names start with a capital and go on in small letters; 123 gives digits and - / & ( ) ' : # + @ ° " | |
| Back, or Done, closes the keyboard; a second Back leaves the screen | |
| A long press in the field gives Paste; a paste longer than the field allows is left out | |
| Settings → Android's keyboard brings back the head unit's own keyboard, and Launcher's keyboard ours | |
| Search in the place, podcast and directory searches closes the keyboard so the results show; a tap in the field opens it again | |
| With our keyboard open on the media screen, the Back bar and the menu give the list their room | |
| The place search's field has the Google Maps logo at its start while Google answers, and the magnifier without coverage | |
| The place screens look the same with the head unit's system bars hidden, and keep clear of them if they show | |
| The pages, favourites and profiles are the same after the update as before | |

## 25. The map start page

| Check | Result |
|---|---|
| The launcher opens on the map page; the saved pages are one swipe away and look as before | |
| Home, from any screen, leads to the map page; the dock's Map leads to it, and on it opens the Navigation screen | |
| Without a route the map is tilted and turns with the car; at a red light or parked it keeps its heading | |
| While guiding the map follows the car tilted and dark, the car between the cards | |
| The top bar shows the next road, the distance and the arrow while guiding; no road name where Google gives none | |
| The arrival card shows the time and distance left, and LIVE TRAFFIC only while online | |
| The speed card shows the speed and limit as the speed widget; an old limit is faded with a yellow bolt; over the limit the speed and sign turn red and the chime comes | |
| The radio card's Previous, Play/Stop and Next are easy to hit; a tap elsewhere on it opens Media | |
| An alert stands at the top between the cards and never covers the speed or the limit | |
| Google's logo and copyright line are always visible; the position and traffic notes are never behind a card | |
| A tap on the map shows its buttons above the radio card | |
| Swiping between the map page and a page with a map widget is smooth enough, and the map comes back within a few seconds | |
| The map page works and says what is missing without GPS, without the internet, and without Play services | |
| The XTRONS's own dpi: nothing on the map page is cut off or overlaps, with and without an alert | |
| The radio card's buttons and the alert's mute are still easy to hit at the XTRONS's dpi | |
| The next road is centred in the top bar, a long one ends in dots before the distance, the distance and arrow stand clear of the internet sign and the clock | |
| "Looking for phones..." shows on the map page under any alert while the phone is not found yet | |
| The muted sign shows beside the internet sign on the map page after Mute | |
| The pages, favourites and profiles are the same after the update as before | |

## 26. The launcher fits the head unit's screen

| Check | Result |
|---|---|
| Settings' last line: the real size, dpi, text size, and "Drawn at ... %" with about 1024 x 600 dp | |
| The dock shows every name, Settings included, at the normal size | |
| The map page, a widget page, Media, the place search with the keyboard, Settings and the page editor look as on the emulator at 160 dpi | |
| Google's map labels and logo are readable, and the logo is between the cards | |
| Text is still readable at arm's length while parked | |
| Swiping the system bars in does not make the screen jump | |

## 27. Frosted glass, alerts and the Messages corner

| Check | Result |
|---|---|
| The map cards, the dock and the top bar look like glass, with soft light at the top left and faint streaks; no map text shows through a card | |
| Text on the cards is as easy to read in sunlight as before | |
| Road works: the banner in glass, the bar and icon in the theme's colour | |
| An accident (red) and a speed camera (amber) stand out at least as much as before, with an edge in their colour | |
| The mute button is a round glass button and is as easy to hit while driving | |
| The banner is readable over the satellite map and in daylight | |
| Swiping between the map page and a widget page: the top bar stays the same, with "2 of 3" on the widget pages | |
| The Messages corner at the top right is dimmed, cannot be tapped, and covers nothing | |
| In another colour (such as coral) the light and the edges follow it | |
| The map moves as smoothly as before behind the cards | |

## 28. The radio after a lost network

| Check | Result |
|---|---|
| Drive through a tunnel or a dead zone of about a minute: the radio comes back by itself and still plays 10 minutes later | |
| A longer dead zone (5 minutes or more): the same | |
| Several short drops in a row: the radio comes back after each and keeps playing | |
| After coming back it plays what is on now, not what was on before the drop | |
| A podcast episode through a dead zone goes on where it stopped | |
| Stop during a drop: the radio stays silent and does not start again by itself | |
| A phone call during the radio: it is silent during the call and comes back after it | |

## 29. Real frosted glass

| Check | Result |
|---|---|
| Settings shows "Glass: Blurred" chosen (the head unit has Android 14) | |
| On the map page the cards and alerts show the map behind as soft light that moves with it; no map text can be read through them | |
| Text on the cards reads well in sunlight, also over the satellite map | |
| The light in each card's top left corner is clearly visible | |
| The cards look a little lighter than the dark map round them, as in the picture | |
| While guiding the cards are still blurred (not painted) | |
| The map, Google's logo and its copyright line look as before around the cards | |
| An accident (red) and a speed camera (amber) stand out as well as with the painted glass | |
| "Glass: Painted" gives the old glass at once; "Glass: Blurred" brings the blur back | |
| The map moves as smoothly with Blurred as with Painted (the numbers in Settings are not needed: by eye) | |
| The streaks on the dock and the top bar can be seen | |
| The speed card's note stands under the speed, with room under km/h | |
| Over the limit the speed card has a red edge and the speed reads well in a lighter red, also in sunlight; the sign keeps its red | |
| The map's round buttons (layers and the others) and the layer choices look like glass with a thin edge, not flat black | |

## 30. The turn window

| Check | Result |
|---|---|
| The window opens about 150 m before a turn, in place of the radio card, and closes after it | |
| Two turns close together: it stays open and shows the second | |
| The drawing shows the way to go at a glance, also at a roundabout, with the right exit | |
| The bar fills smoothly and is never ahead of the car | |
| The distance and road name read well in sunlight | |
| While it is open the map's buttons stand to its left and no alert is covered | |
| It is gone at once while Google finds a new route and when the route ends | |
| Lanes show at a junction with lane arrows, the right ones in the accent | |
| Stopped at a red light or in a queue within 150 m of a turn, the window stays open | |
| Every arrow is whole, head and glow, in the window and the small sign; a turn shows no road that is not there | |
| At a roundabout the small sign's arrow points out along the exit, also straight on and both ways round | |
| "Finding the route to …" stands on the same glass as the map's buttons and reads well | |

## 31. The car glides on the map

Without a route, on the start page and in the map widget. With a route Google moves the car, as before.

| Check | Result |
|---|---|
| At a steady speed the car and the map glide, with no jump or pause once a second | |
| Braking to a stop at a light the car stops where the car stops, without going back | |
| Slowing down to a crawl and through a slow turn the car never slides back along the road | |
| The arrow stands on the road the car is on, also on the start page's tilted map | |
| In a bend the arrow turns with the road and does not cut the corner | |
| Into a tunnel the car goes on about 2 s, then stops and turns grey; out of it, it moves straight to the car | |
| Standing still the arrow stays still and points the way the car stands | |
| Blurred and Painted glass both stay smooth while the map moves (frame times on the XTRONS) | |
