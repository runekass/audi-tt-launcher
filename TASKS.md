# Tasks

Acceptance criteria are in [PROJECT_SPEC.md](PROJECT_SPEC.md), section 7.

**Current:** Milestone 1 is complete on the emulator. The app installs and runs on the XTRONS (2026-12-21).
Milestone 2 works on the emulator with simulated phones; not yet tried on the XTRONS.
Milestone 3 works on the emulator; not yet tried on the XTRONS. The live map, with the owner's key, and
the destination buttons work on the emulator (2026-12-22), including Google Maps' floating window.
Milestone 4 has started: internet radio plays on the emulator (2026-12-22), confirmed by the owner.
The radio screen modelled on MBUX, logos and what is on work on the emulator (2026-12-22).
NRK podcasts work on the emulator as a second source on the radio screen (2026-12-22).
**Next:** more audio sources (DAB, Bluetooth, Spotify). Try the current version
on the XTRONS, especially sections 6 and 7 of HARDWARE_TESTS.md. Proposed: speed limits and traffic, below.
**Still to confirm on the XTRONS:** screen size, Android version and home app selection, see [HARDWARE_TESTS.md](HARDWARE_TESTS.md).

## Milestone 0: environment and baseline
- [x] Android Studio, SDK, emulator, JDK
- [x] Kotlin/Compose project, Gradle Kotlin DSL, git, .gitignore, README
- [x] Emulator builds and launches; versions recorded in DECISIONS.md
- [ ] XTRONS hardware details recorded. The XTRONS cut "Settings" in the dock (Rune, 2026-12-23), so its
  screen is narrower in dp than the emulator's; the dock and the radio widget now adapt. Copy the screen
  line from the launcher's Settings into HARDWARE_TESTS.md section 1 (the unit has no shell).

## Milestone 1: home and widget engine
- [x] Full-screen landscape home with top status and bottom dock
- [x] Page navigation and persistence
- [x] Widget registry, grid placement, resize and collision rules
- [x] Editor with add/move/remove/save/cancel; safe default layout
- [x] Built-in clock, app shortcut and sample radio widgets
- [x] Unit tests for bounds, overlap, serialization and migrations
- [x] Slanted Home button at the top left of every screen; on home, the driver's name beside it opens
  their profile page (Rune, 2026-12-23)
- [x] Dock: Apps, Navigation, Media, Phone, Settings. Edit, Pages and Profiles moved into Settings
- [ ] Phone in the dock: dimmed until calls work (Milestone 5)
- [ ] Instrumented tests updated for the new dock but not run: they erase the app's data

## Milestone 2: profiles
- [x] Profile add, copy, rename and delete; permanent guest profile
- [x] Independent pages, widgets and app shortcuts per profile
- [x] Three startup modes: Always ask, Last active, Automatic
- [x] Automatic resolver with simulated phones and multiple-phone chooser
- [x] Manual switch; late phones only lead to an offer
- [x] Unit tests for 0/1/2+ matched profiles, shared phones and timeout
- [x] Phone and Music buttons for every phone, saved only
- [ ] Apply Phone and Music: capability test in Milestone 5
- [x] Theme per profile
- [x] Radio favorites and last station per profile (done in Milestone 4)
- [ ] Real phone detection: feasibility test in Milestone 5
- [x] Pair a new phone and link real paired phones, MBUX style: a pair row first, then a phone and a
  music icon per phone (Rune, 2026-12-23). Lists Android's paired phones; not yet tried on the XTRONS
  (HARDWARE_TESTS 5a)
- [ ] An iPhone paired in the car was not listed (Rune, 2026-12-23). The Phones screen now says how many
  other devices Android's Bluetooth has paired, and phones that report no device class count too.
  Next: Rune reads that line and Android's Bluetooth page; if Android has nothing, the XTRONS pairs
  through its own chip and its Bluetooth app would have to be read some other way
- [ ] Tell which paired phone is connected, for Automatic startup: only after 5a shows the XTRONS pairs
  through Android
- [ ] Maybe later: a "…" button per phone, as in MBUX, if there turns out to be something to put there

## Milestone 3: themes, templates, apps
- [x] Audi-inspired, Mercedes-inspired and neutral skins
- [x] Editable starter templates
- [x] Installed-app discovery and launcher shortcuts (done in Milestone 1)
- [x] Play Store shortcut with fallback
- [x] Navigation and video app hubs, chosen per profile
- [x] Live map widget (Google Maps SDK), needs the owner's key in `local.properties`
- [x] Destination buttons that start directions in Google Maps
- [x] Guidance in the map widget with Google's Navigation SDK (Rune, 2026-12-24): the launcher's own
  banner for the next turn and arrival, a monthly count with a warning from 900 and Google Maps after
  1,000. Works on the emulator with a simulated drive; not yet in the car (HARDWARE_TESTS 6a)
- [x] The dock's Navigation button opens a Navigation screen: search for a place (parked), recent places,
  Navigation apps and the route count; while guiding it reads End route (Rune, 2026-12-24). Settings >
  Navigation and the End route button on the map are gone
- [x] Map buttons: mute Google's voice (kept for the next route, also on the Navigation screen) and full
  screen above the dock and back (Rune, 2026-12-24)
- [x] Map button during a route: continue in the Google Maps app, which ends the launcher's route (Rune,
  2026-12-24)
- [x] Map layers button: Default or Satellite, kept for the live map and guidance (Rune, 2026-12-24)
- [ ] Maybe: the destination buttons on the pages also listed on the Navigation screen
- [ ] Maybe: the speed sign over the map while it is on the full screen
- [ ] Maybe later: Navigation Connect API, so the Google Maps app's own route and arrival time show in
  the widget. Needs a server, OAuth and Google's review (2026-12-24)
- [ ] Maybe later: only the arm64 native code in the APK, once the XTRONS's processor type is known
- [ ] Dark map: older Google Play services ignore the dark setting, so the map is light on the
  emulator. Needs a custom dark style; check first what the XTRONS shows
- [ ] Destination names are cut off on a one-cell button; consider a shorter text size or a 2x1 default
- [ ] Later: app search, favorites, opening Android's app details, one preferred navigation app

## Milestone 4: internet radio and media
- [x] Twelve Norwegian stations, each address checked to answer with audio (2026-12-22)
- [x] Media3 playback in the background, with audio focus and notification and media button controls
- [x] Reconnects after network loss; Pause stops, so Play always starts at the live point
- [x] Favourites and last station per profile; Next and Previous step through favourites
- [x] Radio widget in every size, replacing the sample; station list screen
- [x] Show the station's own title, split into programme, song and artist. NRK P3, P1, mP3, P4, P5 Hits
  and NRJ send one; NRK Nyheter, Radio Norge and Radio Rock send none (checked 2026-12-22). Unit tested;
  not yet seen in the app
- [x] Programme, song and picture for NRK channels from NRK's undocumented `psapi.nrk.no`, asked every
  30 seconds while an NRK station plays. Seen on the emulator for P3 and P1 Trøndelag (2026-12-22).
  Nyheter and P1 Trøndelag's own channel id answer with nothing, so P1 Trøndelag asks for `p1_trondelag`
- [x] Station logos: online, then the bundled copy, then the name. Seen on the emulator (2026-12-22)
- [x] Logo for NRK P3: bundled copy only, since NRK's online file shows the closed P13
- [x] Logo for P5 Hits: bundled copy only, supplied by Rune
- [x] Full radio screen modelled on MBUX (photo IMG_1821, kept outside the repository): sources, the
  station between its neighbours, what is on, numbered favourites, All stations, Play/Stop and Close
- [x] Home widget with logo, station, one line of what is on, and Previous, Play/Stop, Next
- [x] MBUX-style bars, Home tab, long press to add or remove a favourite, Settings to remove favourites
- [x] Reorder favourites in Settings with up and down buttons; swipe the carousel (2026-12-22)
- [x] Star on the radio widget: filled steps through favourites only, outlined through every station; saved
  per profile; steering wheel follows. Checked on the emulator with the widget and media keys (2026-12-22)
- [ ] Migration test for database version 8 written but not run (instrumented tests erase the emulator's data)
- [x] Home screen styled like the radio screen, same layout: the bottom buttons as one framed bar of icons
  and names, the page name as an accent title. The frame is set per skin; checked in all three skins on
  the emulator (2026-12-22)
- [ ] Once seen on the emulator: P4 was a favourite again after being removed. Not reproduced: removing it
  again survived a restart. Watch for it
- [ ] Instrumented test for `ProfileDao.orderFavorites` (written code only checked on the emulator)
- [x] Programme pictures from NRK: seen on the emulator for mP3 (2026-12-22)
- [ ] Instrumented tests not run for the radio screen: they erase the emulator's data. Run them when that
  is acceptable
- [ ] On the XTRONS: playback, steering wheel buttons, calls and navigation prompts (HARDWARE_TESTS.md section 7)
- [ ] Audio sources: DAB, Bluetooth, Spotify, as tabs beside Internet radio and Podcasts. Through their apps'
  media sessions: show what is playing and offer Previous and Next, or open the app
- [x] NRK podcasts as a source tab beside Internet radio (agreed with Rune 2026-12-22). Checked on the
  emulator (2026-12-22): episodes listed, played, skipped with the media Next key, paused, resumed where they
  stopped after the app was stopped, shows followed, and the radio's Play taking over
  - [x] Shows, episodes and MP3 addresses from NRK's programme service (`psapi.nrk.no`); no documentation
    found, so it may change without notice. NRK's terms for private use apply
  - [x] 14 starter shows; followed shows per profile, in the order followed; newest episodes first
  - [x] Pause and resume, back 15 s and forward 30 s (also the steering wheel), the place in each episode
    remembered
  - [x] Search NRK's podcasts while parked; follow or open a show found (Rune, 2026-12-22). Checked on the
    emulator: "historie" found Hele historien, which was followed, listed and played
  - [x] Older episodes, 30 at a time, and single episodes in Search NRK (Rune, 2026-12-22). Checked on the
    emulator with Heia Fotball: "heia fotball solskjaer" found and played an episode from January 2025, and
    Older episodes added November 2024
  - [x] Jump to a month or season, and search inside the show listed (Rune, 2026-12-22). Checked on the
    emulator: Lørdagsrådet's years 2012 to 2026, then June 2014 listed its four episodes; Abels tårn's
    named seasons; "solbakken" in Lørdagsrådet found and played an episode from August 2024
  - [ ] NRK's month list for Heia Fotball stops at April 2025, though newer episodes exist; those are only
    under Newest episodes. Watch whether NRK fills it in
  - [ ] Migration tests for database versions 9 and 10 written but not run (instrumented tests erase the
    emulator's data)
  - [ ] Optional download over Wi-Fi at home, for listening without coverage
  - [x] Browse NRK's categories (Nyheter, Sport and the rest) while parked (Rune, 2026-12-22). Checked on
    the emulator: Sport, then Podkaster om fotball, played Oppdatert's "Kampen om keeperplassen"
  - [x] A podcast sign on the theme's tile while no episode is loaded, in place of the grey square
    (Rune, 2026-12-22)
  - [ ] Later: reorder followed shows
- [ ] Later: auto-resume after ignition on, editing the station list, a source for Radio Norge and Radio Rock

## Proposed: speed limits and traffic (agreed with Rune 2026-12-22, not scheduled)
Guidance only: the driver's own reading of the signs always comes first.
- [x] Traffic layer on the map widget, only while online; "No traffic: offline" otherwise. Checked on the
  emulator (2026-12-23), not yet on the XTRONS
- [x] Speed limit sign widget from NVDB (API v4, type 105, NLOD, no key), matched on the unit by tiles.
  Checked on the emulator with test positions (2026-12-23), not yet in the car. See DECISIONS.md
- [x] Variable limits (type 721) and limits that differ by direction. Checked on the emulator
  (2026-12-23), not yet in the car. See DECISIONS.md
- [x] Public holidays for school zones: a limit for "hverdager" does not hold on a public holiday.
  Unit tests only
- [x] Store the limits for the road ahead: tiles saved for up to 30 days, the next tile fetched 400 m before it
- [x] Fixed: a car standing still was shown as "Position uncertain" after 10 s (map and sign)
- [x] Fixed: the map missed its first zoom when the position came before the map was ready. It now jumps
  to the car on the first fix, and moves at once when the map stops an animation itself. Never seen on the
  emulator, so only checked that cold starts, online and offline, still zoom in
- [x] Over-limit warning: the sign turns red, the GPS speed shows and a soft chime plays, with a small margin.
  No pop-ups (2026-12-23). Not yet tried at speed
- [x] Mute button on the widget, and Settings > Speed warning with sound on/off and the margin, 0 to 20 km/h
  (Rune, 2026-12-23)
- [x] A margin for each of 30, 50, 60, 80, 90 and 110, and the seconds over before the warning, 0 to 10
  (Rune, 2026-12-23)
- [x] By default the same km/h or the same % for all signs; each sign is the advanced choice (Rune, 2026-12-23)
- [x] Default is the Norwegian police margin, 3 km/h (3 % above 100); Advanced has every Norwegian limit,
  5, 20 and 30 to 110 (Rune, 2026-12-23)
- [x] Lists look like the podcast list everywhere: Speed warning > Advanced, Pages, Profiles, Phones
  (Rune, 2026-12-23)
- [x] The sign stays on with the last known limit and an amber icon while the limit cannot be known; a
  green tick when it is known for the road. The GPS speed always shows. Passing a ramp keeps the road's
  limit (Rune, 2026-12-24). Not yet tried in the car
- [x] The tick and the amber icon are now one bolt, always shown: green known, yellow finding, red no
  signal (Rune, 2026-12-24)
- [ ] Later, if wanted: the warning on every screen, not only while the speed limit widget is shown
- [ ] Speed from GPS for now; the car's own speed through CAN is out of scope
- [ ] Traffic messages from DATEX II (Statens vegvesen): free, but Rune must order access and gets a user
  name and password, kept in `local.properties` and never committed. Credit Statens vegvesen as source
  - [x] Rune has the account; DATEX_USER and DATEX_PASSWORD are in `local.properties` (2026-12-23)
  - [ ] The v3.1 GetSituation snapshot answers 401 Unauthorized with them (2026-12-23). Rune: check the user
    name and password against the two emails from datex@vegvesen.no, or ask them whether the account is active.
    The browser login fails too, and the user name matches the email, so Rune is asking datex@vegvesen.no
  - Notes from NPRA's DATEX II 3.1 specification (2023-10-01): Basic Authentication, HTTP GET returns XML.
    Use `?srti=True` (safety-related traffic information only) and `If-Modified-Since` / `Last-Modified`
    (304 when nothing is new) to save mobile data. Filters by type: `/filter/Accident` and others. A record
    whose `overallEndTime` has passed is over; with no end time it is valid until further notice; the newest
    version is the one with the latest `situationRecordVersionTime`
- [ ] Known limits to show in the UI: wrong road matched (parallel roads, ramps, bridges), road works and
  new signs missing from NVDB, GPS lag
- [ ] Hardware test: GPS quality for apps on the XTRONS (new section in HARDWARE_TESTS.md)

## Proposed: cameras (from Rune 2026-12-22, not scheduled)
Reversing camera, wired to the head unit:
- [ ] Nothing to build if the XTRONS shows it by itself on reverse gear, over any app. Check that the
  launcher never hides or delays it, and that the radio and directions carry on (HARDWARE_TESTS.md section 8)
- [ ] Only if the firmware offers a camera app or intent: a button for viewing the camera without reversing

Dash camera, FitCamX for Audi, GD2-7708 (Model A). The phone app reaches it by joining the camera's Wi-Fi:
- [ ] Find out how its Wi-Fi app talks to it. Nothing is published; many such cameras offer RTSP live
  video and HTTP commands on their own Wi-Fi network. Check with Rune's camera before building
- [x] How the XTRONS gets online: a data SIM (Rune, 2026-12-22), so the camera's Wi-Fi does not take
  the internet away from a phone hotspot
- [ ] Check that Android keeps mobile data for the radio and map while joined to the camera's Wi-Fi
  (it should, as the camera's network has no internet). The launcher would ask for the camera's network
  itself (WifiNetworkSpecifier) and send only camera traffic over it
- [x] The FitCamX app installs on the head unit (Rune, 2026-12-22)
- [ ] Rune: join the camera's Wi-Fi on the head unit and run the checks in HARDWARE_TESTS.md section 8.
  Ignition on; phone off the camera's Wi-Fi first; app list → Settings → Network & internet → Internet;
  pick the camera's network with the phone's password; choose "Stay connected" at "No internet access".
  If the radio stops, turn on "Mobile data always active" (Developer options) and try again
- [ ] If live view works in the FitCamX app on the head unit: a launcher button that opens it, as a start
- [ ] Dash camera widget: recording status, and a button that saves the last clip (if the camera allows)
- [ ] Live view and the list of clips on a full screen, only while parked
- [ ] Copying clips to the head unit or phone, also only while parked

## Milestones 5-7
Not started. One check is brought forward from Milestone 7: whether the XTRONS firmware
allows a third-party home app.

## Known test problems
- `MainActivityTest.mapWidgetLeavesTouchesToTheLauncher` fails on `TT_Headunit_API_34` (2026-12-22): it looks
  for "Finding position…", which the emulator's fixed location probably skips. Not caused by the radio.
- Instrumented tests uninstall the app afterwards, which erases its data on that device. Never run them
  on the XTRONS.
