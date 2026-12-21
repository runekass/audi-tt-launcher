# Decisions

## 2026-12-21: toolchain
| Component | Version |
|---|---|
| Gradle | 9.6.0 |
| Android Gradle Plugin | 9.5.3 |
| Kotlin and Compose compiler | 2.4.21 |
| Compose BOM | 2026.12.00 |
| compileSdk / targetSdk / minSdk | 37.2 / 37 / 29 |
| JDK | 25 (bundled with Android Studio) |

- compileSdk is 37.2 because the current Compose release requires at least 37.1.
- Kotlin 2.4.21 was chosen over the brand-new 2.5.0 as the more settled release.
- minSdk 29 leaves room in case the head unit runs an older Android than advertised.
  Revisit once the real API level is known.

## 2026-12-21: app ID `no.kasseth.ttlauncher`
Replaces the template's `com.example.audittlauncher`. Changing it later would mean a new
install and lost settings.

## 2026-12-21: one Gradle module, organised by package
As the spec suggests. Split only when size justifies it.

## 2026-12-21: invalid layouts cannot be created
`PageLayout` rejects overlapping, out-of-bounds and duplicate widgets when constructed, so the
editor and saved layouts share the same rules. Code loading saved data must handle rejection.

## 2026-12-21: offered as home app, never forced
The app declares the HOME role but does not ask to become default. The dock opens Android's
own home app chooser, so the original XTRONS launcher stays installed and selectable.

## 2026-12-21: no editing or video while driving is not enforced yet
There is nothing to restrict in this version. An editing lock is needed with the editor.

## Open: waiting time in Automatic profile mode
One known phone does not prove that a second is not about to connect, so a strict reading waits
for the whole timeout on every start. Proposal: show the last active profile while waiting, then
apply the result. To be decided before Milestone 2.

## 2026-12-21: reference emulator `TT_Headunit_API_34`
Android 14, 1024x600 at 160 dpi, landscape. The size is an assumption until the head unit is
measured. The shell was also checked at 1280x720.
