# Tasks

Acceptance criteria are in [PROJECT_SPEC.md](PROJECT_SPEC.md), section 7.

**Current:** Milestone 1 is complete on the emulator. The app installs and runs on the XTRONS (2026-12-21).
Milestone 2 works on the emulator with simulated phones; not yet tried on the XTRONS.
Milestone 3 works on the emulator; not yet tried on the XTRONS. The live map, with the owner's key, and
the destination buttons work on the emulator (2026-12-22), including Google Maps' floating window.
**Next:** try the current version on the XTRONS, especially section 6 of HARDWARE_TESTS.md, then
Milestone 4, internet radio.
**Still to confirm on the XTRONS:** screen size, Android version and home app selection, see [HARDWARE_TESTS.md](HARDWARE_TESTS.md).

## Milestone 0: environment and baseline
- [x] Android Studio, SDK, emulator, JDK
- [x] Kotlin/Compose project, Gradle Kotlin DSL, git, .gitignore, README
- [x] Emulator builds and launches; versions recorded in DECISIONS.md
- [ ] XTRONS hardware details recorded

## Milestone 1: home and widget engine
- [x] Full-screen landscape home with top status and bottom dock
- [x] Page navigation and persistence
- [x] Widget registry, grid placement, resize and collision rules
- [x] Editor with add/move/remove/save/cancel; safe default layout
- [x] Built-in clock, app shortcut and sample radio widgets
- [x] Unit tests for bounds, overlap, serialization and migrations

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
- [ ] Radio favorites per profile: with radio in Milestone 4
- [ ] Real phone detection: feasibility test in Milestone 5

## Milestone 3: themes, templates, apps
- [x] Audi-inspired, Mercedes-inspired and neutral skins
- [x] Editable starter templates
- [x] Installed-app discovery and launcher shortcuts (done in Milestone 1)
- [x] Play Store shortcut with fallback
- [x] Navigation and video app hubs, chosen per profile
- [x] Live map widget (Google Maps SDK), needs the owner's key in `local.properties`
- [x] Destination buttons that start directions in Google Maps
- [ ] Dark map: older Google Play services ignore the dark setting, so the map is light on the
  emulator. Needs a custom dark style; check first what the XTRONS shows
- [ ] Destination names are cut off on a one-cell button; consider a shorter text size or a 2x1 default
- [ ] Later: app search, favorites, opening Android's app details, one preferred navigation app

## Milestones 4-7
Not started. One check is brought forward from Milestone 7: whether the XTRONS firmware
allows a third-party home app.
