# Audi TT Smart Launcher — Project Specification and Claude Development Brief

Version: 1.0 (planning baseline)
Owner: Rune
Primary development machine: Mac
Primary target: Audi TT 2008 (8J), XTRONS IMHP94TTA, 9-inch Android 14 head unit
Status: Requirements and architecture; implementation not yet started

## 1. Instructions to Claude (read first)
You are the lead Android engineer for this project. Build a maintainable, production-minded Android launcher in small, testable increments. Use Kotlin, Jetpack Compose, Gradle Kotlin DSL, AndroidX, Room, DataStore, and Media3 as appropriate. Develop on macOS with Android Studio. Do not assume privileged Android access, root, proprietary XTRONS APIs, CAN-bus protocols, TPMS protocols, or Bluetooth routing permissions. Mark unknown hardware capabilities as experiments, not implemented features.

Workflow for every task:
1. Inspect the existing repository before changing files; never overwrite user work without explanation.
2. State goal, files to create/change, assumptions, and test plan.
3. Supply complete, compilable files or directly edit them when authorized, not disconnected snippets.
4. Keep app building after each milestone. Run Gradle build and relevant tests; report actual results and failures honestly.
5. Update TASKS.md and DECISIONS.md with progress and decisions.
6. Ask for hardware screenshots/logs only when a specific capability cannot be established in emulator.
7. Prioritize large touch targets, readability in daylight, offline resilience, and minimal driver distraction.
8. Never require bypassing vehicle safety interlocks. Preserve OEM physical controls and original XTRONS software as fallback.
9. Use placeholder assets and sample UI data only when clearly labeled; never present simulated tire or vehicle data as live.
10. Stop after a coherent milestone and give the next exact action for Rune.

Deliverables: an Android Studio project with source, tests, README, architecture notes, feature flags, documented hardware test procedures, and buildable debug APK. Do not claim release readiness until tested on the XTRONS unit.

## 2. Product vision
A modular, widget-based, landscape Android launcher for the 9-inch XTRONS unit in a 2008 Audi TT, with multiple driver profiles, customizable pages, theme skins, Norwegian internet radio, music, phone integration, navigation, video app hub, installed-app management, and read-only vehicle/TPMS widgets where data can be obtained. Architecture should permit other head units later without promising universal compatibility.

## 3. Confirmed equipment and constraints
- Car: Audi TT 2008, generation 8J. Climate controls are physical rotary controls/buttons, including seat heating controls. No climate control commands are required.
- Head unit: XTRONS IMHP94TTA, 9-inch, advertised Android 14; wireless CarPlay and Android Auto. Exact screen resolution, CPU, memory, firmware and Android API level must be verified on device.
- A CAN-bus decoder box is present. Manufacturer/model, protocol and Android-facing interfaces are unknown.
- TPMS candidate: XTRONS Car USB TPMS Tyre Pressure Monitoring Alarm System for XTRONS Android Car Stereos. NOT installed yet. Four wireless sensors, USB receiver, 433.92 MHz, 0–116 PSI pressure range, -30 to 75 C sensor measurement range, bar/PSI and C/F display, leak/high/low pressure and high temperature alerts. Confirm compatibility with IMHP94TTA before purchase/install. No public protocol or API has been established.
- Development: Mac; Android Studio recommended, IntelliJ already familiar.
- Do not assume Google Play certification, streaming DRM compatibility, native Bluetooth profile controls, accessible CAN data, USB exclusivity sharing, or that device can select a third-party HOME app.

## 4. Core UX requirements
### 4.1 Widget-based pages (foundational, not an add-on)
- Multiple home pages per driver profile, reorderable and individually named.
- Configurable grid layout; start with a 4x4 logical grid as a prototype, adapt based on actual screen density/aspect ratio.
- Add/move/resize/remove widgets; collision checks, snap-to-grid, undo/cancel/save; long-press to edit only while parked when reliable parked state is available, otherwise provide conservative manual editing lock.
- Persistent layout per profile and per page; optional copy layout from another profile/template.
- Built-in widgets: radio, music, clock, weather (optional online service), navigation shortcut, phone, profile selector, installed-app shortcut/grid, vehicle status, TPMS.
- Third-party Android widgets via AppWidgetHost/AppWidgetManager: investigate hosting permissions, lifecycle, resizing, configuration and per-profile widget ID management. Treat as a separate milestone.
- Persistent configurable top status bar and bottom navigation/dock. Keep essential controls accessible.
- Responsive landscape layouts, touch targets ~48dp minimum or larger for in-car use, accessible contrast, large typography.

### 4.2 Profiles and startup
Profiles contain: display name, associated phone identifier(s), skin/theme, pages/widget placements, app shortcuts/order, radio favorites/last station, preferred music/navigation/video apps, startup screen, volume preference if controllable, phone call/music preferences, and other launcher-owned settings.

Global startup setting MUST have exactly these modes:
A. Always ask: show profile chooser at every launcher startup.
B. Last active: restore last selected profile without phone discovery requirement.
C. Automatic: detect known phones; exactly one recognized profile -> activate it; multiple recognized profiles -> MUST show chooser; none -> guest profile. Never silently pick first-connected phone when multiple profiles match.

Initial proposed phone discovery timeout: 10 seconds, configurable (e.g. 5/10/15/20 s). This is a design proposal, not a hardware-validated timing. Late arrival must not unexpectedly change active profile; offer switch instead. Manual profile switch always available. Handle same phone mapped to multiple profiles and one profile mapped to multiple phones explicitly; deduplicate by profile before counting.

Driver and passenger audio source should be modeled separately: active driver profile controls UI/navigation; passenger phone may supply music while driver phone handles calls IF firmware supports simultaneous connection/routing. HFP/A2DP routing cannot be promised from an ordinary third-party Android app. Implement a capability abstraction and fall back to launching native XTRONS Bluetooth controls.

Launcher-owned preferences are per-profile; third-party app private data, Google accounts, Spotify/Netflix logins cannot generally be switched by the launcher. Do not promise independent external app accounts per profile.

### 4.3 Themes and templates
- Theme engine separate from widget data and placement.
- Initial Audi-inspired and Mercedes-inspired themes (original artwork, no copied trademarks/assets), plus neutral theme.
- Layout templates: Classic Audi, Mercedes Style, Radio Focus, Navigation Focus, Entertainment, Custom.
- Themes and templates are distinct: themes affect styling; templates initialize editable layouts.

### 4.4 Radio and music
- Curated, editable fixed starting list of Norwegian internet radio stations. Validate station stream URLs and legal usage before shipping; do not invent streams.
- Playback through AndroidX Media3 with media session, background audio, notification/media controls, audio focus, reconnect/buffering/error handling.
- Display station logo, metadata/artist/title when source provides reliable metadata, favorites, last station, auto-resume preference.
- Music hub links installed Spotify/other apps, Bluetooth audio and local media where available. Avoid attempting to scrape protected app internals.

### 4.5 Navigation, calls, apps and video
- Launch installed Google Maps/Waze or configured navigation app; offer shortcuts and preferred app per profile.
- Calls: shortcut into supported native XTRONS dialer/Bluetooth app. Contact and call control integration only after capabilities/permissions verified.
- Apps: installed launchable apps list, search, favorites, category groups, hide/reorder shortcuts per profile, launch Android app details for management.
- Google Play button launches installed Play Store if present; otherwise show helpful unavailable state. Do not assume Play Store is installed or certified.
- Video hub: launcher shortcuts for installed Netflix, NRK TV, TV 2 Play, Max, YouTube and local video player; no embedding of proprietary streaming services. App availability, DRM and compatibility vary.
- Driving safety: restrict video viewing and layout editing when moving. Do not claim reliable vehicle motion detection until speed/parking signal is validated; use conservative behavior if unavailable. Keep essential functions accessible without distracting interactions.

### 4.6 Vehicle information: read-only first
Vehicle Integration is a source-agnostic module with widgets for speed (GPS/OBD), outside temp, engine coolant temp, RPM, battery voltage, fuel level, door status, climate status, and other values only if real data is available. Each reading carries source, timestamp, unit, freshness state and unavailable/error state. Never infer data from unrelated signals. CAN decoder may only expose steering wheel, ignition, reverse and amplifier signals. No CAN writing or HVAC actuation in MVP.

### 4.7 XTRONS USB TPMS
- Initially launch original XTRONS TPMS app from widget/shortcut when installed.
- Desired advanced widgets: compact overall status, standard four pressures, detailed pressures/temperatures/warnings; selectable bar/PSI and C/F; show last update and stale/unavailable state.
- Shared vehicle-level thresholds, not per-driver safety settings. Use car tire placard/manufacturer values for thresholds; no fabricated default pressure.
- Keep manufacturer app responsible for alarms until independent alert reliability is validated.
- Investigate in order: official XTRONS API/broadcast/service, app integration, USB device VID/PID and protocol documentation, Android USB Host access. Avoid reverse engineering as a prerequisite for MVP; respect device/app licenses and USB ownership.
- Sensor pairing, battery status and alarm data only if actually exposed. Add mock provider for development with clearly marked simulated data.

## 5. Proposed architecture
Single Android app with clean modular boundaries; begin with one Gradle app module plus organized packages, split Gradle modules only when complexity warrants.

Suggested packages:
- app: Activity, navigation, DI wiring, lifecycle, launch/home integration
- core/model: Profile, Page, WidgetInstance, WidgetDefinition, Theme, VehicleReading, TpmsReading, capability states
- core/data: Room entities/DAOs/repositories, migrations, DataStore global settings
- feature/home: page renderer, grid engine, editor, dock
- feature/profiles: profile CRUD, startup chooser and resolver
- feature/widgets: registry, first-party widget implementations, third-party host adapter
- feature/radio: station catalog, Media3 player, metadata, favorites
- feature/apps: package discovery, launch intents, favorites
- feature/video: video hub
- feature/vehicle: provider interfaces, mock provider, future CAN/OBD adapters
- feature/tpms: provider interface, XTRONS app shortcut, future USB adapter
- feature/settings: global and profile settings, diagnostics
- ui/theme: tokens, skins, templates

Principles:
- Kotlin coroutines/Flow; ViewModels expose immutable UI state.
- Room for profiles, pages, widget instances, favorites and migrations; DataStore for small global preferences.
- Stable IDs for widgets and pages. Store layout positions/sizes and widget-specific config in versioned schema.
- Separate data provider from widget rendering, so skins and hardware sources can change independently.
- Capability flags and graceful fallbacks for Bluetooth, CAN, USB, Play Store, AppWidgetHost, and HOME selection.
- Permission minimization, no root, no privileged APIs assumed, no background service without legitimate platform-compliant need.
- Android 14 target device, but inspect actual API and current Android/Play requirements before locking minSdk/targetSdk/library versions. Use current stable compatible toolchain at project creation.

## 6. Data model sketch
Profile(id, name, phoneAssociations, themeId, preferredApps, startupPageId, settings)
Page(id, profileId, name, position, gridColumns, gridRows)
WidgetInstance(id, pageId, widgetType, col, row, colSpan, rowSpan, configJson, optionalAppWidgetId)
GlobalSettings(startupMode, discoveryTimeoutSeconds, lastProfileId, safetySettings)
RadioStation(id, name, streamUrl, logoRef, enabled)
RadioFavorite(profileId, stationId, sortOrder)
VehicleReading(key, value, unit, timestamp, source, quality)
TpmsWheelReading(position, pressure, temperature, timestamp, status, source)
Capability(id, availability, reason, lastChecked)

Use normalized Room entities and typed serialization rather than storing the whole model as an opaque blob. Treat secrets and device identifiers carefully; avoid logging personal phone identifiers.

## 7. Development roadmap and acceptance criteria
### Milestone 0 — Environment and baseline
[ ] Install Android Studio on Mac, Android SDK, emulator, JDK as managed by Studio, platform tools.
[ ] Create Kotlin/Compose Android project with Gradle Kotlin DSL, git, .gitignore, README.
[ ] Confirm emulator builds and launches; record Gradle, Kotlin, AGP, Compose BOM and SDK versions.
[ ] Record XTRONS hardware details when available (resolution, density, API level, firmware, app packages).
DONE when clean debug build and emulator launch work.

### Milestone 1 — Home and widget engine (MVP foundation)
[ ] Full-screen landscape home with top status and bottom dock.
[ ] Page navigation and persistence.
[ ] Widget registry, grid placement, resize and collision rules.
[ ] Editor with add/move/remove/save/cancel; safe default layout.
[ ] Built-in clock, app shortcut and sample radio widgets.
[ ] Unit tests for layout bounds, overlap, serialization and migrations.
DONE when restart preserves editable pages and no widgets overlap.

### Milestone 2 — Profiles
[ ] Profile CRUD and guest profile.
[ ] Independent pages, favorites, theme and app shortcuts.
[ ] Three global startup modes exactly as specified.
[ ] Automatic resolver with mocked phone observations and multiple-phone chooser.
[ ] Manual switch and late-arrival handling.
[ ] Unit tests for 0/1/2+ distinct matched profiles, duplicate phone mappings and timeout.
DONE when all profile scenarios work in emulator with simulated discovery.

### Milestone 3 — Themes, templates, apps
[ ] Audi-inspired, Mercedes-inspired and neutral skins.
[ ] Editable starter templates.
[ ] Installed-app discovery, launcher shortcuts, Play Store shortcut/fallback.
[ ] Navigation and video app hubs.
DONE when each profile retains separate layouts and app choices.

### Milestone 4 — Internet radio/media
[ ] Verified Norwegian station catalog with real streams.
[ ] Media3 background playback, audio focus, media controls.
[ ] Favorites, last station, metadata and failure handling.
[ ] Radio widgets in multiple sizes.
DONE when playback survives launcher page changes and gracefully handles network loss.

### Milestone 5 — Native Android widgets and phone integration
[ ] Prototype AppWidgetHost with a known compatible installed widget.
[ ] Manage widget IDs, configuration, resize, cleanup and lifecycle.
[ ] Inspect XTRONS Bluetooth apps, permissions and available intents.
[ ] Phone recognition feasibility test; implement only permitted methods.
[ ] Passenger music vs driver calls capability test; fall back to native controls.
DONE when supported functions are verified on device; unsupported options are disabled/explained.

### Milestone 6 — Vehicle and TPMS
[ ] Source-agnostic vehicle reading interfaces and simulated provider.
[ ] Vehicle widgets with explicit unavailable/stale states.
[ ] Identify CAN decoder and check whether Android-readable data is exposed.
[ ] TPMS manufacturer-app launcher fallback.
[ ] Verify exact XTRONS TPMS kit compatibility before buying/installing.
[ ] After installation, inspect USB identification and supported data interface.
[ ] Only if feasible: real TPMS readings and validated alerts.
DONE when real values are labeled with source/timestamp, and mock values cannot be mistaken for live data.

### Milestone 7 — Real car validation and release hardening
[ ] Test landscape, touch sizing, boot/resume, audio interruptions, airplane/offline mode.
[ ] Verify launcher HOME role/selection and a recovery path to original XTRONS launcher.
[ ] Test startup with 0, 1 and multiple registered phones.
[ ] Test ignition power cycles and whether device truly reboots or resumes.
[ ] Test installed apps, Google Play, video restrictions, widget host, TPMS fallback.
[ ] Check permission prompts, memory usage, crash logs and graceful failures.
[ ] Prepare signed APK and backup/export of launcher configuration (if requested).
DONE only after actual IMHP94TTA testing; emulator success alone is insufficient.

## 8. Open questions and explicit non-goals
OPEN: exact XTRONS Android build, screen resolution/density, Google Play availability, firmware launcher restrictions, CAN decoder manufacturer, installed Bluetooth app packages and API, TPMS compatibility and USB protocol, vehicle parking/speed signal reliability, supported third-party widgets.
OPEN: initial Norwegian station list, desired app package names, skin visuals, localization choices (Norwegian/English), exact layout grid and icon design.
NON-GOALS for MVP: HVAC control, writing CAN messages, replacing physical climate controls, directly controlling proprietary streaming apps, automatically switching third-party accounts, bypassing video safety restrictions, replacing factory safety alarms, guaranteeing arbitrary Bluetooth routing.

## 9. Initial repository documentation
README.md — setup, build, run on emulator/device, troubleshooting, feature status.
PROJECT_SPEC.md — this document.
TASKS.md — milestone checkboxes, current task, blockers, acceptance criteria.
DECISIONS.md — architecture decisions and tradeoffs with dates.
HARDWARE_TESTS.md — XTRONS device data, screenshots, logs and tested capabilities.

## 10. First prompt to give Claude
"Read PROJECT_SPEC.md in full and treat it as the product baseline. I am developing on a Mac in Android Studio. Start ONLY with Milestone 0 and the smallest runnable Milestone 1 shell. First explain exactly how to create/open the project on macOS, then provide the complete files or make the changes directly if you have workspace access. Use stable compatible Android/Kotlin/Compose versions and verify the build. Create TASKS.md, DECISIONS.md and README.md. Do not implement Bluetooth, CAN or TPMS yet. At the end, tell me precisely what to run next and what output to send you." 
