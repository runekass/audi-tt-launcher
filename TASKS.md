# Tasks

Acceptance criteria are in [PROJECT_SPEC.md](PROJECT_SPEC.md), section 7.

**Current:** Milestone 1, saved layouts and multiple pages done.
**Next:** widget editor (add, move, resize, remove, save, cancel), including a parked/editing lock.
**Blocked on hardware:** screen size, Android version and home app selection, see [HARDWARE_TESTS.md](HARDWARE_TESTS.md).

## Milestone 0: environment and baseline
- [x] Android Studio, SDK, emulator, JDK
- [x] Kotlin/Compose project, Gradle Kotlin DSL, git, .gitignore, README
- [x] Emulator builds and launches; versions recorded in DECISIONS.md
- [ ] XTRONS hardware details recorded

## Milestone 1: home and widget engine
- [x] Full-screen landscape home with top status and bottom dock
- [x] Page navigation and persistence
- [ ] Widget registry, grid placement, resize and collision rules (placement and collision done)
- [ ] Editor with add/move/remove/save/cancel; safe default layout (default layout done)
- [ ] Built-in clock, app shortcut and sample radio widgets (clock done; shortcut is a placeholder)
- [ ] Unit tests for bounds, overlap, serialization and migrations (bounds, overlap and
      saving/loading done; the first migration test comes with database version 2)

## Milestones 2-7
Not started. One check is brought forward from Milestone 7: whether the XTRONS firmware
allows a third-party home app.
