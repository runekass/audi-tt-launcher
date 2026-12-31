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
Rune's plan (2026-12-25) adds six phases, from an alert centre to OBD2; see "Plan" below. It starts with
an architecture overview and a plan for Phase 1, for Rune's approval.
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
  through its own chip and its Bluetooth app would have to be read some other way.
  2026-12-25 (Rune): unpaired all, paired the iPhone again from **Pair a new phone**: still not listed,
  while an OBD2 scanner paired with Android's Bluetooth was. So Android's Bluetooth works, and the iPhone
  most likely pairs with the XTRONS chip. Next: look at the unit over adb (which app **Pair a new phone**
  opens, and whether the XTRONS Bluetooth app shares its phones), before any code
- [x] OBD2 scanners are no longer listed as phones: they report no device class, as some phones do, so a
  device named like one (OBD, ELM327, Vgate and others) is left out (2026-12-25). Unit tests; not yet in
  the car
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
- [x] Place search shows results while typing, from 3 letters after a 0.5 s pause (Rune, after the first
  drive, 2026-12-25). Works on the emulator; not yet in the car
- [x] Map buttons: mute Google's voice (kept for the next route, also on the Navigation screen) and full
  screen above the dock and back (Rune, 2026-12-24)
- [x] Fixed after the first drive (Rune, 2026-12-25): muted, Google's voice still spoke; and its
  directions were not in Norwegian. They now follow Settings > Alerts > Spoken in. Both checked on the
  emulator; not yet in the car (HARDWARE_TESTS 6a)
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

### The new look (Rune's pictures, 2026-12-27)
One pull request per step, each planned and approved on its own.
- [x] 1 Elegance's new look and a choice of colour in every theme (built 2026-12-27):
  - Each theme has its own colours and remembers its choice; the first is the default, so Sport and Neutral
    look as before. Elegance: ice blue, violet, coral, amber, green, silver. Sport: red, white, amber, ice
    blue. Neutral: peach, ice blue, green, white. The colour changes only the accent and the tints from it
  - Elegance: dark blue glass tiles, a top bar with a thin line, a flat dock with the names under the icons
    and the screen shown lit. The radio screen has the dock too. No blur
  - The car's speed, speed signs, warnings, the editor and errors never follow the colour
  - Settings > Theme: the themes, and below them the colours as large buttons
  - Unit tests of the contrast in every colour, and screenshots on the emulator at 1024x600; not yet in the car
- [x] 2 A fixed map start page (built 2026-12-28, pull request feature/map-start-page; not yet in the car):
  the map from the top bar to the dock; the next turn in the top bar, the arrival card top left (Rune's plan,
  not top right), the speed and limit bottom left, the radio bottom right, alerts at the top between them.
  The widget pages stay a swipe away and unchanged. Home and the dock's Map lead to it; Map on it opens the
  Navigation screen. The ferry line comes with 4c. Google draws the route and the map.
  After Rune's review: scaled to the room a screen has (tested; seen at 160, 200, 213 and 240 dpi and
  1280 x 720 on the emulator), the notice and muted sign on it, and the next turn placed as in the picture
- [x] Seen at 213 and 240 dpi, not fixed in #30: Media's covers are cut by the dock and the
  messages corner covers the clock at 240; the place search's suggestion list has room for one row at 213
  and almost none at 240 above the keyboard. Solved by drawing every screen at least 1024 x 600 dp
  (2026-12-28, pull request feature/fit-head-unit; seen on the emulator, not yet in the car)
- [x] Frosted glass, alerts and the Messages corner (built 2026-12-29, pull request feature/frosted-glass,
  stacked on feature/fit-head-unit; seen on the emulator, not yet in the car): one painted glass, no live blur,
  for the map cards, the notices and the profile offer, the alerts, the dock, the media menu and the top bar,
  drawn once per size. The alert banner in the glass on every page: normal alerts in the accent, urgent ones
  keep amber and red with an edge in their colour, the mute a quiet round glass button. The map page and
  the widget pages share one top bar with the Messages corner (dimmed). The media card joined to the large
  tile at 1280 x 720. Tests: text contrast on the glass in every colour, the alert colours, the card's place
- [x] Real frosted glass (built 2026-12-29, pull request feature/real-glass, stacked on fix/radio-reconnect;
  seen on the emulator, not yet in the car): over the map page's map the cards and alerts show the map
  blurred, dimmed and under a blue tint 70 % opaque, lighter than the dark map as in Rune's picture, also while guiding (NavigationView draws through a
  TextureView too). The light in the top left corner reaches a third of the card. Painted glass below
  Android 12, while a SurfaceView is shown, and with Settings' "Glass: Painted"; the dock and the top bar
  stay painted, with clearer streaks. Urgent alerts on nearly opaque glass. The speed card's note under the
  speed with room under km/h. The map page's notice in the text's colour, an error one with a red bar.
  Tests: 7:1 for text, 4.5:1 for secondary text and 3:1 for the accent (icons and bars only) in every
  colour over the dark map and satellite, the alert colours, the setting. After Rune's review: over the
  limit the speed card has an urgent alert's glass and red edge and the speed in #FF645A (4.5:1, tested); the
  map's round buttons and layer choices on painted glass with a thin edge. See DECISIONS 2026-12-29 and
  HARDWARE_TESTS 29
- [x] 3 The turn window (built 2026-12-29, pull request feature/turn-window, stacked on feature/real-glass;
  seen on the emulator, not yet in the car): opens 150 m before a turn (`TurnWindowMeters`) in place of the
  radio card, x 739-997, y 83-491, in the same glass as the cards. The distance, the arrow and the road at the
  top, a thin line, a bar of the way to the turn (forward smoothly, never ahead of Google's distance) and a
  drawing of the turn from Google's Maneuver value: the car's road in grey with light edges, the way to go
  glowing. Every one of the 66 values but UNKNOWN has a drawing (turns, keep, forks, ramps, merges, U-turns,
  roundabouts with the exit in the right direction and Google's exit number, a large icon for a ferry and the
  destination); an unknown one shows Google's own arrow large. Lanes from Google when they say which to take.
  Closes after the turn, stays while the next turn is near too, gone when guidance stops, while rerouting and
  when Google's update is over 5 s old. While open the map's buttons stand at its left, the alerts and the
  map's padding end before them, and the top bar leaves the turn out. See DECISIONS 2026-12-29 and
  HARDWARE_TESTS 30
  After Rune's review: no made-up roads (a turn shows only the way in and the road to take, a roundabout only
  the ring, the way in and the exit), and the whole arrow, head and glow inside every drawing (tested).
  After the second review: every arrow's head points the way out, on a straight part at least one arrow
  width long, the small sign with its own smaller ring (tested); "Finding the route to …" on the buttons' glass.
- [ ] 4 Later: the junction's real shape from NVDB, only when Google's route surely matches the road;
  otherwise the large arrow stays

## Milestone 4: internet radio and media
- [x] Twelve Norwegian stations, each address checked to answer with audio (2026-12-22)
- [x] Media3 playback in the background, with audio focus and notification and media button controls
- [x] Reconnects after network loss; Pause stops, so Play always starts at the live point
- [x] Fixed 2026-12-29 (pull request fix/radio-reconnect; emulator only, not yet in the car): the radio no
  longer stops for good after a lost network. The cause, from the log: a connection that ends cleanly gives the
  station's source a duration, which Media3 keeps; the repeated live stream plays past it, and 60 s later
  Media3's stuck-player check ("playing past its duration") stops the player with an error that is cleared
  again about 20 ms later. The Reconnector only tried again while an error was there, so it stayed on "No
  connection, trying again" until Stop and Play (found 2026-12-28). Now live radio restarts with a new source
  at the live point, and any stop while Rune wants to listen is tried again (`RetryRules`, tested); see
  DECISIONS 2026-12-29 and HARDWARE_TESTS 28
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
- [x] Media screen layout after Rune's target picture (built 2026-12-27, not yet in the car): every station
  on one curved wall of trapezoid tiles across the whole width, with even gaps, a faded mirror and dark
  edges, and stations repeating round the ring; the current one in a large lit tile left of the middle with
  the card joined to it (status, name, programme, song, artist; no buttons); a tap on the large tile starts
  or stops the radio (a small sign shows which), a long press adds or removes the favourite; logos on their
  own plates; a nearly black background with one soft glow in the theme's colour; tabs, Settings (and
  Search for podcasts) at the top, no Home button; favourites in a thinly outlined 64 dp bar, five a page,
  with ‹ ›; the Play/Settings bar removed for the dock. Podcasts in the same frame: the picture, the card
  with ⏪15 ▶/❚❚ 30⏩ at 64 dp and the progress, the episodes on the right, shows in the bar. The wall's
  geometry in plain Kotlin with tests. The flat dock and the media screen lit after Rune's second target:
  Lucide outline icons, the dock's light centred on the chosen button, the large tile's light, the tab
  line's glow, and see-through logos cropped to 78 % of their plate. Approved by Rune after five fixes
  (2026-12-27): logos drawn once on their plates and smoothly scaled, so they are no longer jagged; a weaker
  close glow round the large tile; the Media icon's glow follows its lines; the dock's top line falls off
  along a bell curve; the mirror under the large tile at a third (HARDWARE_TESTS 18)
- [x] The media screen's own menu (built 2026-12-28 on the emulator, not yet in the car; replaces the dock
  there): Station, Stop/Play and Settings on the radio, Search, Pause/Play and Settings on Podcasts, three
  180 dp buttons in the dock's look; Settings and Search left the top right; no sign on the large tile.
  Round previous/next buttons over the wall's ends on the radio. The favourites bar 48 dp drawn in a 64 dp
  touch area, with a gradient, and the favourite playing lit like the chosen dock button. Station search of
  the app's stations: the list usable while driving, typing only when parked. A status row along the top:
  arrival while guiding, the internet sign and the clock, shared for the map screen later. One shared online
  source for the map, the speed sign and the row. Tests: station matching, stepping, the internet sign
- [ ] System messages: decide with Rune what to show (the Messages corner is dimmed and not tappable until then)
- [x] Star on the radio widget: filled steps through favourites only, outlined through every station; saved
  per profile; steering wheel follows. Checked on the emulator with the widget and media keys (2026-12-22)
- [ ] Migration test for database version 8 written but not run (instrumented tests erase the emulator's data)
- [x] Home screen styled like the radio screen, same layout: the bottom buttons as one framed bar of icons
  and names, the page name as an accent title. The frame is set per skin; checked in all three skins on
  the emulator (2026-12-22)
- [x] A long press on the large station only ever added the favourite, never removed it; Remove in the
  favourites' settings and Follow on podcasts had the same fault. The toggles kept the favourites and follows
  from when the screen opened. Fixed and checked by hand on the emulator (2026-12-27); the instrumented
  `FavouriteToggleTest` is only compiled, not run. It may also explain the P4 note below
- [ ] Once seen on the emulator: P4 was a favourite again after being removed. Not reproduced: removing it
  again survived a restart. Watch for it
- [ ] Instrumented test for `ProfileDao.orderFavorites` (written code only checked on the emulator)
- [x] Programme pictures from NRK: seen on the emulator for mP3 (2026-12-22)
- [ ] Instrumented tests not run for the radio screen: they erase the emulator's data. Run them when that
  is acceptable
- [ ] On the XTRONS: playback, steering wheel buttons, calls and navigation prompts (HARDWARE_TESTS.md section 7)
- [ ] Audio sources: DAB, Bluetooth, Spotify, as tabs beside Internet radio and Podcasts. Through their apps'
  media sessions: show what is playing and offer Previous and Next, or open the app
  - [ ] DAB signal in the status row: check on the XTRONS whether its DAB app shares station and signal with
    other apps. Show it only if real values can be read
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
- [x] Adding and removing stations (built 2026-12-28; seen on the emulator, not yet in the car). In the radio's
  Settings: hide a built-in station and put it back; add one from Radio Browser's open directory while parked
  (search Norway or every country, Test, edit the name, Save); delete an added one after one question. The
  directory is asked only for HTTPS streams, and every redirect and playlist is checked again; http is refused.
  An address with a token or session is not saved: the station's own is, resolved when played. A station
  playing when hidden or deleted plays on until another is chosen; the last visible station cannot be
  removed. Deleting also removes it from every profile's favourites and last station. Tests: the lists, the
  wall's stations, saved addresses, playlists, the directory's answers and failover, Test's pausing and
  resuming, 1, 2, 5 and 40 stations. Checked on the emulator: database 10 to 11 kept every row
- [ ] Migration test for database version 11 written but not run (instrumented tests erase the emulator's data);
  the upgrade was checked by hand on the emulator instead (every table's rows the same before and after)
- [x] With fewer stations than the wall's tiles, the ring repeats them: kept so (Rune, 2026-12-28)
- [x] The same name in another format is marked "Similar: <name>" and can still be chosen; "In the app" stays
  by stream (Rune, 2026-12-28). Choosing Norway or All countries after a search searches again, and a new
  search cancels the one before it. Seen on the emulator (2026-12-28)
- [ ] Later: auto-resume after ignition on, a source for Radio Norge and Radio Rock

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
- [ ] Speed from GPS for now; the car's own speed from the OBD2 adapter in Phase 6 of the plan below
  (reading only, never through the CAN decoder box)
- [ ] Traffic messages from DATEX II (Statens vegvesen): free, but Rune must order access and gets a user
  name and password, kept in `local.properties` and never committed. Credit Statens vegvesen as source
  - [x] Rune has the account; DATEX_USER and DATEX_PASSWORD are in `local.properties` (2026-12-23)
  - [ ] The v3.1 GetSituation snapshot answers 401 Unauthorized with them (2026-12-23). Rune: check the user
    name and password against the two emails from datex@vegvesen.no, or ask them whether the account is active.
    The browser login fails too, and the user name matches the email, so Rune is asking datex@vegvesen.no.
    Rune reports it works now (2026-12-24), probably after activation. Fetched once 2026-12-26 to look at a
    real answer; the launcher uses the open WFS layer instead (Phase 4a) and does not use the login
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

## Plan: alerts, road data and car (from Rune's LAUNCHER_PLAN.md, 2026-12-25, not started)
Rune's plan, in Norwegian, is kept outside the repository; this is it in English, merged with what exists.

**How we work on it**
- Before Phase 1: a short overview of the architecture, how the speed sign finds the road, and which NVDB
  version it uses (API Les v4)
- One phase at a time: propose a plan for the phase, wait for Rune's approval, then build. Build and run
  the tests before calling it done
- Follow the patterns, UI framework and libraries in use; ask before adding a dependency
- Never guess API fields or ids: check them against the documentation or a real answer
- Keys and passwords only in `local.properties`, never in Git

**Rules for everything**
- The launcher never crashes or hangs because the network, GPS or an API is missing
- Show nothing rather than wrong data; mark data that is old or uncertain
- While driving: large touch targets, little text, no dialogs that must be answered
- Every alert goes through the alert centre (Phase 1); no feature plays sound itself. The speed
  warning's chime moves onto it, and Google's spoken directions get a rule for sharing with it (Rune,
  2026-12-25)
- Every alert type and feature can be turned off in Settings

### Phase 1: Alert centre (built 2026-12-25; works on the emulator, not yet in the car)
One shared system that takes alerts, picks what is shown and controls the sound (`feature/alerts`).
- [x] Not a widget: it runs while the launcher runs and shows as a banner over the top of the pages, on
  every page and over the full-screen map (Rune, 2026-12-25). With another app in front, such as Google
  Maps, sound only; a banner over other apps would need Android's "Display over other apps"
  permission, decided later
- [x] Settings > Alerts: alerts on or off; per type Off, Icon, Chime or Speech, with defaults from the
  priority; alert sounds on or muted; how long the mute lasts; the spoken language; and, while parked,
  Send test alerts for every type
- [x] The speed sign stays a widget; its over-limit chime now goes through the centre (no banner, as
  decided 2026-12-23). The next limit and speed camera countdowns come in the banner in Phase 3
- [x] An alert has: key (the object), type, priority (from the type), title, icon, distance and time to
  the point, expiry, the sound it asks for, and an optional speed sign
- [x] Priorities: Critical (accident, closed road, level crossing): speech, interrupts lower sounds.
  High (speed camera, average speed check, speed bump): chime. Normal (new limit, slippery road,
  wildlife): chime. Low (pedestrian crossing, service): icon only. Settings can only lower what an alert
  asks for
- [x] One main alert and at most two small icons at a time
- [x] Never two sounds at once; the sound queue is sorted by priority, then time to the point
- [x] Drop alerts that expired or were passed before they were played
- [x] The same object is alerted once per pass; it is not alerted again for 5 minutes after it was passed. An alert that only
  expired, as in a GPS gap, may go on without a second sound
- [x] Audio focus with `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, as navigation guidance; given back when the
  sound ends, fails or is cut off, and after 12 s at the latest. A podcast is marked as speech, so it
  pauses during alerts and goes on afterwards; the radio only drops. Checked in Android's audio log on
  the emulator: two chimes one after the other, and Norwegian speech, each released
- [x] Spoken in Norwegian by default, English as a setting (Rune, 2026-12-25). Without a voice for the
  language, alerts chime and Settings says so. The emulator's Google voice speaks Norwegian
- [x] During a route with Google's voice on, only Critical alerts speak; the rest chime (Rune, 2026-12-25)
- [x] Mute on the banner and in Settings; the icons still show, and a crossed-out speaker shows in the
  status bar while muted. Mute lasts: This trip (until the screen goes off, default), 1 hour, or Until
  on (kept over restarts) (Rune, 2026-12-25). The mute also silences the speed warning's chime
- [x] Done when: unit tests cover priority, queue, expiry and duplicates (22 new tests), and a test screen
  can send fake alerts of every type
- [ ] In the car: HARDWARE_TESTS section 9
- [ ] Later, if wanted: the banner on the other launcher screens too (Radio, Settings)

### Phase 2: Road position and tunnel mode (built 2026-12-25; works on the emulator, not yet in the car)
One shared service for every road feature, reusing and extending the speed sign's road matching.
- [x] Delivers: the road, the position along it, the direction of travel along the road link, the speed,
  and how sure the match is (`feature/road`: RoadTracker for the whole app, RoadMatcher, RoadPosition)
- [x] NVDB's road network (vegnett v4, segmented) in the same tiles as the limits, saved on the unit; checked
  against a real answer first. Only carriageways, never the centre line of a divided road; one-way from the
  lanes (E6 at Mastemyr: the east carriageway has lanes 1 and 3 and runs north)
- [x] Uses distance, heading and the previous position; copes with parallel roads, crossing bridges and
  ramps. A road not joined to the car's must win three positions in a row. Ignores the GPS heading below
  about 11 km/h (kept at a red light). Private roads beside the road count as further away
- [x] Finds the road **ahead** of the car along the road (`roadAhead`), through junctions only where the way
  on is clear. Phase 3 puts the objects on it
- [x] Where the road splits and no route is known: the match is unsure and the road ahead stops at the car's
  own link until it is clear
- [x] Tunnel mode: without a usable GPS position for 3 s the car is moved along the road at the last speed,
  marked as estimated, uncertainty growing by 15 % of the distance; it catches up smoothly when GPS returns.
  Up to 30 minutes. OBD2 speed later (Phase 6)
- [x] Runs while Google Maps is in front: RoadService, a foreground service with the quietest notification
- [x] The speed sign and over-limit chime moved to the whole app (SpeedSignModel), so the chime also comes
  behind other apps; in a tunnel the last limit stays with a yellow bolt and no warning
- [x] Settings > Trips: records each drive's GPS positions on the unit (off by default), copy to Downloads,
  delete all
- [x] Replay tests: straight road, parallel road, ramp, bridge, divided road, private road, tunnel outage,
  unclear junction, the road ahead
- [x] Fixes after a review (2026-12-25, see DECISIONS): the road ahead goes past motorway exits and onto the
  right carriageway, stray GPS positions do not change or lose the road, a poor GPS is not sure beside
  another road, and long tunnels fetch the roads ahead. Unit tests only
- [ ] Car test (HARDWARE_TESTS section 10), and record some trips to replay against the matching
- [ ] Later: a test that replays recorded trips from a git-ignored folder on the Mac, against saved tiles

### Phase 3: Road alerts from NVDB
NVDB API Les v4 (already used for the speed limits). Each type's entry in the data catalogue
(datakatalogen.atlas.vegvesen.no) was read, and its properties checked against real answers (Rune,
2026-12-25). In three pull requests: 3a point alerts, 3b average speed check, 3c next speed limit.

**3a: point alerts (built 2026-12-25; works on the emulator, not yet in the car)**
- [x] Speed camera (162 ATK-punkt): chime, with distance, limit and own speed
- [x] Speed bump (103 Fartsdemper): chime; humps, cushions and raised junctions, and those without a type.
  Not rumble strips or narrowings
- [x] Level crossing (100 Jernbanekryssing): speech; only "I plan" (at road level), not "Veg over" or "Veg under"
- [x] Pedestrian crossing (174 Gangfelt): icon only; a chime at a limit of 60+ or when the speed sign says over
- [x] Wildlife (291 Viltfare, a stretch): chime where the stretch begins (decided by Claude Code, Rune left it open)
- [x] Toll station (45 Bomstasjon): icon only, a new alert type; not ferry points or ended ones
- [x] On divided roads NVDB places most objects on the centre line: found through `RoadLink.parent`
- [x] Ids found: average speed check 823 Streknings-ATK (its ATK points are linked to it), toll stations 45,
  wildlife 291. Sharp bends: later, from 639 Kurvatur or the warning signs, needs its own study
- [x] Fetched per tile with the road network, around the car and 1.5 km ahead, and saved on the unit as
  files like the road network and limits (Rune, 2026-12-25, instead of Room). Works without coverage where
  fetched. `X-Client` header, and tried again after 30 s
- [x] Timing: 6 s before the object (80 m at 50 km/h, 130 m at 80 km/h); speed cameras 15 s before; never
  later than 50 m before
- [x] Speed camera: its direction of control, turned into the sequence's way through the road reference,
  must match the direction of travel (alerted anyway when missing). Distance counting down, the limit and
  own speed; one more sound when over the limit (follows Settings > Speed warning > sound); gone as soon as
  it is passed
- [x] No new alert while the road is unsure; those given go on while on the same link. In a tunnel the
  estimate goes on alerting
- [x] Fixes from Rune's review of PR #3: twins are passed together; an object on several sequences is passed
  at its first placement and alerted once; the camera's over-limit chime follows the Speed camera setting;
  the pedestrian chime uses the speed sign's over; alerts given go on while unsure on the same link
- [x] Emulator: a drive north on E18 Mosseveien showed "Speed camera 370 m, 89 km/h" with a 60 sign,
  counting down, gone after the camera
- [ ] In the car: HARDWARE_TESTS section 11

**3b: average speed check (branch `feature/average-speed`)**
- [x] Average speed check from NVDB's 823 Streknings-ATK: the stretch itself is the check, so start and
  end are never paired by being close. Only stretches with an Id nummer and at least 500 m. Alerted like a
  camera 15 s before the start; started when the car is inside the stretch in its direction, having seen
  the start ahead; ended at the end, given up if the car leaves the road
- [x] Shows the distance left, the average and the speed that ends the average at the limit:
  `allowed time = so far + (L - d) / G; time left = allowed time - t; target = (L - d) / time left;
  shown = min(target, G)`. Never a speed over the limit. With no time left (time left <= 0) the car has
  already used more than the time allowed, so the average cannot end over the limit: the limit is shown.
  "Slow down" without a number only when the target is under 30 or half the limit (Rune's correction of
  the plan, which said "Slow down" for no time left). A changed limit counts per part. Goes on through
  tunnels; the average is then marked estimated (≈)
- [x] Started also when the position is lost at the start, as at a tunnel mouth, if the car is found no
  further in than it could have driven (found on the emulator in Ellingsøytunnelen)
- [x] Tests: the wrong direction, passing, a parallel road, the average, a target over the limit, no time
  left, leaving the road, unsure, a tunnel, a gap at the start
- [x] Fixes from Rune's review of PR #4, each with a test that failed first: a check over several
  placements is one stretch, its pieces ordered as driven with their own metres from NVDB's road segments;
  only the first piece's entry is the start, so a car joining or starting up after it gets no check; the
  distance is the car's place in the check when sure, corrected down after a tunnel estimate, and GPS
  noise in a queue adds nothing; without a live limit NVDB's limit for the road position, else the
  average without a speed to keep; without a road the average is hidden until the road is back; a check
  under way stays the main banner below critical alerts, with its own start and end cameras folded in
- [ ] In the car: HARDWARE_TESTS section 12

**3c: next speed limit (branch `feature/next-speed-limit`)**
- [x] Next speed limit: "New speed limit [60] 300 m" when the limit ahead on the car's own road and way
  differs from the current one. Found along NVDB's road sequences, not by distance on the map: each limit
  now keeps its placements (sequence, from, to, and the lanes' way), saved in speed tile format 3. Old
  format 2 tiles are used and fetched again
- [x] Alerted 15 s ahead, at least 100 m. A chime only when the limit drops and the car is over the new
  one (with the margin from Settings); otherwise an icon. Gone when passed
- [x] Nothing when the road position is unsure, or when the live sign shows another limit than NVDB has
  for the road. Without a live sign: the road's limit in a tunnel estimate, or on a sure road when it is
  the limit the sign keeps. A variable limit whose schedule is not known stops the search; a school limit
  in force counts
- [x] Tests: a drop with a chime, not over gives an icon, a rise gives an icon, only within 15 s, the
  other direction, a road beside, passing, the sign disagreeing, no live sign, a kept sign, unsure, a
  tunnel, a gap and
  an unknown variable limit, a school limit, a limit placed on the centre line; placements and the file
- [x] Emulator: on the way to Ellingsøytunnelen from Ålesund "New speed limit [80] 170 m" in the 60
  zone, then the camera took the banner. A drop could not be driven there: the emulator's fixes have no
  heading and southwards is matched the wrong way. Replayed on the same NVDB tiles with headings, the
  60 was found ahead southwards from 500 m, counting down
- [x] The limits are loaded along the estimated position in long tunnels, and further ahead. Unit tests only
- [ ] In the car: HARDWARE_TESTS section 13

### Next, in this order (Rune, 2026-12-27)
- [x] Media screen layout (built 2026-12-27, pull request #19, not yet in the car: HARDWARE_TESTS 18)
- [x] Priority road and duty to give way, from NVDB (built 2026-12-27, not yet in the car: HARDWARE_TESTS
  19; the diamond is off by default until Rune decides). Plan approved by Rune 2026-12-27 with changes:
  - Checked in real answers (Indre Fosen): type 596 Forkjørsveg is a line on the links; type 96 Skiltplate,
    property 5530: 202 give way 7642, 204 stop 7643 (from the data catalogue), 206 priority road 7644,
    208 end 7645. Facing is property 1894 "Ansiktsside, rettet mot". Of 196 give-way plates, 165 are
    registered on the priority road facing out ("Parallelt fra veg") 0-15 m from the junction; 31 lie on
    the road that gives way, facing along it. No 204 or 208 in Indre Fosen (279 and 1,335 in Norway).
    NVDB's firewall rejects "OR" in a filter: one request per sign number
  - Before building: find in NVDB's documentation how to get only a 596 object's part inside a tile, or
    without geometry; report KB per tile for 596, 202, 204 and 208. If it cannot be cut, fetch each object
    once by id and share it between tiles
  - Checked 2026-12-27 (Claude Code; NVDB's OpenAPI description at /api-docs/vegobjekter, and real
    answers). Waiting for Rune before building:
    - A 596 object cannot be cut to a tile: `kartutsnitt` compares the object's bounding box, and
      `segmentering=true` cuts only by county, municipality, road reference, contract area, national road
      route and road manager. But `inkludergeometri=ingen` with `inkluder=egenskaper,lokasjon` leaves the
      geometry out and keeps where it lies (link sequence and positions), which can be matched against the
      road network each tile already loads. Fetching by id (`ider=`) is then not needed
    - Compressed KB per tile (12 real tiles each): 596 with geometry, as limits are fetched today, median
      132, max 520 (Indre Fosen); 596 without geometry median 2.0, max 4.1. 202 median 1.6, max 3.9; 204
      median 1.4, max 1.6; 208 median 1.4, max 1.7 (tiles across Norway with such a plate)
    - Sideposisjon H/V is against the link sequence's own direction, not the metering: of 2,035 plates and
      sign posts in Indre Fosen with their own position, 2,033 stand on the side it gives by the link,
      including all 41 on links metered against the link direction
    - Rule 3 on the 165 plates facing out: 137 clear-cut (one car road on the plate's side within 20 m:
      66 municipal, 33 private, 31 county, 7 forest roads); nothing for 28: 13 with two roads, 11 with no car
      road within 20 m, 4 with no side (M). With 30 m: 122 clear-cut, 31 with two or more. 106 of the 165
      stand on a 596 stretch, 55 do not. Driveways are mostly not in NVDB's network, so they are not counted
  - Yellow diamond beside the speed limit while the car is surely on a 596 stretch; hidden while a 202 or
    204 is shown on the car's road, and in roundabouts. Never both
  - Plates facing along the road: on the car's road and way, with a junction of at least three car-road
    arms (arms, not ports) within 60 m past it, passing over other nodes
  - Rule 3, plates facing out: given to the side road only when every car road within 20 m on the plate's
    side, private roads and driveways too, is exactly one; check with real plates whether sideposisjon
    H/V is against the metering or the link's own direction. Run on all 165 plates in Indre Fosen: how many
    are clear-cut, and how many give nothing, by reason; compare a few with road photos or Rune's knowledge
  - Shown through the alert centre with a setting to turn it off, never spoken: 202 an icon with its
    distance from about 150 m, 204 with a chime, gone when passed; 208 for a few seconds, only where the
    plate is registered. Nothing on the way out of a junction, on a crossing road, on a cycle path or on
    the priority road; once per roundabout. No data or an unsure road or way: nothing. Never "give way to
    the right" or "you have priority"
  - Same tiles, cache and matching as the other road objects. Check on Fv 720 in Indre Fosen; replay the
    two trips in `trips/` and report how often each sign would have shown, counts only, never positions.
    Rune compares with the real signs (HARDWARE_TESTS)
  - Built 2026-12-27 as approved (596 without geometry, sideposisjon by the link's own direction, 20 m for
    rule 3), with Rune's four additions: a plate given by rule 3 to a side road that is a 596 stretch there
    gives nothing; a plate given to a side road holds only for a car driving towards that junction on it;
    "clear-cut" is one candidate, not proven; give way stays unconfirmed in HARDWARE_TESTS 19
  - 596 against the 206 plates in Indre Fosen (addition 3): of 173 plates, 144 stand on a 596 stretch and
    29 (17 %) do not (25 with no 596 end within 200 m, 4 with one 50-200 m away). So the diamond's setting
    is off by default (Settings > Alerts > Priority road), told to Rune; give way and stop are on
  - Replayed the two trips over the real NVDB tiles (counts only): trip 1 had 48 give-way plates in its
    tiles (16 along the road, 6 kept with a junction past them; 32 facing out, 25 given to a side road),
    trip 2 had 39 (13 along, 5 kept; 26 out, 20 given). No stop or end plates. Give way would have shown
    once and twice. The diamond showed in 934 and 971 of 1,330 and 1,040 fixes. At first it went off and
    on again within 5 s 14 and 18 times, every time from a second or two of an unsure match at a junction;
    now a diamond shown stays through an unsure position on the same priority road for up to 5 s, never
    comes on while unsure, and the trips give 3 and 4 periods, one gap under 5 s each, and none on under 5 s
    Together 18 of the trips' 29 plates facing along were left out (11 kept); counted once each across both
    trips, 10 of 17 different plates
  - Review of #21 (2026-12-27): Rune approves the 5 s hold and counting the roads leaving a node; the diamond
    stays off by default. The diamond now stands on the line under the sign, before the car's speed, so a
    note can never be under it (it covered the first letter of "School zone may apply" on the emulator)
  - Plates facing along that are left out, followed up to 300 m along their road and way to where the road
    ends (the first junction where it does not go on). Indre Fosen has 31 such give-way plates (no stop),
    17 kept and 14 left out; the trips' 10 left out are among the 14. Of the 14:
    - 7 lead to a road end where a give-way plate is already placed for the same road and way (at 109-248
      m), and all 7 have a distance plate (802) on their post: advance signs
    - 1 leads to a road end without its own plate (at 226 m, past a private road at 98 m), with 802
    - 6 lead to none: 3 go on past 300 m, 2 reach a node where their road splits, 1 is not on the network;
      none of these has 802
    Of the 17 kept, 5 also have 802: 3 are shown at their own place because a municipal or private road
    joins 23-51 m on, while the road end 108-243 m on has its own plate (an early second alert); 2 reach a
    split. A rule is proposed to Rune; not built
  - Rune's Street View check (2026-12-28): give way stays unconfirmed. At Fv 720 S4D1 m 4408 he saw no
    give-way sign for the side road, only one about who goes first on the bridge; at Fv 720 S2D1 m 8481 and
    Fv 715 S9D1 m 2798 there are signs the app does not show, for a road not known yet (HARDWARE_TESTS 19)
- [x] Advance give-way signs (built 2026-12-28 on `fix/advance-signs`, not yet in the car): a give-way
  plate facing along with a distance plate (802) on its post is for its road's end, not for a side road
  before it. The end's own plate there: the advance one is left out; no plate there and the end clear
  within 300 m: shown at the end; otherwise nothing. The 802 plates' posts cost one more request a tile,
  0.3 KB compressed (at most 0.7 on 20 tiles), and the give-way plates' posts 0.1 KB more (at most 0.2).
  Tile format O5. On real tiles: Indre Fosen's 13 advance plates now give 1 give way more (941388951, at its
  road's end) and 5 fewer (85585765, 87145930 and 942573126 shown early before a minor junction, 85720565
  and 765107577 that reach a split); on the trips 1 more and 1 fewer
- [x] Google place search in Navigation (built 2026-12-28 on `feature/place-search`, not yet in the car):
  Places API (New) over plain web calls, no new dependency; Norway, Sweden and Denmark with a 50 km bias
  round the car (rounded to about 1 km); one session token per search, ended by the details (id and
  location only); at most 9,000 of each call a month; the official Google Maps logo while Google answers;
  Android's address lookup at once, with a note, on a refusal, a broken answer or the month's calls used up.
  Google places are kept by label, place ID and a position for at most 30 days (EEA terms); Google's text
  only in the suggestion list. Routes start by place ID (works with SDK 8.2.0 on the emulator), else by the
  position. Recent places can be renamed while parked. See DECISIONS 2026-12-28
- [x] The place search's look after Rune's keyboard-target picture (built 2026-12-28 on
  `feature/place-search-look`, not yet in the car): glass field and list, 73 dp rows that start the route
  on a tap, the Google Maps logo in a strip at the bottom of the list only with Google's answers, HomeCorner
  and StatusRow on top; the same look on the Navigation screen and for Rename. See DECISIONS 2026-12-28
- [x] Our own on-screen keyboard, inside the launcher only (plan approved by Rune 2026-12-28, built
  2026-12-28 on `feature/own-keyboard`, not yet in the car). After the keyboard-target picture: 229 dp high
  (y 371-600) on #162029 with the dock's lit top line, four rows of 78 x 45 dp keys with ÆØÅ, 123 for digits
  and the signs addresses and names need, Search or Done (Next in the destination's name) as the field needs,
  a capital first in names, a held backspace that deletes on. Android's keyboard is kept closed in our fields
  with Compose's `InterceptPlatformTextInput`; Settings has Launcher's keyboard / Android's keyboard. All
  eight fields are on `TextFieldState`; typing still waits for "I am parked". No new dependency. Unit tests,
  and checked on the emulator. See DECISIONS 2026-12-28

### Phase 4: Traffic, slippery roads and the ferry
In this order, each planned and approved on its own (Rune, 2026-12-26).
- [ ] 4a Road messages: accidents, closed roads, road works and convoy driving; alert only for events ahead
  of the car or on the chosen route. From Statens vegvesen's open map service (WFS layer
  `datex_3_1:Situation`), not the DATEX feed (DECISIONS 2026-12-27). Plan approved by Rune 2026-12-26
  - [x] 4a-1 Messages on the car's own road (built 2026-12-27): fetched every 5 minutes while driving for a
    box around a rounded point, last good copy kept, placed by NVDB section and metre; an early notice and a
    close alert per message, spoken only for fresh accidents and closures; an accident without a place only
    on the car's road number; temporary speed limits on the sign; the age in Settings > Alerts. Unit tests
    and a fetch on the emulator; no alert seen on real messages yet, not yet in the car (HARDWARE_TESTS 14)
  - [x] 4a-2 Messages on the chosen route, and ferry messages (built 2026-12-27, not yet in the car). Plan
    approved by Rune 2026-12-27 with changes; two pull requests
    - [x] Route changes and road messages on the route (built 2026-12-27, first pull request): "New route,
      arrival 17:12" with a chime through the alert centre, not for the first route, after leaving the route
      or within a minute, with a reason only when a closure or accident on the old route explains it.
      Messages up to 200 km ahead from at most 3 more boxes every 15 minutes, matched to the route by NVDB
      shape and direction; a closure on the route is given at any distance, planned ones only if they hold
      on arrival; one alert per situation from route and road. Unit tests and a route on the emulator
      (Oslo-Lillehammer: 2 route boxes, 17 sure and 2 unsure of 97 near the route); not yet in the car
      (HARDWARE_TESTS 16). "Find another route" left out (Rune)
      - [x] Fix from the review (built 2026-12-27): route boxes are kept while they cover the route ahead,
        so they are not fetched again each time the car's box moves (simulated 400 km: 39 fetches, was 304)
    - [x] Ferry messages (built 2026-12-27, second pull request): cancelled, delayed or changed ferries on
      the route or the car's road, placed on the whole crossing from quay to quay; on the route matched by
      its quays. Cancelled is spoken (at any distance on the route), delayed chimes, a changed timetable is
      an icon; "other" gives nothing. Unit tests and a route over Vangsnes-Hella on the emulator (quays 3 m
      and 0 m from Google's line; notice at 1.3 km, close alert to the quay); not yet in the car
      (HARDWARE_TESTS 17)
  - [ ] Google's closure prompt: show the Navigation SDK's own prompt about a suspected closure and let taps
    through to the map only while it is visible (Prompt Visibility API). It must never have to be answered.
    Planned on its own (Rune, 2026-12-27). Today the prompts are off and the map takes no taps
- [ ] 4b Slippery road: first Statens vegvesen's own road weather stations (DATEX `GetMeasuredWeatherData`
  and `GetMeasurementWeatherSiteTable`, new readings every 10 minutes, or the same map service's weather
  layer as 4a, checked when 4b is planned); check in a real answer whether they
  give the road's surface temperature. MET's Locationforecast where no station is near: near zero with
  precipitation now or lately. Say "Risk of slippery road", never that it is slippery. Follow MET's terms
  for `User-Agent` and caching. The contact in the User-Agent is Rune's own email, agreed for this private
  launcher (2026-12-25). It goes in `local.properties` as `MET_CONTACT`, never in Git, and must be
  changed if the launcher is ever made public
- [ ] 4c Ferry card for Flakk-Rørvik (Fv 715), Rune's way to Trondheim:
  - The next departures from the quay the car is heading for, and whether it is reached in time. Both quays
    when the direction is not known
  - Entur's journey planner: `POST https://api.entur.io/journey-planner/v3/graphql`, open data (NLOD), with an
    `ET-Client-Name` header. Quays: Flakk ferjekai `NSR:StopPlace:58661`, Rørvik ferjekai (Indre Fosen)
    `NSR:StopPlace:58664`, looked up in Entur's geocoder 2026-12-26. Buses use both stops too, so only
    ferry departures count. Never look Rørvik up by name: there is another one in Namdalen
  - To check in a real answer: whether it has live times and cancellations. If not, say "Timetable"
  - "In time" is only about arriving before departure, with a margin. Never say there is room on the ferry:
    the queue is not known
  - Cancelled or late departures and messages stand out. Without a network, show the last saved timetable
    and its age
  - On the crossing: no road alerts, and the road is found again when driving ashore, also after the GPS
    has been gone on the car deck. Not tested by anyone yet
- [ ] 4d Toll cost: count passes and show a sum per trip and month as "approx."; the hourly rule and
  discounts only if the data exists
- [ ] Later, if wanted: a mountain pass card with status, height, weather and a webcam picture when the route
  crosses a pass. No webcam while the car moves. The ferry card took its place

### Phase 5: Driving mode and everyday features
- [ ] Driving mode: a simpler view while moving, with different speeds for on and off so it does not
  flicker in queues
- [ ] Night theme: switch at sunrise and sunset where the car is; red to match the TT's instruments;
  manual override. Also covers the dark map item under Milestone 3
- [ ] Destination suggestions from time, weekday and starting place, with travel time. History only on
  the unit, can be deleted, never logged
- [ ] Ahead of me: one button showing the next fuel station, rest area and toilet ahead, with distance
- [ ] Media: carry on where it stopped at start (the "auto-resume" item under Milestone 4); suggest a
  podcast episode that fits the travel time; switch to a downloaded podcast when the network drops (the
  download item under Milestone 4)
- [ ] Radio switching: first find out whether the XTRONS gives access to DAB or FM (the audio sources
  item under Milestone 4). If not, drop it and say so

### Phase 6: Car and trip
- [ ] OBD2 over Bluetooth: coolant, voltage, speed and boost; ask the car what it supports and show only
  that. Read only: never write to the car or clear fault codes. Rune has an OBD2 Bluetooth adapter fitted
  in the car (2026-12-25); the spec already allows OBD readings (section on Vehicle Integration). Its make
  and protocol are to be found first (HARDWARE_TESTS), and the spec's no-writing rule holds
- [ ] Trip log: length, time and average speed per trip, on the unit only
- [ ] Trip summary when parked: time, length, average speed and toll cost
- [ ] Parking memory: the last good position when the unit loses ignition; saved regularly while driving,
  since power can go at once. Never logged
- [ ] Service book: oil, EU inspection and tyre change by date and km; the odometer can be corrected by hand
- [ ] Start animation: a car and sweeping needles, at most 2 s, never delaying the reversing camera or
  the rest of the start

### Car test after every phase (add to HARDWARE_TESTS.md per phase)
- [ ] Cold start and waking from sleep
- [ ] The reversing camera comes up as before
- [ ] Alerts are heard over the radio, and the sound comes back afterwards
- [ ] Alerts work while the Google Maps app is in front (needs the alerts to run outside the home screen)
- [ ] Everything copes with losing mobile data
- [ ] The screen is readable in sunshine and in the dark
- A passenger watches the screen and takes notes, or the test runs from a recorded GPS log

## Fixes from the first drive with the XTRONS (Rune, 2026-12-25)
- [x] The map jumped every 10 to 15 s while driving without a route: it now takes the road tracker's
  position, the best of the providers, instead of the newest from any. Checked on the emulator; not yet in
  the car (HARDWARE_TESTS.md, section 6).
- [x] A tap on the map shows its round buttons instead of opening Google Maps; they hide after 8 s.
  Checked on the emulator.
- [x] The speed and the speed warning dropped out when the GPS was less sure of the speed (found in two recorded
  trips, 2026-12-26): such speeds are now smoothed (`SpeedReadings`). Unit tests and a replay of the trips;
  not yet in the car (HARDWARE_TESTS.md, section 6).
- The other findings of that drive are under Milestone 3 (place search, Google's voice and language) and
  Milestone 2 (the iPhone and the OBD2 scanner in Phones).

## Fixes from Rune's drive with main (reported 2026-12-31)
- [x] The car jumped forward on the map instead of gliding, without a route: the map now follows one smooth
  position frame by frame (`SmoothPosition`), and the car is the launcher's own arrow at the camera's target
  instead of Google's dot. Measured on the emulator and replayed with the head unit's fixes from Rune's two
  drives; not yet in the car (HARDWARE_TESTS.md, section 31). See DECISIONS 2026-12-31.

## Milestones 5-7
Not started. One check is brought forward from Milestone 7: whether the XTRONS firmware
allows a third-party home app.

## Known test problems
- `MainActivityTest.mapWidgetLeavesTouchesToTheLauncher` fails on `TT_Headunit_API_34` (2026-12-22): it looks
  for "Finding position…", which the emulator's fixed location probably skips. Not caused by the radio.
- Instrumented tests uninstall the app afterwards, which erases its data on that device. Never run them
  on the XTRONS.
