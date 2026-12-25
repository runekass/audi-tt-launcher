# TT Launcher: how to work here

An Android car launcher in Kotlin and Compose for Rune's XTRONS head unit. Private, one user.
Read before starting: [TASKS.md](TASKS.md) for what is done and next, and the entries in
[DECISIONS.md](DECISIONS.md) for the area being changed. The product rules are in
[PROJECT_SPEC.md](PROJECT_SPEC.md), sections 1 to 4.

## Two Claudes share this repository
- **Claude Code on Rune's Mac** builds the features, runs the full build and the emulator, and looks into
  problems on the head unit.
- **Claude in the chat app** plans, looks things up, reviews pull requests and makes small fixes. It cannot
  build the app; it relies on the GitHub check.

Neither sees the other's conversations. What the other must know goes in TASKS.md, DECISIONS.md or the pull
request.

## Branches and pull requests
1. Start from the newest `main`: `git switch main && git pull --ff-only`. Look at the open pull requests
   (`gh pr list`), so two branches do not change the same code.
2. Work on a branch: `feature/…`, `fix/…` or `docs/…`. Never commit or push to `main`.
3. One phase or one fix per pull request. Say in it what changed, what was tested, and what was not.
4. Do not push to a branch the other Claude is working on, unless Rune asks. Never force-push a shared branch.
5. Rune merges. Do not merge without his word.

## One phase at a time
Propose a plan for the phase and wait for Rune's approval before building it. Ask before adding a dependency.
Never guess API fields or ids: check the documentation or a real answer.

## Before a pull request
```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:testDebugUnitTest :app:assembleDebug
```
- Logic goes in plain Kotlin without Android classes, with unit tests. A bug fix comes with a test that
  failed before it.
- Do not run `connectedDebugAndroidTest` on the head unit: it erases the saved pages and uninstalls the app.
- Update TASKS.md, and DECISIONS.md when a choice was made or changed. Add what only the car can show to
  [HARDWARE_TESTS.md](HARDWARE_TESTS.md). Never write that something works in the car before Rune has
  confirmed it.

## Always
- Keys, passwords and `MET_CONTACT` only in `local.properties`. Never commit, log or paste them, nor
  recorded trips, phone names or Bluetooth addresses.
- The launcher never crashes or hangs because the network, GPS or an API is missing.
- Show nothing rather than wrong data, and mark what is old or estimated.
- While driving: large touch targets, little text, no dialogs that must be answered.
- Every alert goes through the alert centre (`feature/alerts`). No feature plays its own sound.
- Only read from the car. Never write to it.
