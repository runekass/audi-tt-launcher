# TT Launcher

Landscape Android home screen for an XTRONS IMHP94TTA head unit in a 2008 Audi TT (8J).
The product baseline is [PROJECT_SPEC.md](PROJECT_SPEC.md). Progress is in [TASKS.md](TASKS.md).

**The first version runs on the head unit; most detailed checks remain. Not release-ready.**

## Open the project
1. Start Android Studio and choose **Open**.
2. Select this folder (the one containing `settings.gradle.kts`) and wait for Gradle sync.
3. Choose the `TT_Headunit_API_34` emulator and press **Run**.

## Command line
```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :app:assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:lintDebug              # static checks
./gradlew :app:connectedDebugAndroidTest   # needs a running emulator or device
```
The device tests erase saved pages and uninstall the app. With several emulators running, choose one
by putting `ANDROID_SERIAL=emulator-5580` (or its number from `adb devices`) before the command. Do not run them on the head unit while
TT Launcher is its home app.

Start the emulator without Android Studio:
```sh
~/Library/Android/sdk/emulator/emulator -avd TT_Headunit_API_34
```

## Install on a device
```sh
~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Open **TT Launcher** from the app list first. Follow [HARDWARE_TESTS.md](HARDWARE_TESTS.md)
before making it the home app; it includes the way back to the original launcher.

## Feature status
| Feature | Status |
|---|---|
| Full-screen landscape home, status bar with Home and the driver's profile, dock (Apps, Navigation, Media, Phone, Settings) | Working; Phone not yet |
| Several home pages: swipe, add, rename, reorder, delete | Working, saved on the device |
| 4x4 widget grid with bounds and overlap rules | Working |
| Clock widget | Working |
| App shortcut widget: choose any installed app and open it | Working |
| Internet radio: 12 Norwegian stations, widget, station list, favourites per profile | Working on the emulator; not yet tried in the car |
| Radio screen modelled on MBUX, station logos, programme and song (NRK's guide for NRK channels) | Working on the emulator; not yet tried in the car |
| NRK podcasts on the radio screen: 14 starter shows, search and NRK's categories while parked, months and seasons, followed per profile, episodes resume where they stopped | Working on the emulator; not yet tried in the car |
| Selectable as home app | Working on the emulator; not confirmed on the head unit |
| Widget editor: add, move, resize, remove, undo, save, cancel | Working; asks whether you are parked |
| Profiles with their own pages; startup modes Always ask and Last active | Working |
| Pairing a phone and linking paired phones to a profile (phone and music) | Built; not yet tried on the XTRONS |
| Automatic startup by connected phone | SIMULATED phones on the emulator only |
| Themes per profile: Neutral, Sport, Elegance | Working |
| Starter layouts for new and existing pages | Working |
| Apps screen: all apps, navigation, video, Play Store | Working; video asks whether you are parked |
| Map widget: Google map that follows the car, with traffic while online; a tap shows its buttons | Built; needs your own Google Maps key |
| Speed limit widget: the limit of the road from NVDB, guidance only, with school zones and other variable limits and limits that differ by direction | Working on the emulator with test positions; not yet tried in the car |
| Over-limit warning: red sign, speed and a soft chime; mute on the widget; sound, the margin (same km/h or % for all, or per sign) and the delay in Settings > Speed warning | Built; not yet tried at speed |
| Alert centre: one banner over the home screen, one sound at a time by priority, chime or speech in Norwegian or English, a mute for the trip, an hour or until turned on; Settings > Alerts per type, and test alerts while parked. Road alerts themselves come later | Working on the emulator; not yet tried in the car |
| Navigation: the dock's Navigation button searches for a place with Google's place search (parked; Android's address lookup when Google cannot be used) or picks a recent one, and destination buttons start a route with one tap; turn-by-turn guidance in the map widget (Google's Navigation SDK, 1,000 free routes a month, counted on the unit, Google Maps after that); the dock button reads End route while guiding; a map button hands the route to the Google Maps app | Working on the emulator with a simulated drive; not yet tried in the car |
| Road position: the car's road and place along it from NVDB's road network, kept going behind Google Maps by a quiet foreground service; tunnel mode moves the car on along the road without GPS; the speed sign and its chime now work behind other apps too; Settings > Trips records drives on the unit for testing | Working on the emulator; tunnel mode unit tested only; not yet tried in the car |
| DAB, Bluetooth music, Spotify as sources; phone, vehicle, TPMS | Not started |

## Google Maps key for the map widget
The key is yours and stays out of git. Put it in `local.properties` (already ignored by git):
```
MAPS_API_KEY=your-key-here
```
Then build again. Without it the map widget says that a key is needed. Never commit the key or paste it into chats or issues.

The key must allow **Maps SDK for Android**, **Navigation SDK** and **Places API (New)** only, restricted
to Android apps with the package `no.kasseth.ttlauncher` and the SHA-1 of the Mac's debug key
(`~/.android/debug.keystore`; keep a copy of it, or the map and the place search stop working on a new
Mac). Set a daily quota of 32 for the Navigation SDK in the Cloud console, as a backstop to the launcher's
own count.

The place search calls Places API (New) over plain HTTPS. It sends the key in the `X-Goog-Api-Key` header
(never in the address), with `X-Android-Package` and `X-Android-Cert` read from the installed app, so the
Android restriction still applies. The launcher counts at most 9,000 suggestion requests and 9,000 place
details a month (Google gives 10,000 of each free), then searches with Android's address lookup.

The place search uses Google Maps content, under the
[Google Maps Platform Terms of Service](https://cloud.google.com/maps-platform/terms) and, for customers in
the EEA, the [EEA terms](https://cloud.google.com/terms/maps-platform/eea). Google's
[privacy policy](https://policies.google.com/privacy) applies to what is sent to Google.

## Speed limits
The speed limit widget uses NVDB from Statens vegvesen. It needs no key or account. Contains data under
the Norwegian licence for public data (NLOD), made available by Statens vegvesen. The signs by the road
always come first. A bolt at the top left is green when the limit is known for this road, yellow while
the last known limit stays and the current one is being found, and red with no GPS position or no way
to fetch limits. Only a limit known for the road warns.
The car's GPS speed shows under the sign.
School zones and other variable limits (NVDB type 721) are used when their schedule holds; a limit that
holds one way only is used once the car is moving and its heading is known.

## Road alerts
Speed cameras, speed bumps, level crossings, pedestrian crossings, toll stations and wildlife danger come
from NVDB too, by tile like the limits, and are saved on the unit. They show in the alert banner and sound
as set in Settings > Alerts, only for objects on the car's own road and in its direction.

On an average speed check the banner shows the distance left, the average so far and the speed that
brings the average down to the limit (never over it), or "Slow down". An average marked ≈ was partly
estimated, as in a tunnel.

About 15 s before the limit on the road ahead changes, the banner shows "New speed limit" with the new
limit and the distance. It chimes only when the limit drops and the car is over the new one.

## Troubleshooting
- **Map widget stays blank or beige:** the key is wrong, Maps SDK for Android is not enabled for it, or
  its Android restriction does not match this app. See the key's page in Google Cloud.
- **`JAVA_HOME` not set / no Java:** run the `export` line above.
- **SDK location not found:** open the project once in Android Studio; it writes `local.properties`.
- **Home always returns to the original launcher:** open Settings > Apps > Default apps > Home app.
