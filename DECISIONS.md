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
| Media3 (added 2026-12-22) | 1.11.2 |
| Coil (added 2026-12-22) | 3.7.0 |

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

## 2026-12-21: pages and widgets stored with Room 2.8.5
Room 2.8 (with KSP 2.3.16) was chosen over the newer Room 3 as the more established line. The schema
is exported to `app/schemas` and committed, so migrations can be tested from version 1 onwards.

## 2026-12-21: bad saved data must not crash the home screen
A crashing home app would crash again on every start. Unknown or misplaced widgets are left out but
kept in the database until that page is next edited and saved. If the database cannot be read, the default page is shown with a notice and
page changes are disabled; nothing is erased.

## 2026-12-21: always start on the first page
The device's Home button and the dock's Home both return to the first page. The last page is not
remembered after a full restart. A startup page per profile comes in Milestone 2.

## 2026-12-21: editing asks "I am parked" every time
There is no verified parked signal yet, so widget editing and page management each require a
confirmation when opened. This is a reminder, not a detection: it cannot tell whether the car moves.
Replace or supplement it if Milestone 6 finds a reliable signal.

## 2026-12-21: widget editor behaviour
- Changes stay in memory until Save. Cancel and Back ask before discarding them.
- The device's Home button leaves the editor at once and discards unsaved changes.
- A drop on another widget is refused and the widget returns; nothing else is pushed aside.
- Saving replaces all of that page's stored widgets, including any skipped as unreadable.

## 2026-12-21: widget settings stored as JSON, database version 2
Each widget has one optional settings column holding typed JSON (kotlinx.serialization), so new
widget types do not each need new columns. A unit test pins the stored format. The upgrade from
version 1 keeps all pages and turns the placeholder shortcut into the real one.

## 2026-12-21: app shortcuts
- Apps are found through a manifest query for launchable apps; no permission is needed.
- The app's name is stored with the shortcut, so a missing app is still recognisable.
- If an update renames an app's start screen, the shortcut opens the same app's current one.

## 2026-12-21: Automatic shows the last used profile while waiting
Chosen by Rune. The wait lasts the whole timeout (10 s by default) unless more phones cannot change
the outcome: two profiles already match, or no other profile has a phone linked.
- Opening the editor, Pages or Profiles during the wait ends it; matches then become an offer.
- Falling back to Guest is not remembered as the last used profile.
- Without phone detection (release builds for now), Automatic is disabled and acts as Last active.

## 2026-12-21: profiles, database version 3
- Existing pages move to a first profile, "Driver". Guest always exists and cannot be renamed or deleted.
- Copying a profile copies its pages, not its phones.
- A phone may belong to several profiles; the launcher then asks.
- Startup mode, waiting time and last profile are stored with DataStore 1.3.0.

## 2026-12-21: Phone and Music buttons for every phone, database version 4
Modelled on Mercedes MBUX, at Rune's request: two buttons per phone, so one can take calls while another plays
music. There is no separate link step. A phone belongs to a profile while either button is on. The choice is
saved but not applied: ordinary Android apps normally cannot control this. If Milestone 5 confirms that,
show the choice and open the XTRONS Bluetooth screen instead.

## 2026-12-21: simulated phones in debug builds only
They stand in until Milestone 5 shows what the head unit allows, and are labelled SIMULATED wherever
they appear. Phone identifiers must never be logged. Before real ones are stored, decide whether
Android backup should include them.

## 2026-12-21: themes, database version 5
- Neutral, Sport (Audi-inspired) and Elegance (Mercedes-inspired). No logos, trademarks or copied artwork.
- A theme sets colours, corners, background and lettering only. It never changes widgets or layout.
- Each profile, Guest included, has its own theme. Copying a profile copies it.
- Unit tests require strong contrast on every background, because the screen is read in daylight.
  Real daylight readability still has to be checked in the car.
- The startup chooser uses the neutral theme until a profile is active.

## 2026-12-21: starter layouts
- Classic (Audi-inspired), Wide (Mercedes-inspired), Radio, Navigation, Entertainment and Empty (the spec's "Custom").
- Offered when adding a page, and in the editor, where applying one can be undone and nothing is stored until Save.
- A layout is copied into the page. Changing a layout in a later version never alters saved pages.
- Shortcuts are filled with suggested apps only if installed (Google Maps, Waze, NRK Radio, Spotify,
  YouTube Music). In the editor, apps already on the page take the shortcuts left over.
- No video apps are suggested until the video hub has its driving restrictions.
- The radio in them was a labelled sample until 2026-12-22, when it became the real internet radio.

## 2026-12-21: Apps screen with Navigation and Video, database version 6
- Apps are sorted by a short list of well-known apps, then by the category an app declares. Each profile can
  add or remove apps, and copying a profile copies those choices.
- Without Google Play, the Play Store button explains how to install apps instead.
- Home app moved from the dock to Settings, to make room for Apps.

## 2026-12-21: video asks "I am parked" every time
Agreed with Rune. Applies to video apps opened from the Apps screen, on every tab. It is a reminder and cannot
stop video while driving. App shortcuts on home pages open directly, without the question.
Replace it if Milestone 6 finds a reliable parked signal. The unit's own video restriction must stay on.

## 2026-12-21: map widget with Google's Maps SDK
Chosen by Rune over OpenStreetMap and over relying on Google Maps' floating window. The Google Maps app itself
cannot be shown inside the launcher: Android allows that only for apps that opt in, and it does not.
- Google's terms allow the Maps SDK for Android in a car if its safety requirements are followed. So the map
  cannot be touched and labels the position as uncertain when it is over 50 m inaccurate or over 10 s old.
  A tap opens Google Maps, which handles directions. (Traffic: see 2026-12-23.)
- The key is the owner's, stored only in `local.properties`. Without it, or without Google Play services,
  the widget explains what is missing.
- Location permission is asked for when a map is added in the editor or with a layout, which happens parked.
- The map asks for Google's dark style in every theme. Older Google Play services ignore it, so the map is
  light on the emulator; a custom style is a task.
- Java 17 bytecode, because the map library requires it.
- 2026-12-22: the app declares the optional `org.apache.http.legacy` library and asks for Google's newer
  map renderer. Older Play services draw maps with the old renderer, which crashed the launcher without
  that library. The test with a fake key missed it, because no map was drawn.
- 2026-12-22: called **Live map** in the editor, since "Map" was mixed up with an app shortcut to Maps.

## 2026-12-25: the map widget's buttons and position (first drive with the XTRONS)
- A tap on the map shows its round buttons instead of opening Google Maps (Rune). They hide again 8 s
  after the last tap on the map or a button, but not while the kinds of map are open. This replaces
  "A tap opens Google Maps" (2026-12-21). Google Maps is still opened from the top button during a route
  and from Navigation apps. A long press still opens the editor, and page swipes still pass through.
- The map follows the road tracker's position instead of listening to each provider itself. It took the
  newest position from any of fused, GPS and network, at the default quality, and in the car it jumped
  every 10 to 15 s before it centred again (Rune). The tracker keeps the better position: a clearly less
  accurate one only once the better one is 2 s old (`replacesFix`, now shared and tested), and asks for
  high accuracy. One position for the whole app also means the map, the speed sign and the alerts agree.
- A network position is never taken within 10 s of a good GPS one, nor during a tunnel estimate, however
  accurate it claims to be; the GPS replaces it at once (`FixFilter`, review of PR #6). Before, one within
  10 m of the GPS's accuracy, or after a 2 s pause, was. The fused provider does not say what it used:
  without a speed it is taken as a network position, which is an assumption to check in a recorded trip.

## 2026-12-22: destination buttons hand directions to Google Maps
Directions inside the launcher would need Google's Navigation SDK, which requires a contract with Google, or
a billed route service. A button instead opens Google Maps' own driving directions (`google.navigation:`),
which costs nothing and keeps one navigation app. Without Google Maps, any map app is asked to show the
address. Addresses are set in the editor, so only while parked, and stay on the unit.
- Google Maps needs its own location permission and a reachable start position, or it offers only
  Preview. The launcher cannot grant that, so it is a hardware test.
- Google Maps' floating window during directions is the way to see directions over the launcher. It
  worked on the emulator; the XTRONS is not yet tested.

## 2026-12-22: internet radio stations
Twelve stations, chosen with Rune: NRK P1 Trøndelag, P2, P3, mP3, Nyheter, Klassisk and Jazz, P4, P5 Hits,
NRJ, Radio Norge and Radio Rock. All AAC, all HTTPS.
- NRK's addresses come from NRK's own list at lyd.nrk.no. NRK allows its streams for private listening;
  a public or shared service would need NRK's approval. This launcher is for Rune's own car.
- The others come from a community list (github.com/nilz76/norske-radiokanaler) and point to the
  broadcasters' own servers (P4-gruppen, Bauer). The same question about public use would apply.
- Each address answered with audio on 2026-12-22. That list calls the NRJ stream "P12 Hitmix", while
  DAB in another car still showed NRJ Norge, so the name is to be checked by listening.
- P1 is the Trøndelag edition. Other districts can be added if wanted.
- The list lives in `StationCatalog.kt`. Station ids are stored with favourites and must not change;
  a unit test pins them. Only these stations can be played, also by other apps through the media session.

## 2026-12-22: radio playback with Media3 1.11.2
- `RadioService` (a `MediaSessionService`) plays, so the radio carries on behind other apps and is
  reachable from the notification, steering wheel buttons and other media controls.
- Pause stops the stream, and Play connects again. Resuming a paused live stream would play old audio.
- After a network failure it tries again after 1, 2, 5, 10, 20 and then every 30 seconds, for as long as
  the user has not pressed Stop. After a call or other interruption of more than 5 seconds it reconnects,
  so it does not resume where it left off.
- Audio focus is handled by Media3: lower volume for navigation prompts, pause for calls, provided those
  apps ask for focus. Whether the XTRONS phone app does is a hardware test.
- Next and Previous step through the profile's favourites when a favourite is playing, otherwise through all
  stations, and wrap around. Next on a silent radio starts playing.
- The radio never starts by itself. Auto-resume after ignition on is a later choice.

## 2026-12-22: radio favourites and last station, database version 7
- Per profile, Guest included. Copying a profile copies them; deleting it deletes them.
- The last station is whatever was last playing in that profile, also when changed with the steering wheel.
- The upgrade turns the sample radio widget into the real one and keeps everything else.

## 2026-12-22: what is on, from the stream and from NRK
- The stream items carry no title. Media3 lets a title set on the item hide the one the station sends,
  which is why no station's own text showed at first.
- The station's text is split: NRK sends "Programme: item", the others "Artist - Song" or a programme name.
- For NRK channels the launcher also asks `psapi.nrk.no/channels/<channel>/liveelements/now` every 30
  seconds while one plays, and prefers its answer: programme, song, artists and a picture. The service is
  undocumented and may change; the stream's text is then shown. Only the channel name is sent. It is not
  asked while stopped or for other stations.

## 2026-12-22: station logos, bundled and online
- Each station's logo is loaded from the broadcaster's site and cached. If that fails, a copy bundled in
  `assets/logos` is shown; without either, the name.
- The copies are the broadcasters' trademarks, bundled for Rune's own car only. **Remove them, or get
  permission, before the app is published or shared.**
- Sources (2026-12-22): NRK's channel logos at static.nrk.no (P1 Trøndelag uses P1's), Bauer's brand pages
  for NRJ, Radio Norge and Radio Rock, and p4.no's site icon for P4. That icon is P4-gruppen's general
  mark rather than a P4 logo. No online logo was found for P5 Hits; it uses a bundled copy Rune supplied.
- NRK's online file named for P3 showed "P13", a channel NRK closed in 2025. P3 therefore uses only a
  bundled copy of its logo, which Rune supplied on 2026-12-22.
- NRK's logos are the light variant, with white text, made for the dark themes.
- Images are loaded with Coil 3.7.0 (with its OkHttp and SVG parts), which also caches them on disk.

## 2026-12-22: radio screen modelled on MBUX
- Laid out like the MBUX radio in the owner's photo IMG_1821 (kept outside the repository, because it shows
  other people's names): a Home tab in the top left corner, sources at the top, Previous and Next on the
  left, a carousel of logos with what is on above it, a bar of numbered favourites, and a tool bar.
- Sources has only Internet radio until DAB, Bluetooth and Spotify are added.
- The carousel is a curved row of logos on a lit floor with faint reflections, the playing one large and
  lit, about nine in view, sliding when the station changes. What is on is text only, above its right
  side, where the logos are dimmed most (Rune, 2026-12-22).
- The carousel always runs through every station, in catalog order (Rune, 2026-12-22). The arrows beside
  it play the neighbour it shows. The widget, notification and steering wheel buttons follow the star on
  the home widget (see below).
- Favourites and the tool bar are framed bars divided by thin lines, like MBUX's: favourites as number and
  name only, the tool bar as icons (Play or Stop, Settings). There is no All stations button (Rune,
  2026-12-22).
- A long press on the station in the middle adds it to the favourites, or removes it if it is one; a short
  message says which. Settings lists the favourites, each with Up, Down and Remove buttons. Buttons rather
  than dragging, which is hard to hit in a moving car.
- The carousel can be swiped. It follows the finger and, when let go, settles on the nearest station and
  plays it, so a swipe past several stations does not start each of them.
- The home widget is the short version: logo, station, one line of what is on, and the three buttons.
  A tap elsewhere on it opens the radio screen.

## 2026-12-22: a star chooses what Next and Previous step through
- A star at the top right of the radio widget (Rune, 2026-12-22). Filled: Next and Previous step through
  the favourites only, in their order. Outlined: they step through every station. This replaces the old
  rule of stepping through the favourites whenever a favourite was playing.
- From a station that is not a favourite, Next goes to the first favourite and Previous to the last.
- With no favourites, a filled star steps through every station.
- The choice is saved per profile, like the favourites (database version 8; existing profiles start with
  the star outlined) and is copied with the profile.
- The player's list is changed to match whenever the star, the favourites or the station change, without
  interrupting the sound, so the steering wheel and the notification step the same way as the widget.
- The radio screen's carousel and its arrows still go through every station.

## 2026-12-22: home screen styled like the radio screen
- The home screen keeps its layout (status line, pages of widgets, six buttons at the bottom), but looks
  like the radio screen, at Rune's request: the six buttons are one framed bar divided by thin lines, each
  an icon with its name, and the page name is shown like the chosen source, in the accent colour with a
  short line under it.
- The bars are shared (`ui/theme/Bars.kt`), so the home screen and the radio screen look the same.
- Each skin sets the frame of the bars with `Skin.barBorder`, along with the colours, corners and font it
  already set: Neutral a 2 dp salmon line, Sport a thin red line like Audi's instrument trim, Elegance a
  soft ice-blue line.
- The names stay beside the icons, so the buttons are clear at a glance.

## 2026-12-22: NRK podcasts as the radio screen's second source
- Podcasts is a tab beside Internet radio on the radio screen, with the same bars: the episode loaded on
  the left with its picture and how far it has got, the chosen show's 30 newest episodes on the right,
  the shows in a bar below like the favourites, and Back 15 s, Play or Pause, Forward 30 s and Settings.
- Shows, episodes and audio come from NRK's programme service (`psapi.nrk.no`), the one NRK's own radio
  pages and app use. It is not documented, so it may change without notice. Nothing about the user is
  sent: no account, no listening history. NRK's terms for private use apply.
- 14 starter shows, each checked on 2026-12-22 to give playable episodes (`PodcastCatalog`). A profile
  follows any of them in Podcast settings; while it follows none, every show is listed.
- Search NRK (Rune, 2026-12-22), in Podcast settings, asks "I am parked" first, since it means typing.
  It uses NRK's own search (`/radio/search/search`) and lists only podcasts: seasons of a podcast are
  in the podcast already, and radio programmes are played another way by NRK. Only the words typed are
  sent. A show found can be opened without following it, or followed with its star.
- Long-running shows (Rune, 2026-12-22, about Heia Fotball's 688 episodes back to 2014): the list ends
  with Older episodes, which adds NRK's next 30 each time, until the oldest. Search NRK also lists
  single episodes, so adding words to a show's name finds one ("heia fotball solskjær"); a press plays
  it and lists its show. Dates older than a year show the year.
- Months and seasons (Rune, 2026-12-22): a button above the episodes says what is listed (Newest
  episodes, or a month or season) and opens NRK's grouping from the show's `_links.seasons`. Shows NRK
  groups by month offer the years first, then that year's months, four large buttons to a row; shows
  with named seasons list them two to a row. A season's episodes come from `/seasons/{name}/episodes`,
  30 at a time like the rest. Choosing another show goes back to its newest. Each show's seasons are
  fetched once while the app runs.
- Search episodes (Rune, 2026-12-22): a search button in the Podcasts tool bar searches the show listed,
  after "I am parked". NRK has no search inside one show, so the show's name and the words are sent to
  its search and only that show's episodes are kept, followed by any episodes already listed whose titles
  hold the words.
- Browse NRK (Rune, 2026-12-22): NRK's categories from radio.nrk.no (`/radio/pages`), then the rows of
  the one chosen (`/radio/pages/{id}`), then the row's items, behind "I am parked" like search: no
  typing, but long lists to read. Only podcasts and podcast episodes are kept; live channels and radio
  programmes are left out, as NRK plays them another way. NRK's untitled picture rows ("HERO") are joined
  into one Featured row at the top. A category's rows are fetched each time it is opened, since NRK's
  editors change them from day to day; the list of categories once while the app runs.
- Followed shows keep NRK's title (database version 10), so shows found by searching are listed without
  asking NRK again. Shows followed in version 9 take the starter list's title.
- Followed shows are saved per profile and copied with it (database versions 9 and 10). How far each episode
  has been heard is shared by all profiles: it describes the episode, and the car usually has one
  listener at a time. The newest 500 are kept.
- The place is saved every 10 seconds while playing and at once on pause. An episode starts again
  5 seconds before where it stopped, so the last sentence is heard again; one heard to within 30 seconds
  of the end counts as heard and starts from the beginning.
- One player for both, so the notification, the steering wheel and audio focus work the same. With an
  episode loaded, Pause really pauses, the episode stops at its end instead of repeating, and the
  steering wheel's Next and Previous skip 30 seconds forward and 15 seconds back. Skipping rather than
  changing episode means a press on the steering wheel never loses the place. The home widget shows the
  episode and its buttons do the same; its star is hidden.
- The radio tab's own Play starts a station even while an episode is loaded, replacing it.
- Only audio files on NRK's own server over https (`podkast.nrk.no`) are accepted by the player; other
  apps can still only start the built-in stations, or such NRK episodes.
- Not done yet: downloading episodes over Wi-Fi for listening without coverage.

## Open: what counts as a startup
A startup is currently each time the launcher itself starts. If the head unit sleeps rather than
restarts when the ignition is off, the launcher may keep running and not ask or look for phones again.
Needs the ignition test in HARDWARE_TESTS.md.

## 2026-12-21: reference emulator `TT_Headunit_API_34`
Android 14, 1024x600 at 160 dpi, landscape. The size is an assumption until the head unit is
measured. The shell was also checked at 1280x720.

## 2026-12-23: the dock fits any screen density
On the XTRONS the dock's "Settings" was cut off, so the head unit has fewer dp across than the
emulator (a higher density or a larger font). The dock now measures its labels: if every name fits
beside its icon at the normal size, they stay side by side; otherwise all six go under their icons in
a smaller size, so the parts stay alike. A label that still does not fit shrinks rather than being
cut. Checked on the emulator at 160, 213, 240 and 280 dpi.

## 2026-12-23: the radio widget at higher densities
The same denser screen showed the home screen's radio widget with only its play button. The widget now
has a middle layout, the name beside the star above all three buttons, for tiles too low for the large
layout and too narrow for one row. Narrow tiles have less padding, and the buttons may go down to 44 dp:
a tile is that small only on a denser screen, where 44 dp is still more pixels than 56 dp at 160 dpi.
Checked on the emulator at 160, 180, 200 and 213 dpi; at 240 dpi the default tile still has only play.
Settings shows the screen's size, density and text size, since the XTRONS has no shell.

## 2026-12-23: Home at the top left, and a dock for driving
From Rune, with a picture of the buttons he wanted. Every screen has a Home button at the top left;
on the home screen it goes to the first page, and the driver's name beside it opens a profile page
(theme, how many phones, Switch driver, Manage profiles). The buttons slant into each other with a
line in the theme's accent colour along the bottom, after the picture.

The dock holds what is used while driving: Apps, Navigation (the Apps screen's Navigation tab, so the
driver's own choice of navigation apps), Media (the radio and podcast screen; named for the sources
still to come), Phone (dimmed until calls work in Milestone 5) and Settings. Edit, Pages and Profiles
moved into Settings, as they are only for when parked. Apps and Settings lost their Close buttons,
since Home does the same.
Later the same day, closer to the picture: the name button is lower than Home and starts behind it,
with no gap, and the page's name is no longer shown beside them (the page count still is).
The bars of buttons (the dock, and the bars on the radio and podcast screens) have the same glow as
the top buttons instead of a full frame in the skin's bar border colour (Rune, 2026-12-23).

## 2026-12-23: one button style everywhere, and a living background
Every tappable tile (Settings buttons, app tiles, profile cards, the radio's skip buttons, the radio
widget's buttons) has the same accent glow as the bars and the top buttons, so the style is the same
on every screen. Tiles that only show something (widgets, the station carousel) keep the plain tile.
The screen is no longer flat black: the skin's colours from top to bottom, a faint light from the top
left, and a soft glow in the accent colour rising from the bottom. Kept faint for readability and night
driving; to be judged on the XTRONS in daylight and at night.

Long lists were too busy with a glow on every row (Rune). Rows of a list (episodes, shows, favourite
stations) are now plain on the background with a thin line under each, like the lists in MBUX; grids
of choices (years, months, seasons, categories, rows of a category) are plain tiles without the glow.
The glow stays on buttons and bars that do something: Home, the dock, tool bars, Settings.

## 2026-12-23: traffic on the map widget
Read again, Google's terms (Maps Service Terms 11.1, Safety Requirements of June 2025) do not forbid traffic
in a car. They forbid showing possibly stale traffic as if it were live (Safety Requirements 2.2) and ask for
glanceable information (1.1). So the map shows Google's traffic layer while a network reaches the internet
(Android's validated network), and turns it off with "No traffic: offline" when not. Tiles Google cached
while online may still lag by minutes; the SDK says nothing about their age. No setting for now: on by
default, a toggle if Rune finds it distracting. ACCESS_NETWORK_STATE is new, granted on install.

## 2026-12-23: speed limit sign from NVDB
Guidance only; the signs by the road come first. A wrong number is worse than none, so the sign shows no
number, only a faint ring and the reason, whenever it is not sure.
- Source: NVDB's read API v4, object type 105 (Fartsgrense), motor traffic only (`trafikantgruppe=K`), NLOD,
  no key. Requests name the client "TTLauncher" (NVDB asks for X-Client) and send nothing about the user.
- Matching on the unit, not with NVDB's position service (it answered 503 when tried). Limits come by tiles of
  0.02° x 0.04° (about 2 km), so NVDB learns only which tile the car is in, never the position. The next tile
  is fetched when the car is within 400 m of it. A central Oslo tile is one or two pages of about 140 KB.
- Tiles are kept in memory and in the app's cache: fetched again after 7 days, used for up to 30 days when
  offline, so tunnels and places without coverage keep their limits. Failed tiles wait 30 s before a retry.
- The car is on the nearest road with a limit within its position accuracy (20 to 50 m). When moving faster
  than 3 m/s with a trusted GPS bearing, roads more than 40° off the heading are left out. Another road with a
  different limit within 8 m of the nearest gives "Unsure which road": at a junction while standing still,
  or a ramp beside a motorway.
- No number when the position is off, old or inaccurate (the same rules as the map), while loading, offline
  without a saved tile, or where NVDB knows no limit.
- Checked on the emulator with test positions: 70 on Ring 3 at Ullevaal, 40 on Sognsveien, unsure at the
  junction of Sognsveien and a 30 road, no number after the position went stale. The emulator cannot fake a
  heading, so the heading rule is covered by unit tests only.
- Found on the way: positions were asked for only after 5 m of movement, so a car standing still went
  "uncertain" after 10 s, on the map too. Now every second, moving or not.
- Not yet: variable limits (type 721) and limits that differ by direction.

## 2026-12-23: over-limit warning, no pop-ups
- Speed from GPS (`Location.speed`), only when the position is good and the GPS trusts the speed to about
  7 km/h. GPS speed is the real speed; the car's speedometer reads a little high.
- Over when above the limit plus 3 km/h or 5 %, whichever is more (33 at 30, 84 at 80, 116 at 110), for 2 s,
  so a blip or a short overtake does not count. Back under 2 km/h below that, so the sign does not flicker.
- The sign turns fully red with a white number, steady, never blinking, and the GPS speed shows under it.
- A short, soft two-note chime (G5 then E5, 0.4 s, 30 % of full scale) when going over; again for a new
  lower limit, but not for the same limit within 30 s. Played as navigation guidance with ducking audio focus,
  so the radio dips instead of stopping. How the XTRONS mixes it is a hardware test.
- No warning on a guess: an unknown limit or speed ends it at once.
- "Speed warning sound: On/Off" in Settings, one tap with no dialog, so it can be switched off while driving.
  The red sign stays either way. Saved with the launcher's settings, the same for every profile.
- The warning lives in the speed limit widget, so it works only while that widget is on the page shown.

## 2026-12-23: speed warning controls (Rune)
- A sound button in the widget's top corner (52 dp target) mutes or unmutes the chime with one tap. Muted,
  the icon is crossed out in the accent colour so it is noticed. The red sign is never muted.
- Settings > Speed warning: Sound On/Off (the same setting as the widget's button) and "Warn at the limit +
  N km/h" with Warn sooner / Warn later, 0 to 20 km/h in steps of 1, default 5, with examples for 30, 80 and
  110. Plain km/h replaces the fixed "3 km/h or 5 %": easier to understand and to set. Only big buttons, no
  typing, so no "I am parked" question. Saved with the launcher's settings, the same for every profile.
- A changed margin while over the limit is judged afresh, like a new limit.

## 2026-12-23: a margin for each limit, and the delay (Rune)
- Settings > Speed warning has one card per limit, 30, 50, 60, 80, 90 and 110, each with its sign, − and +,
  the margin (0 to 20 km/h, default 5) and the speed it warns above.
- Limits without a card use the one below: 40 the 30 margin, 70 the 60, 100 the 90, 120 the 110; under 30
  the 30 margin. Chosen over the nearest card, so a limit never borrows a larger margin from a faster road.
- "Warn after N s over": 0 to 10 s, default 2; 0 is "Warn at once", the first reading above.
- The single margin of the version before is kept as the start for every card, so nothing changes on update.
  Each limit has its own key, `speed_warning_margin_<limit>`.
- Checked: unit tests for the tracker and the chime's samples; the red sign in a preview; the setting on the
  emulator. The emulator cannot fake a GPS speed from this shell, so no live run: first proper test in the car.

## 2026-12-23: same km/h or same % for all signs, each sign as the advanced choice (Rune)
- Settings > Speed warning has three choices: "Same km/h for all" (the default, +5, 0 to 20), "Same % for
  all" (+10 %, 0 to 20 %, rounded to whole km/h, half up: 30 → 33, 50 → 55, 80 → 88, 110 → 121) and "Each
  sign (advanced)", the six cards from before.
- The simple choices show the speeds they warn above at 30, 50, 80 and 110, so the effect is plain.
- A sign not yet set in "Each sign" starts at the km/h for all. Each choice keeps its own values, so
  switching back and forth loses nothing. Keys: `speed_warning_margin_mode`, `speed_warning_margin_kmh`
  (the old single margin, so an update keeps it), `speed_warning_margin_percent`, `speed_warning_margin_<limit>`.
- The buttons say just "km/h", "%" and "Advanced" (Rune): short, and the stepper and examples below
  say the rest.
- The buttons are labelled just "km/h", "%" and "Advanced" (Rune): short, and the stepper and examples
  below say the rest.
- Checked on the emulator: all three choices, the examples and the cards. Not yet tried at speed.

## 2026-12-23: the Norwegian police margin as the default, and every Norwegian limit (Rune)
- Default +3 km/h. The police's margin in Norway is 3 km/h up to 100 and 3 % above; 3 % of 110 is 3.3, so
  +3 km/h is the rule on every sign, only 0.3 km/h early at 110 (on the safe side). The % choice also
  starts at 3 %. Margins stay whole km/h.
- Advanced has a card for every limit NVDB allows, read from its data catalogue (type 105, property
  2021): 5, 20, 30, 40, 50, 60, 70, 80, 90, 100 and 110. Any other value would use the card below it.
- Eleven cards in rows of three, so the page now scrolls; the last row keeps its column widths.
- The margins moved to new keys (`speed_margin_kmh`, `speed_margin_percent`, `speed_margin_<limit>`), so
  margins saved before, such as +5, are dropped once and every unit starts on the rule. The sound, the
  delay and the chosen mode are kept. The old keys are removed on the next margin change.
- Checked: unit tests, including the reset with a real DataStore; all three choices on the emulator,
  after an update that had +5 saved. Not yet tried at speed.

## 2026-12-23: every list of many things looks like the podcast list (Rune)
- Lists use `ListRow`: a plain row with a thin line under it, the actions at the end divided like a bar,
  as in Podcasts and Radio. Rows or cards of framed buttons were too busy.
- New `BarTextButton` in ui/theme/Bars.kt: a word as a button, at least 120 dp wide so the buttons line
  up from row to row; `chosen` turns the word the accent colour and tells TalkBack it is selected.
- Converted: Speed warning > Advanced (one row per sign, only the list scrolls, the rest stays put),
  Pages, Profiles and a profile's Phones. Framed buttons stay for the few top choices and header actions.
- Checked on the emulator: all four lists, + and − on a sign, Phone/Music chosen.

## 2026-12-23: pairing a phone, as in MBUX's "My devices" (Rune)
- Profiles > Phones is laid out like MBUX's device list: a "Pair a new phone" row first, in the accent
  colour, then one row per phone with a phone and a music icon at the end that light up when chosen.
  MBUX's "…" button is left out until there is something to put behind it.
- Pairing stays with the system: the row opens Android's Bluetooth settings (Android's settings if a unit
  has no such page). The launcher does not pair phones itself; the system already handles PIN codes and
  contact access, and a second pairing screen would only drift from it.
- The launcher lists the phones paired with Android (major device class PHONE only), read again each time
  the Phones screen comes back, so a phone paired a moment ago shows up. Phones linked earlier but no
  longer paired stay listed, marked, so they can be unlinked.
- Phone identifiers are private: the link stores `bt-` and the first 16 bytes of a SHA-256 of the
  address, never the address. Nothing about phones is logged.
- Permission: BLUETOOTH_CONNECT, asked for only from the Phones screen's "Allow" row; after it has been
  turned down once, the row opens the app's settings instead. BLUETOOTH up to Android 11.
- Simulated phones only in a debug build on the emulator, so a debug APK on the XTRONS shows real phones.
- Which phone is connected is not read yet, so Automatic startup stays unavailable with real phones. That
  waits for HARDWARE_TESTS 5a: the XTRONS may pair through a Bluetooth chip of its own, which Android
  (and so the launcher) cannot see.
- Checked on the emulator: the simulated list and its icons; with the real source switched in for the
  test only, the permission row and Android's question, "No paired phones yet" and "Bluetooth is off".
  No phone was paired on the emulator.
- 2026-12-25, in the car (Rune): an OBD2 scanner paired with Android's Bluetooth was listed as a phone,
  and the iPhone, paired again from **Pair a new phone**, was not. Scanners report no device class, like
  the phones counted for that reason (2026-12-23), so one named as OBD2 adapters are sold (obd, elm327,
  vgate, vlink, veepeak, konnwei, carista) is left out. Only from the start of a word, as "obd" is also in
  "Jakob Dahl", and never a device that says it is a phone (review of PR #9).
  The name is only compared, never kept or logged. The iPhone not being listed while the scanner is points
  to the XTRONS pairing phones with its own chip; that is looked into on the unit before any change.

## 2026-12-23: icons instead of words in the Profiles list (Rune)
- Each profile row ends in icons: phone (Phones), palette (Theme), pencil (Rename), bin (Delete) and
  two sheets (Copy), Material shapes. Shorter rows, and the same look as the icons on the Phones screen.
- TalkBack reads what each does to which profile, such as "Rename Driver" or "Theme for Guest".
- Delete still asks first, so a mistaken tap on the bin does no harm.
- The instrumented tests now find these buttons, and the phone and music icons, by description.
- The Pages list got the same: up and down chevrons (as in the radio station list), pencil and bin.
  TalkBack reads "Move Home down", "Rename Page 2" and so on. Buttons that cannot be used are dimmed,
  such as Up on the first page and Delete when only one page is left.

## 2026-12-23: variable limits and limits that differ by direction (Rune chose "Speed limit accuracy")
- Variable limits are NVDB type 721 (56 in all of Norway: school zones, environmental, summer and winter
  limits). They are fetched with each tile; if they cannot be had, the whole tile fails, so a tile is
  never used without them.
- A variable limit counts only on the car's own road: no further than the ordinary match plus 8 m, with
  the same heading check. When its schedule (weekdays, dates "MM-DD", times) holds now, it replaces the
  ordinary limit and the note says so, such as "School zone now". When it does not hold, it is ignored.
- When it cannot be known, as an environmental limit with no schedule (switched on only on bad-air
  days) or text that cannot be read, the ordinary limit is kept and the note says "Environmental limit
  may apply". The warning is never made stricter on a guess.
- "Hverdager" are Monday to Saturday, as in Norwegian law; "Hverdager u/ lørdag" Monday to Friday. Dates
  include both ends and may run over the new year. A time with only an end ("to 23:59", common on summer
  limits) means from the start of the day.
- Public holidays (added the same day): by law "hverdager" are never public holidays, so a limit given
  as "Hverdager" or "Hverdager u/ lørdag" does not hold on one. The app knows Norway's holidays itself:
  1 January, Maundy Thursday, Good Friday, Easter Sunday and Monday, 1 May, Ascension Day, 17 May, Whit
  Sunday and Monday, 25 and 26 December. Christmas Eve and Easter Saturday are not holidays. A day named
  outright, such as "Mandag", still holds on a holiday, the stricter reading. Tile files mark such days
  with an "h"; a file saved before this has no mark and keeps the stricter reading until fetched again.
- One-way limits: NVDB places a limit for one direction on lanes. Odd lanes run with the road link, even
  lanes against it, and the line runs with the link when placed MED and against it when placed MOT
  (both seen around Oslo: E6 at Mastemyr 80 north / 90 south, E18 60 / 80). Anything less certain, such
  as mixed lanes or several links, holds both ways.
- A one-way limit is used only with a trusted heading within 40° of its direction. Without a heading the
  two directions are rivals and the sign says "Unsure which road". The last trusted heading is kept
  while the car stays within 25 m of where it was taken, so a red light does not blank the sign.
- Tile files have a new format (`2;time`, then `id;kmh;travel;rule;lines`). Files of the first format
  are still used offline but count as stale and are fetched again when online.
- Checked on the emulator: on E6 at Mastemyr heading north, 80; with no heading, Unsure; on
  Blindernveien (ordinary 40) on a Wednesday at 13:53, 30 with "School zone now". The emulator always
  reports heading 0°, so southbound was checked only by unit tests.

## 2026-12-24: the speed sign stays on, with a status icon, and the speed always shows
Rune drove with the widget (2026-12-23): the sign often went grey ("Unsure which road", loading, position
uncertain), which was annoying. He asked for the sign always to show, with a small icon telling whether
it is up to date, and for the car's speed always to show.
- The last limit known for sure stays on the sign while the current one cannot be known. A small icon
  top left tells which: a green tick when the limit is known for this road, an amber sync-problem icon
  when it is the last known one. The reason (unsure, loading, position) is the icon's description, not
  text on the widget. Before any limit is known, as at startup, the faint ring and the reason show as
  before. Turning the position off clears the held limit.
- Only a limit known for this road turns the sign red and plays the chime. A held limit may belong to
  the road the car has left, and a wrong warning is worse than none. The speed shows in red when over.
- When roads with different limits compete (a ramp beside the motorway) and one of them has the
  ordinary limit of the road the car was just on, the car is taken to still be on that road. Once it
  takes the ramp, the ramp is the only road near and wins. The ordinary limit is used for this, not a
  school zone's, so the ordinary road is still recognised while a school zone holds.
- The car's speed (GPS) shows under the sign whenever the GPS trusts it, not only when over the limit.
- Checked on the emulator: on E6 at Mastemyr, 80 with the tick; off the road, 80 held with the amber
  icon.

## 2026-12-24: navigation inside the map widget with Google's Navigation SDK is possible
This replaces the 2026-12-22 note that the Navigation SDK needs a contract with Google. Rune has turned
it on for his Google Cloud project and has a key (2026-12-24).
- Pay-as-you-go with billing on. The SKU is "Navigation Request": 1,000 destinations a month are free.
  Each destination of a new route counts; reroutes for traffic, closed roads or a wrong turn, and
  starting guidance, do not.
  (developers.google.com/maps/documentation/navigation/android-sdk/usage-and-billing)
- Rune asked for usage monitoring: notify when the free amount is near and stop at it. The app counts
  its own route requests per month on the unit, warns near the limit and at 1,000 stops and hands
  destinations to the Google Maps app as before. As a backstop, Rune sets a daily quota of 32 in the
  Cloud console (Google's advice for a monthly free cap: divide by 31), so requests over it fail and
  cost nothing, and a budget alert.
- Terms: with a Norwegian billing address the EEA terms apply (cloud.google.com/terms/maps-platform/eea
  and .../eea/maps-service-terms, read 2026-12-24). They have no ban on apps embedded in a vehicle; the
  non-EEA terms do (3.2.3(f)). The Safety Requirements apply (cloud.google.com/terms/maps-platform/
  eea-safety-requirements): no extraneous information that draws the driver's attention, complex input
  locked out or simplified while moving, a clear sign when GPS accuracy drops, nothing stale shown as
  live, and the active route clearly told apart. Google's attribution must not be hidden, and Google
  content must not be read aloud by another text-to-speech engine. Our reading, not legal advice.
- The Navigation SDK replaces the Maps SDK in the app: the two cannot be used together, so the map
  widget moves over to it. It needs Google Play services, 2 GB of memory or more and targetSdk 36 or
  higher (the app has 37).
- The route is the launcher's own: a route started in the Google Maps app still cannot be shown.
- Built 2026-12-24. Settings > Navigation chooses "Directions in the launcher" or "in Google Maps" (the
  default) and shows the month's count. Choosing the launcher the first time asks "I am parked" and then
  shows Google's terms dialog. The dialog says that Google collects navigation data (GPS position and
  the route driven) to improve Google Maps, not tied to the Google account. Declining keeps Google Maps.
- A destination's address is looked up with Android's own Geocoder when it is tapped, not when it is
  saved: free, no key, and no change to saved pages. The result is kept while the app runs. If the
  lookup, the route or the SDK fails, a short message says so and Google Maps opens as before.
- Every route asked for counts, before Google answers, so the count can only be on the high side. The
  month is Google's billing month in Pacific time. From 900 a short message after each route says how
  many are left; at 1,000 destinations go to Google Maps until the month ends.
- Google's own banner for the next turn stayed an empty white box inside the widget on the emulator,
  and its arrival card did not show. So both are off, and the launcher draws its own: the turn arrow,
  the distance and Google's instruction at the top, the time of arrival and distance at the bottom left,
  above Google's logo. The data comes from the SDK's turn-by-turn updates to a service that is not
  exported. The SDK's speedometer, speed limit, incident reports and traffic prompts are off: the
  launcher has its own sign, and the rest asks for taps while driving. End route is a big button.
- The SDK adds permissions the launcher does not need; they are removed in the manifest: background
  location, Bluetooth scan (its beacon placement is switched off in code), old Bluetooth and storage.
- On the emulator in debug builds the SDK's simulator drives the route, as the emulator cannot. Never
  on real hardware.
- The APK grew from 54 MB to 128 MB, mostly the SDK's native code for four processor types.

## 2026-12-24: Navigation from the dock button

- Rune found starting a route from a Destination widget alone too hard. The dock's Navigation button now
  opens a Navigation screen instead of the navigation apps: the route under way with End, Google's terms
  when not yet accepted, **Search for a place**, **Navigation apps** (the old dock action) and the recent
  places, as podcast-style rows. The month's route count sits in its header.
- Guidance in the launcher is no longer a choice: Settings > Navigation is gone. Google Maps opens only
  when the launcher cannot guide: the free routes are used up, no route is found, or the SDK does not
  start. Without Google's terms, or for an address not found, a short message says so and nothing opens.
- Searching asks "I am parked" first, as typing does elsewhere. It uses Android's own Geocoder (free, no
  key, up to six results). Search results and recent places keep their position, so no second lookup.
  The last 8 places driven to are kept in the settings file on the unit, never logged.
- While a route runs, the dock button reads **End route** with a cross and asks once ("End the route
  to ...?" Keep going / End route), as a slip would cost a new route. The End route button on the map is
  gone, which also leaves more of the map clear.
- Ending a route while Google is still finding it ends quietly, without the "No route" message.
- 2026-12-25, after the first drive: results come while typing (Rune). From 3 letters, the lookup runs
  once typing has paused for 0.5 s (`typedSearch`); a newer lookup replaces one still running, and the
  places found stay while the next one runs. Search, or the keyboard's search key, looks up at once and
  puts the keyboard away. Still Android's Geocoder, so no new dependency or cost: it finds whole names and
  addresses, not the beginning of a word ("Moa" finds nothing, "Moa Amfi" does). Google's Places
  autocomplete would suggest from the first letters, but is a new library, a paid API and a key change,
  so it waits for Rune's word.

## 2026-12-24: Map buttons for the voice and the full screen

- Rune asked for a mute button on the map and a full-screen button. Both are round, dark, 64 dp, at the
  bottom right of the map: clear of Google's logo and copyright line (bottom left and bottom) and its
  compass (top right).
- The speaker button shows only during a route. It switches Google's voice between silent and full
  guidance (`AudioGuidanceSettings`), at once. The choice is one setting, kept for the next routes, and
  the Navigation screen's **Spoken directions** On / Off is the same setting. Red when muted.
- Full screen puts the map over the pages and the status bar, but keeps the dock, so End route stays one
  tap away. Its button, Back and Home put the map back. The full-screen map is not a button for Google
  Maps, as there is no page around it. Google's map view is made anew when it moves; the route goes on,
  and the map takes a few seconds to follow the car again.
- The speed sign is on the page, so it is hidden while the map fills the screen.
- 2026-12-25, after the first drive: muted, Google still spoke (Rune). Reproduced on the emulator by
  `dumpsys audio`: with the voice off, the SDK took audio focus for speech 2 to 3 times in the first
  25 s of a route. In SDK 8.2.0 `setAudioGuidanceSettings(SILENT)` is not enough; the older, deprecated
  `setAudioGuidance(SILENT)` silences it, both from the start and when muted during a route, so both are
  set. Applying the setting again after `startGuidance` alone did not help.
- 2026-12-25: Google's directions were not in Norwegian (Rune). Google: the SDK has the languages of
  Google Maps, and an app cannot change the unit's language. It does follow the app's own language
  (Android 13+ per-app language): on the English emulator, with the launcher alone set to nb-NO, the
  instructions were Norwegian. So the launcher sets its language to Settings > Alerts > **Spoken in**, one
  choice for all speech: Norsk gives nb-NO, English en-GB. The screens stay English (they have no
  translation), but times and numbers follow the language, as the 24-hour clock. The XTRONS itself is
  most likely set to English. Not possible on Android 12 and older, where the unit's language holds.

## 2026-12-24: Handing a route to the Google Maps app

- Rune asked for a map button that continues the route in Google Maps. It shows above the speaker button
  once the route runs (not while Google is still finding it).
- It opens Google Maps' own driving navigation (`google.navigation:q=lat,lon`) to the place's position,
  so Maps does not look the address up again, and then ends the launcher's route. Both running would mean
  two voices and two routes. Google Maps finds its own route; that costs nothing against the launcher's
  count, and the route already counted is not given back.
- There is no way back with the route: the launcher cannot read what Google Maps is doing (see the
  Navigation Connect API item in TASKS). Home shows the ordinary map; starting the route again in the
  launcher counts as a new route.
- Without Google Maps installed, a message says so and the route goes on in the launcher.

## 2026-12-24: Map layers, and a bolt on the speed sign

- A layers button at the bottom of the map's buttons opens two 64 dp choices beside it: **Default** and
  **Satellite** (Google's hybrid map, photos with road names, as in Google Maps' own satellite view). One
  tap chooses and closes; it closes by itself after 8 s. The choice is kept and used by the live map
  and the guidance map. Terrain is left out: the Maps SDK has deprecated it.
- On the speed sign, the green tick and the amber icon are replaced by one bolt, always shown: green
  when the limit is known for this road, yellow while the last known limit stays (loading, position
  uncertain, road unclear), red with no GPS position or when limits must be fetched and NVDB cannot be
  reached. Limits already on the unit keep it green without a network, since they still hold; so green
  means "known", not "online".

## 2026-12-25: Rune's plan, and what was settled with it

- Rune's plan (alert centre, road position, NVDB road alerts, traffic and weather, driving mode, car and
  trip) is merged into TASKS.md. One phase at a time, each planned and approved before it is built.
- OBD2: Rune has an OBD2 Bluetooth adapter fitted. The spec already allows OBD readings; it rules out
  writing to the car and assuming the CAN decoder box's protocol. The launcher only reads, and never
  clears fault codes.
- MET's Locationforecast asks for contact details in the User-Agent. For this private launcher it is
  Rune's own email, kept in `local.properties` as `MET_CONTACT` and never committed. It must be changed
  if the launcher is ever made public.
- NVDB object types are built from their entry in the data catalogue, not from ids or fields guessed.
- The speed warning's chime will move onto the alert centre, so no feature plays sound by itself.

## 2026-12-25: A private GitHub repository as the backup

- The code is pushed to a private GitHub repository (Rune, 2026-12-25), and every step is pushed after
  its commit. Before the first push the whole history was checked: no `local.properties`, no API key,
  no DATEX password and no email address had ever been committed. `local.properties` stays on the Mac.
- Git signs in through the GitHub CLI (`gh`). The repository sets `http.postBuffer` to 500 MB, since
  the first push of the 14 MB history was otherwise refused with HTTP 401.
- The bundled station logos are the broadcasters' trademarks: fine in a private repository, to be
  looked at again before anything is made public.

## 2026-12-25: The alert centre (Phase 1)

- Not a widget. `AlertCentre` lives in `LauncherApplication`, like guidance, and features post alerts
  to it. The banner is drawn over the top of the home screen's pages and the full-screen map, so an
  alert never depends on the page layout and nothing moves under the driver's finger. It has no
  buttons to answer, only the mute.
- The rules are in `AlertQueue`, plain Kotlin with the clock given, so they are unit tested: priority,
  then time to the point; one main alert and two icons; expired or passed alerts are dropped before
  they sound; an object is alerted once per pass and not again for 5 minutes, against GPS jitter. Only
  a Critical alert cuts off a lower sound.
- Each type has a level in Settings: Off, Icon, Chime or Speech. The alert says the most it wants (a
  speed camera may chime only when the car is over the limit), and Settings can only lower it.
- Sound: Android's own text-to-speech, so no new library; the chime moved from the speed sign. Both ask
  for `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` as navigation guidance, and give it back when done, on
  error, when cut off, or after 12 s at the latest. Without focus, as during a call, nothing plays.
- Podcasts are now marked as speech and the radio as music, so Media3 pauses a podcast while an alert
  speaks and only lowers the radio.
- Speech is Norwegian by default, English as a setting. The phrases are in code, not in translated
  resources, so the screen stays English whatever is spoken. Distances are rounded as they are said.
- The launcher cannot tell when Google's voice speaks, so during a route with its voice on, only
  Critical alerts speak and the rest chime.
- The mute lasts This trip (until the screen goes off, the nearest sign of the ignition going off, or a
  restart), 1 hour, or Until on, which is kept over restarts. A crossed-out speaker by the clock shows
  it, so a forgotten mute is seen. It also silences the speed warning's chime; the red sign stays.
- The over-limit warning stays a red sign and a chime, never a banner (2026-12-23); it is an alert type
  that is not listed in Settings > Alerts, since Settings > Speed warning sets its sound.

## 2026-12-25: Road position and tunnel mode (Phase 2)

- One `RoadTracker` in `LauncherApplication` gets the position for the whole app, once a second at high
  accuracy, and matches it to NVDB's road network. The speed sign's logic moved out of the widget into
  `SpeedSignModel` beside it, so the limit and the over-limit chime go on while another app is in front.
- Behind other apps Android gives an app the position only from a foreground service, so `RoadService`
  runs while the launcher runs (agreed with Rune). Its notification is the quietest kind: minimum
  importance, no sound, and no notification permission is asked for, so on Android 13 and later it does
  not show at all. It can only be started while the launcher is in front, so it is started each time the
  launcher is shown and when the position is allowed. No background location permission.
- The road network is NVDB's `vegnett/api/v4/veglenkesekvenser/segmentert`, checked against a real answer
  for Mastemyr before any parsing was written: 3,130 segments in four pages of 1,000, about 600 KB
  compressed. Same tiles, cache rules and generic client name as the limits; only the tile's corners are
  sent. Only the four road kinds seen in that answer are named; anything else is kept as "other".
- On a divided road NVDB has a centre line and the carriageways. Only the carriageways are kept, since
  that is where the car is; each keeps its place on the centre line, which Phase 3's objects are placed on.
  Which way a carriageway runs comes from its lanes' parity, as for the limits, and was checked against
  E6 at Mastemyr. The opposite carriageway is then never a candidate while the heading is known.
- Changing road: a road joined to the car's (the next link, a branch) is taken at once; a road not joined
  to it must win three positions in a row and counts as 5 m further away. Private roads count as 5 m
  further away, against driveways beside the road. Where roads split the match is unsure, and the road
  ahead goes past a junction only when one way on is clearly straightest (30 degrees).
- Tunnel mode: without a usable position (none, or worse than 50 m) for 3 s, the car is moved along its
  road at the last GPS speed, also through clear junctions, for up to 30 minutes, marked as estimated with
  the uncertainty growing by 15 % of the distance. When the GPS is back it closes half the gap each second
  until within 10 m. The speed sign keeps the last limit with a yellow bolt and gives no warning, since
  there is no real speed. A car stopping in a tunnel queue is still moved on; OBD2 speed (Phase 6) fixes that.
- Trips (Rune, 2026-12-25: real trips may be stored on the unit): Settings > Trips records each drive's
  positions to the app's own storage, off by default, one CSV a trip, the newest 30 kept. Never written to
  the system log, never sent anywhere (left out of Android's cloud backup and device transfer), copied to
  Download/TTLauncher only when asked. Recorded trips are
  Rune's real drives, so they never go in Git: `/trips/` is git-ignored for replaying them on the Mac.
- The emulator repeats its last position, so a GPS outage cannot be shown there; tunnel mode is unit tested
  and goes in the car test.

## 2026-12-25: Road matching and alerts, after a review of Phases 1 and 2

- A way on must be open to the car: a carriageway that is one-way against it is not one. Before, the road
  ahead stopped wherever a two-lane road became divided.
- Past a ramp that leaves a road, the road itself is the way on, also in tunnel mode. Before, the road ahead
  stopped at every motorway exit. Taking the exit is seen from the GPS; in a tunnel, only when it is back.
- A road that the car could not have driven to since the last position must win three in a row, also when the
  car's own road is out of reach of the position. Until then the car is moved on along its road, unsure.
  Three positions in a row without any road near, not one, lose the road.
- Two roads must be further apart than the GPS accuracy (at least 8 m) for the match to be sure.
- Tunnel mode uses the last speed known, up to 10 s old, when the last position came without one, and
  fetches the tiles ahead of the estimated position. Without coverage it still stops where the saved roads end.
- Tiles are fetched up to 1.5 km ahead in the direction of travel: a camera alert 15 s before at 110 km/h
  needs 460 m.
- An alert that expires without its object being passed, as in a GPS gap, may go on, without a second sound.
  This replaces "not alerted again for 5 minutes" for expired alerts; passed objects keep it.
- Speech that fails becomes a chime.

## 2026-12-25: Two Claudes, pull requests and a build on GitHub

- Claude Code on the Mac builds the features; Claude in the chat app plans, reviews and makes small fixes.
  The rules both follow are in [CLAUDE.md](CLAUDE.md). Work goes on branches and into `main` through pull
  requests that Rune merges. This replaces pushing every step straight to `main`.
- GitHub runs the unit tests and the debug build on every pull request and on `main`
  (`.github/workflows/build.yml`). It has no keys, so its app has no map and is not kept. The emulator tests
  still run on the Mac only.

## 2026-12-25: Road alerts from NVDB (Phase 3a)

- Object types from NVDB's data catalogue, checked against real answers: 162 ATK-punkt (speed camera), 103
  Fartsdemper, 100 Jernbanekryssing, 174 Gangfelt, 45 Bomstasjon and 291 Viltfare. 823 Streknings-ATK is
  the average speed check for 3b; its ATK points are linked to it.
- Saved as tile files beside the road network, with the same fresh, usable and retry times (Rune,
  2026-12-25), not Room: one way of caching for everything from NVDB. Fetched for the same tiles as the road
  network, after it, so the speed sign never waits for them. Six requests a tile, once a week.
- A camera's direction of control is given against the road's metering. The sequence it lies on may run
  against the metering, which its road reference says (`strekning.retning` MOT), so the two are combined.
  Checked on four cameras on E18 by their names: Mosseveien and Svartskog "mot Oslo" and "mot Moss".
- Lanes in a carriageway's place on the centre line count along the centre line, not the metering: on E18
  Mosseveien the centre line runs against the metering, and the east carriageway, with lanes 1 and 3, runs
  north. The road network already reads them this way.
- An object holds where it lies on the car's own sequence or, on a divided road, on the centre line its
  carriageway belongs to. Objects on other roads are never alerted, however close.
- Alerted 6 s before (15 s for cameras), never later than 50 m. Posted again every second while ahead; gone
  the moment it is behind the car. One that drops out further ahead, as at an unclear junction, only lapses.
  A passed object is not alerted again for 5 minutes.
- An object placed on several sequences, as a stretch running over two, is one object: it is passed at its
  first placement, seen when its distance jumps up right after being near, and alerted once, at its first
  entry (Rune's review of PR #3).
- While the road is unsure no new alert starts. Alerts already given go on while the car stays on the same
  link, and stop if it is on another (Rune's review of PR #3). In a tunnel, on the estimated position,
  alerts go on.
- Two objects of a kind within 30 m, such as an old and a new camera at one spot, give one alert, and are
  passed together: the second is never alerted as new once the first is behind (Rune's review of PR #3).
- A camera shows the speed sign's limit only when it is live, and the car's speed. One more sound when the
  speed sign says over the limit. It follows Settings > Speed warning > sound and also the Speed camera
  setting in Settings > Alerts (`Alert.alsoFollows`), so turning Speed camera off silences it.
- Pedestrian crossings default to Chime in Settings, but ask for it only at a limit of 60 or more or when
  the speed sign says over the limit, with the margin and delay set for the warning; otherwise an icon.
  Every other low type stays icon only.
- Wildlife is alerted where the stretch begins, with a chime (Rune left it to Claude Code). Toll stations are
  a new type, icon only. Sharp bends wait for a study of the curvature data.

## 2026-12-25: Average speed check (Phase 3b)

- NVDB's 823 Streknings-ATK is the check itself, one object per direction, placed from start to end on
  the road. So start and end need no pairing, and cameras near each other are never paired by being close.
  Its direction is Kontrollretning (9519), read as for a camera.
- Of 88 stretches in Norway some are fragments of a few metres without an Id nummer (Eiksund). Only
  stretches with an Id nummer (12510) and at least 500 m are used.
- One check, one ordered stretch (Rune's review of PR #4). A check lies over several sequences, up to 14
  road segments, and NVDB lists its placements in no set order, so it is fetched with
  `inkluder=vegsegmenter`: each segment has its sequence, its own metres (`lengde`) and its metres along
  the road (`strekning`, `fra_meter`). The segments are put in the order of the road's metres, turned
  around for a check against the metering, and each piece knows its own metres and where it starts in the
  check. Their metres add up to `lokasjon.lengde` on all 88 checks. The road references could not be used:
  on Rv 4 two references cover six placements.
- Only a chain counts: each segment must start where the one before ends, within 1 m, on one road. 81 of
  the 83 numbered checks are; the two on Rv 80 by Bodø jump to a separate carriageway's metres and are left
  out rather than measured wrong. Saved in the object tile, now format O3.
- The true start is the entry of the first piece, and only it counts, for the alert before it and for the
  start. A later piece's entry ahead is never a start, so a car that joins or starts up again after the
  start, also just before a later piece, gets no check (Rune's review of PR #4).
- Alerted 15 s before the start like a camera. Started when the car is surely inside the check in its
  direction and the start was seen ahead in the last 30 s, no further in than it could have driven since.
  This covers losing the road at a tunnel mouth, which the emulator showed in Ellingsøytunnelen. A start
  seen and then no longer ahead while surely elsewhere is forgotten.
- The distance is where the car is in the check, from its piece, whenever the position is sure, so it is
  corrected both ways, as after a tunnel estimate that ran ahead, and GPS noise in a queue adds nothing.
  Estimated positions carry it between sure ones: offsets on one link, speed times time across links
  (Rune's review of PR #4).
- Without a road the distance is not counted and the average is hidden until a sure position in the check
  (Rune's review of PR #4).
- The limit is the speed sign's when live. When it is not, as in a tunnel, it is NVDB's limit for the
  estimated road position, matched as the sign matches the GPS, on the road's own line and the way driven.
  The kept last limit is never used. Without a limit only the average shows. A part driven at a limit not
  known counts at the limit on both its sides when they are the same; otherwise the check shows no speed
  to keep to its end (Rune's review of PR #4).
- The allowed time is added per part at the limit then in force, and the rest counted at the current
  limit, so a changed limit counts per part.
- The target is rounded down and never over the limit. Under 30 km/h or half the limit, "Slow down"
  without a number. With no time left (time left <= 0) the car has already used more than the time
  allowed, as after a queue, so the average cannot end over the limit at any speed up to it: the target is
  the limit, not "Slow down". The plan had this wrong (Rune's correction in PR #4). The average shows
  after 5 s.
- Once any part was on an estimated position (tunnel), the average stays marked ≈ to the end.
- It ends when the car is surely outside the check within 200 m of its length, or 500 m past it. It is
  given up after three sure positions in a row off the check, or 60 s without a road. Estimated and unsure
  positions never count as off. A finished check is not started again for 5 minutes.
- While a check runs it is the main banner, before every alert but the critical ones (`Alert.leading`).
  Its own cameras are folded into it from the alert before the start to the end: those NVDB links to it
  (`relasjoner`, 34 of 88 checks), and those at its start or end, its way, within 30 m, as in
  Ellingsøytunnelen, where they are not linked. With Average speed check Off in Settings, the cameras
  alert on their own. Other cameras along a check alert as usual, as icons beside it (Rune's review of
  PR #4).

## 2026-12-25: Next speed limit (Phase 3c)

- The limit ahead is found along the road, not by distance on the map: the same road ahead as the
  alerts (`roadAhead`), and the limits placed on its sequences. A limit on a road beside or a bridge over
  it never counts. On a divided road NVDB places the limits on the centre line, so a carriageway also takes
  those on its parent, the way it is driven.
- So each limit now keeps its placements: sequence, from, to, and which way it holds, read from the lanes
  (`kjørefelt`: all odd lanes run with the sequence, all even against it, else both). Saved in the speed
  tile, now format 3. An old format 2 tile is still used for the sign but counts as stale, so it is
  fetched again; until then there is no next limit there.
- Alerted 15 s ahead like a camera, at least 100 m, as "New speed limit" with the new limit on the sign
  and the distance. A chime only when the limit drops and the car is over the new one by the speed
  warning's margin; a rise, or a drop the car is not over, is an icon. Gone when passed.
- The limit where the car is must be known before a change can be: NVDB's limit for the road position.
  It must equal a live sign, since otherwise one of them is wrong and nothing is shown. Without a live sign
  it stands in an estimated position (tunnel), and on a sure position when it is the limit the sign keeps
  (grey, not live), so nothing on the screen disagrees. The sign is sometimes not live where the road is
  sure, as on the emulator in the 80 zone of Rv 658 by Ellingsøytunnelen. Nothing while the road is
  unsure.
- The emulator's `geo fix` has no heading and the car is reported heading north, so a drive southwards
  is matched the wrong way. Drives on the emulator are northwards only; southwards waits for the car.
- The search follows the road from limit to limit and stops where a limit cannot be known: a gap, two
  limits that differ, or a variable limit whose schedule is not known, since the change could then be
  earlier. A school limit in force counts as the limit there.
- The limits are fetched along the estimated position in a tunnel, and up to 1.5 km ahead in the direction
  of travel, as the roads are (`limitTiles`). Before, they stayed around the last GPS position, so a long
  tunnel ran out of limits. Without coverage in the tunnel, only saved limits are there.
- The alert is NEW_LIMIT at normal priority, so a camera or an average speed check takes the banner and
  the new limit shows as an icon beside it.

## 2026-12-26: Phase 4 changed to fit where the car is driven

- Rune lives in Vanvikan, so the ferry Flakk-Rørvik is used more than any mountain pass: a ferry card takes
  the mountain pass card's place, which waits until it is wanted (Rune).
- Slippery road uses Statens vegvesen's road weather stations first and MET's forecast where there are none.
  The stations stand by the road and are read every 10 minutes; a forecast is for the air.

## 2026-12-26: a less sure GPS speed is smoothed, not thrown away

- Found in Rune's first two recorded trips: the GPS trusted its speed to no better than 2 m/s (about 7 km/h)
  in 39 % of the moving seconds of one trip and 4 % of the other, up to 39 s on end. All of those counted
  as no speed, so the speed went blank and the speed warning ended and started over each time, and alerts
  came at their shortest distance instead of 15 s ahead.
- The speeds left out were nearly right: typically within 1 to 3 km/h of the speed between the positions.
- So a speed trusted to 2 m/s is used as it is, one trusted to 4 m/s as the middle of the last three
  readings, all within 3.5 s, and one trusted less is still no speed (`SpeedReadings`). This replaces the
  7 km/h rule of 2026-12-23. "No warning on a guess" stands: an unknown speed still ends the warning.
- The road tracker works it out once, so the sign, the road match and the alerts use the same speed.
- Replayed on both trips: moving seconds without a speed fell from 392 to 42 of 1014, and from 41 to 0 of
  982. The trips themselves are not in Git.

## 2026-12-27: road messages from the open map service, not the DATEX feed (Phase 4a-1)

- Source: Statens vegvesen's WFS, layer `datex_3_1:Situation` as GeoJSON, open and without a login. It gives
  the same DATEX 3.1 situations as the GetSituation feed, but for a box only, and each record carries its
  NVDB place (link sequence and position, or a stretch), road number and place text. The feed has no box
  filter (all of Norway, many MB of XML) and needs the login, so it is not used. No XML parser is added.
- **What is sent to Statens vegvesen:** a box about 100 km across (at least 35 km from the centre every way,
  measured at the far edge, so wider in Finnmark) around a point rounded to 0.05° north and 0.1° east. In a
  tunnel the estimated position is used. The car's own position is never sent, and no position is logged:
  the log has only counts and "fetch failed".
- **What is sent to NVDB:** only the places of messages on the car's road beyond the loaded road tiles
  (`veg?veglenkesekvens=…`) and the section lengths of that road (`segmentert?vegsystemreferanse=…`), with
  `X-Client: TTLauncher`. Kept for 30 days.
- Fetched every 5 minutes while driving and every 30 minutes parked, at once when the car nears the box's
  edge, and again after 60 s when it fails. The answer is saved to a file and read off the main thread
  (Oslo's is about 2.8 MB). Only an answer that reads in full replaces the saved copy; an error page, a cut
  answer or a count that does not match keeps the last good copy, so a failure never looks like no messages.
- Age: old after 12.5 minutes (shown with its age), not used after 30. Spoken only when the copy is fresh and
  the record was confirmed by Statens vegvesen within 15 minutes; otherwise a chime and its age. A clock
  behind the fetch gives no age: the copy is "not checked" and fetched again, never fresh (review of #13).
- A situation is given again only when its meaning changes: its kind, whether it holds now, and the places
  of all its records of that kind. Not only those found ahead, so a closure NVDB places part by part, or one
  where the car passes a part, is not given again (review of #13).
- "Ahead" is decided only on the car's own road: on the tiles by link and position, beyond them by section
  and metre in the same county. Never by straight-line distance alone.
- Levels: accidents, closed roads and landslides that close the road are spoken at the early notice (within
  20 km) and chimed at the close alert; other landslides, floods, convoy driving, wind and animals chime at both;
  road works are an icon early and a chime close. A record left out because it has no NVDB place is counted
  in the log by type, so an accident is never dropped unseen.
- An accident without a place is shown only on the car's own road number and within about 20 km: a chime and
  "Accident on Fv 715, exact place unknown" with its place text. Never speech.
- A temporary speed limit where the car is: NVDB's limit is not shown as live, there is no next limit and no
  "keep", and the temporary limit is shown only when the message gives its number, marked as not live.
- The road tiles are now format R2 (they keep the road reference). Older tiles are read but fetched again.

## 2026-12-27: a choice of colour in every theme, and Elegance's new look

From Rune's two pictures of a home and a media screen.
- **A theme is its skin and its colours** (`ThemeLook`): adding a theme takes one skin and its list. The first
  colour is the default, so Sport and Neutral look as before until another is chosen. The colour is saved per
  theme in the settings (`accent_<THEME>`), not per profile: two profiles on Elegance share it. A key a theme
  no longer has falls back to its first colour.
- **The theme decides** shapes, lettering and background; **the colour changes** only the accent and the tints
  made from it. Elegance's dark blues (screen, top bar, dock, glass) stay the same in every colour; the card
  edge, the top bar's line, the chosen button and the glow follow it.
- **Tints:** each tint is given as Rune's ice-blue value and made for another colour by the same turn of hue, a
  saturation lowered as much as the colour's is lower (so silver gives grey tints), and never brighter than
  the ice-blue tint (so text is as readable on it with amber or green). Ice blue gives Rune's values back.
- **Never the chosen colour:** the car's speed (white, red over the limit), speed signs, normal alerts in the
  banner (white), the "sound off" reminders (amber), errors such as pages that cannot be loaded, and the
  editor's marking.
- **Readable:** a unit test checks every theme in every colour: text at least 10:1 on every background,
  secondary text 7:1, the accent 4.5:1, text on the chosen button 7:1, and text on the accent 4.5:1. The last
  is 6.1:1 for Sport's red, unchanged.
- **No blur:** it is heavy on the head unit, so the glass is half-transparent gradients.
- **Left out of the picture:** LiveTraffic, the battery, the coloured speed number, the stations' reflections
  and its own icons. The dock keeps "Navigation" until step 2 makes the start page a map. No Mercedes names
  or artwork; Elegance's description no longer names a brand.
- **The dock** lights the button for the screen shown, as in the pictures: Media on the radio screen, and
  Navigation while a route runs. The radio screen now has the dock too (Rune). Phone stays dimmed until the
  Bluetooth pairing is fixed (Rune).
- **Settings > Theme** opens the same picker as Profiles, for the profile in use, with the colours below.

## 2026-12-27: road messages on the route, and route changes (Phase 4a-2, first part)

Checked in the Navigation SDK 8.2.0 (its jar and documentation) and on the emulator:
- Google reroutes by itself when the car leaves the route (`onReroutingRequestedByOffRoute`, then
  `onRouteChanged`). Since 7.9.0 it also reroutes around closures by itself; 8.2.0 asks the driver to confirm
  a suspected closure. `onRouteChanged()` gives no reason. The remaining route is readable
  (`getRouteSegments()`, which shrinks as the car drives) with its time and distance (`getCurrentTimeAndDistance()`).
- A route can only avoid tolls, ferries and highways, not a road or a place. "Find another route" would need a
  new, billed destination, so it is left out (Rune).
- **Correction to the plan's finding:** MapWidget already turns Google's traffic prompts and incident cards off
  (`setTrafficPromptsEnabled(false)`, `setTrafficIncidentCardsEnabled(false)`), and the layer above the map
  takes every touch. Left as it is. Showing Google's closure prompt is a step of its own in TASKS.

Route changes:
- "New route, arrival HH:mm" with a chime through the alert centre (`ROUTE_CHANGED`), shown for about 8 s.
  Never the first route of a guidance session, never within 30 s of leaving the route, never the same shape
  again (30 m every 100 m), and not twice within a minute. Google gives no reason; one is shown only when a
  closure or accident sure on the old route is not on the new one. Google's text and times are never spoken
  with our voice; the arrival is our own clock reading of Google's time left.

Road messages on the route:
- **What is sent to Statens vegvesen:** the same boxes of about 100 km around a rounded point as for the car,
  for the route up to 200 km ahead where the car's box does not reach: at most 3 more, each fetched every
  15 minutes. Never the route itself. The copies are in memory only, never on disk.
- **Boxes are kept (fix, 2026-12-27):** a fetched route box is kept while it still covers part of the route
  ahead that the car's box does not, and a new box is added only where none covers. Worked out afresh every
  30 s, the boxes moved with the car's box every few kilometres and were fetched again: a simulated 400 km,
  5-hour drive gave 304 fetches, now 39 (at most 60: 3 boxes every 15 minutes).
- **What is sent to NVDB:** only the link sequence ids of messages within 40 km of the route (closures) or
  2 km (others), for their shape (`veglenkesekvenser/segmentert/{id}`, about 3 KB each), with
  `X-Client: TTLauncher`. At most 400 shapes kept, in memory.
- **Data:** a box is 80-280 KB on the wire, so at most about 3.4 MB an hour with 3 boxes, and about 0.3 MB of
  shapes once per route. Oslo-Lillehammer on the emulator used 2 boxes.
- **Age:** route boxes have their own age (`RouteMessagesAge`): old after 15 minutes, as often as they are
  fetched. Where the car's box and a route box both cover a message, the car's box wins; a record in two
  route boxes comes from the newest copy.
- **Matching:** by the place's NVDB shape and direction, never by distance alone: within 20 m of the route and
  within 30° of its heading, over 50 m or the whole place when it is shorter. Anything less is "unsure" and
  gives no route alert. The log has counts only: near the route, sure, unsure, waiting for a shape, and boxes.
- A closure sure on the route is given at any distance ahead; others within the usual 20 km. On the route a
  message must hold on arrival (Google's time left, scaled to the distance); a planned closure that ends
  before is not given, and nothing after the destination is.
- **What 4a-1 finds is kept:** a message on the car's road that the route match is unsure about is still given
  when the route follows that road past it. Accidents without a place and temporary limits still come from
  the car's road while a route runs.
- **One alert per situation:** the route and the road give the same key, so switching between them, or the
  same record from two boxes, is one alert.

## 2026-12-27: ferry messages (Phase 4a-2, second part)

- **What DATEX 3.1 gives** (its Situation schema, `TransitInformation`): the kind of service and one value of
  `transitServiceInformation`. There is no field for how long a delay is, and the only time is the
  timetabled departure. So the launcher says "delayed", never by how much. Only `transitServiceType` ferry
  counts; buses, rail and the rest are left out.
- **Meaning:** suspended, withdrawn or not operating (also with a substitute) is "Ferry cancelled".
  "cancellations" is "Some departures cancelled": DATEX defines it as "services are cancelled", not "the
  specified service" as for withdrawn, so it may be single departures (review of #16). Every kind of delay is
  "Ferry delayed". The rest each have their own text: "Ferry fully booked", "Ferry timetable changed", "Ferry
  capacity changed" (DATEX says changed, not less) and "Ferry limits for long vehicles". "Other", on
  schedule, shuttles, an ice road and "information not available" give nothing: "other" was seen to be a
  lift out of order.
- **Levels:** "Ferry cancelled" (`FERRY_CANCELLED`) is critical like a closed road: spoken at the early
  notice when the copy is fresh, a chime close, and on the route at any distance ahead. "Some departures
  cancelled" and "Ferry delayed" chime within 20 km; fully booked, timetable, capacity and long vehicles are
  an icon (`FERRY`). Norwegian speech says "Ferge": "Ferge innstilt", "Fergemelding". The crossing's name from the place text, such as
  "Vangsnes-Hella", is shown but never spoken. On the route a message must hold on arrival, as others.
- **Place:** every ferry message seen is a point in the middle of the ferry's NVDB link sequence, both ways,
  and stands for the whole crossing. Once the sequence's shape is known (`bilferje` segments, asked by its id
  only, as in part one) the place is widened to the run of ferry segments, quay to quay, so the distance is
  to the quay. Before that the message is held back, never given at its middle.
- **Car's road:** the ferry is part of the road in NVDB (Fv 715 S3 is the Flakk-Rørvik crossing), so the car's
  road finds it on the tiles or by road reference. At Flakk the tile walk stops at the quay (a short stub and
  the ferry go on), and the road reference reaches it.
- **Route:** Google's line over the water need not follow NVDB's, so only the quays are matched: the route
  passes within 30 m of one quay and later of the other, the way the message holds, at most twice the
  straight line plus 500 m between them. One quay only (the destination at the quay, or round the fjord by
  road) is unsure and gives no route alert. A ferry's display point is checked within 40 km of the route,
  as closures are. On the emulator Google's line passed 3 m and 0 m from Vangsnes-Hella's quays.
- **Left out:** a line with several stops (Bodø-Moskenes) has its message on one leg's sequence only; a
  route over another leg gets nothing.

## 2026-12-27: the media screen's layout

- **Why:** Rune's picture of how the media screen should look, then his target picture drawn with our own
  logos (media-screen-target.png, 2 px to 1 dp), whose numbers this follows.
- **One curved wall** (`CarouselCurve.kt`, plain Kotlin and tested): the slots' edges at rest and the wall's
  height at each x are Rune's numbers, linear between them, about the middle line at y 269. Each tile's left
  and right edges take the wall's height there, so the tops and bottoms are one unbroken line, and gaps stay
  5-6 dp while the row slides, as the edges move between neighbouring slots. A tile is bent onto its
  trapezoid with a four-corner matrix (`Matrix.setPolyToPoly`), since rotationY cannot make the edges meet
  the wall. Only drawing changes while the row slides, nothing is laid out again. Every slot is filled,
  repeating the stations round the ring.
- **The mirror** is the whole wall, mirrored 3 dp under its lower edge, 40 % strong and gone after 95 dp;
  the fade is drawn in narrow strips so it follows the curve, in one layer. The wall fades to the
  background over the last 72-80 dp at both screen edges.
- **The large tile:** a short tap starts or stops the radio, and a small sign on the tile shows which. A long
  press adds or removes the favourite, so a tap can no longer add one by mistake (Rune). The card is joined
  to it, with text only: there is no stop button, so it has room for one more line.
- **Logos** fill their tiles, on Rune's plates for those with a see-through background (P1, P2, Nyheter,
  Klassisk, Jazz, P4, Radio Rock); the others on the card's dark glass.
- **Colours:** the target's ice blue (nearly black #03060F, glow #113A54, the card's glass) is turned to the
  chosen colour with the themes' own tint, so every theme has the same shape in its own colour.
- **No Home button and no edge arrows** on the media screen for now (Rune): the dock goes home. Settings is
  at the top right; Search sits beside it for podcasts. Both are 64 dp. *Replaced on 2026-12-28 (Rune): see
  "the media screen's own menu" below.*
- **Favourites** in a thinly outlined 64 dp bar, five a page with ‹ ›, opening on the page of the station
  playing (paging in `BarPages.kt`, tested). The Play/Settings bar under it was removed so the dock fits.
- **Podcasts** use the same background, card and bar: the episode's picture where the large station
  stands, with ⏪15 ▶/❚❚ 30⏩ at 64 dp and the progress in the card, the episodes on the right.
- **Icons and light (Rune's second target, 2026-12-27):** the flat dock (Elegance) has thin outline icons
  copied from Lucide as vector drawables (ISC licence; the notice is in `licenses/lucide-LICENSE.txt` and
  each file), 32 dp with a 2 dp line, and the outline gear at the media screen's top right. Its band, top
  line, chosen button and dividers follow Rune's ice blue numbers, turned to the chosen colour with the
  themes' tint; the light is centred on the chosen button, or the middle when none is. Neutral and Sport
  keep their framed docks. The large tile's edge is 1.5 dp with light inside and out, made of gradients
  (`edgeGlow`: linear on the sides, radial in the corners), not blur or rings. The tab line is 2 dp,
  brightest in the middle, with a soft glow. See-through logos are cropped to what is drawn (plain-Kotlin
  `drawnBounds`, tested) and fill 78 % of their plate; logos with their own background still fill the tile.
- **Rune's five fixes before approval (2026-12-27):**
  - *Jagged logos.* NRJ's 256 px file was drawn down to 164 px in one go without mipmaps, and on the wall
    the bent rounded clip had hard edges. Each logo is now drawn once on its plate into a picture
    (`TilePicture.kt`): scaled down by halves with smoothing (`halvingSteps`, tested), corners cut with a
    smooth path, 2 px of empty border so the bent edges stay soft, and mipmaps for the small tiles. The
    wall, its mirror and the large tile draw these pictures; sliding only draws, as before.
  - *The large tile's close glow* is 0.15 along the top and sides and 0.35 along the bottom (one layer,
    faded by a mask), down from 0.45. The wide glow, the edge and the inside light are unchanged.
  - *The Media icon's glow* is a blurred copy of the icon, made once (`blurAlpha`, tested), instead of a
    round disc.
  - *The dock's top line* and the light round it fall off along a bell curve 168 dp wide (`dockLight`,
    tested), fitted to Rune's original: #345C74 at x 300 and #2A455C at x 800 with the light on Media.
  - *The mirror under the large tile* is a third as strong (`mirrorShare`, tested), going over to full
    strength one step away while the row slides; the podcast picture's mirror too. The rest is unchanged.
- **Review of #19 (2026-12-27):** the tiles take the bundled logo first and the broadcaster's site only for a
  station without one (`tileLogoSources`, tested). They are made one after another, so on a poor signal each
  wait for the site would have left the wall blank. The home widget still tries the site first. And the
  station nearest the large tile is read once a step, not every frame, so a slide only draws.
- **Home and Messages corners (Rune, 2026-12-28):** not today's HomeButton, but a shape of its own after the
  new target and Rune's HomeScreen picture, flush with the screen's top corners (`CornerButton`,
  `CornerGeometry`, shared so the Home screen can have it later; the Home screen is not changed yet). Line
  1.2 dp along the outline only, a fill darker at the top, the filled icon with a 4 dp glow made once from
  its shape (`rememberIconGlow`, now shared with the dock). Its colours are ice blue's turned to the theme's
  accent, as the dock's are. Messages, until what it opens is decided, has its icon dimmed and no glow. On
  the media screen Settings and Search moved left of the Messages corner, which takes their old place.

## 2026-12-28: the media screen's own menu, edge buttons and status row

- **Why:** Rune wanted the media screen changed first, after media-screen-target.png (2 px to 1 dp) and his
  Mercedes photo for the status row. This **replaces** his earlier choices of no edge arrows and the shared
  dock on the media screen.
- **Own menu instead of the dock**, in the dock's look (`MenuDock`, shared with `Dock`): three 180 dp buttons
  in the middle. Radio: Station, Stop/Play (lit while playing), Settings. Podcasts: its Search (dimmed
  until a show is listed), Pause/Play (lit while playing, dimmed with no episode), Settings. Settings left
  the top right. Other screens keep the launcher's dock. The way out is the Home corner and Back; a running
  route is reached and ended from Home's dock, as before.
- **No sign on the large tile:** the menu's middle button shows play or stop; a tap on the tile still starts
  and stops.
- **Previous and next station:** round 64 dp buttons over the wall's ends (x 48 and 976, y 269), dark glass
  with a thin edge and Lucide's filled skip icons in #81919F. They step through every station on the wall, wrapping,
  with the same `stepIn` as the steering wheel, and the wall slides along. Podcasts has no wall to step
  through and the right one would lie on the episode list, so they are left out there; the card keeps
  ⏪15 and 30⏩.
- **Favourites bar:** 48 dp drawn (y 437-485) inside a 64 dp touch area, the ‹ › buttons likewise. Bar
  #161E2B at both ends and #46515D in the middle, an even gradient; ‹ › #161E2B (Rune's correction, 2026-12-28, from #161E49 and #183249). The favourite playing (and
  the show chosen on Podcasts) gets the chosen dock button's light from the same code (`DockLight`,
  `chosenGlass`, `chosenGlow`), the name white and semibold; its glow follows the bar's round corners at the
  ends. When nothing in the dock is chosen, no divider is lit any more (before, the first one was).
- **Station search:** Station opens a search of the app's own stations only: every station at once in large
  rows with logo and name, usable while driving; a tap plays and closes. Typing only after "I am parked", as
  in Navigation. Matching in plain Kotlin (`stationsMatching`, tested): every word in any order and case;
  spaces and dashes do not count.
- **Status row** (`StatusRow`, shared so the map screen can have it later): centred at y 28, 20 sp, no
  background, not tappable. Arrival from x 124 (a small flag, the time semibold white, a thin divider, the
  distance in #DCEBF3), from the same code as the map's Arrival (`arrivalText`), only while guiding; no
  distance, no divider. The clock ends at x 900 with `formatTime`. The internet sign left of it: Wi-Fi on
  Wi-Fi; 4 bars on mobile data, unlit ones #3D5567; crossed out when the internet is not reached (validated),
  however strong the signal; a plain online sign when the strength cannot be read, never guessed bars
  (`internetIcon`, tested). All colours are ice blue's turned to the theme's accent. Alert banners are only
  on the Home screen, which does not have the row yet; check them when it does.
- **One online source:** `NetworkStatus` (core/net) replaces the separate network callbacks in the map and
  the speed sign. Its state is shared while someone collects it and stops listening when nothing does; the
  mobile signal is listened to only while the status row shows and the car is not on Wi-Fi.
- **No new permission:** Android's documentation and the API 37 source show that `getSignalStrength()` and
  `TelephonyCallback.SignalStrengthsListener` need no permission (only the telephony feature, checked
  first); the network callback needs `ACCESS_NETWORK_STATE`, which the app already has.
- **DAB signal:** not built. Only if the XTRONS's DAB app shares its station and signal (see TASKS).

## 2026-12-27: priority road and the duty to give way

- **Why:** Rune's plan (TASKS, approved 2026-12-27 with four additions). From NVDB only: type 596
  Forkjørsveg, and type 96 sign plates 202 give way, 204 stop and 208 end of priority road.
- **Fetching:** same tiles, cache and matching as the other road objects; one request per kind, as NVDB's
  firewall rejects "OR" (`egenskap=5530=<sign>`). 596 and the plates come with `inkludergeometri=ingen`:
  where they lie on the link sequences is enough, and a 596 stretch cannot be cut to a tile (2 KB a tile
  instead of 130). The tile file format is now O4 (a plate's side), so old tiles are fetched again (O5 since
  the advance signs, 2026-12-28).
- **Plates facing along the road** hold for that way only, and only with a junction of at least three
  car-road arms within 60 m past them, going on over nodes where the road only goes on. Arms are the links
  leaving the node; the two carriageways of a divided road leaving it the same way are one. A plate with
  no known way holds for nobody, not both ways.
- **Plates facing out (rule 3):** sideposisjon H/V is taken against the link sequence's own direction
  (2,033 of 2,035 checked). The plate goes to the side road only when exactly one car road comes within
  20 m on its side, private and forest roads too, not counting the plate's own road going on; it must
  meet the plate's road within 30 m. It then holds only for a car driving towards that junction on it.
  If that road is itself a 596 stretch there, the data disagree and nothing is shown. One candidate is not
  proof: Rune checks three places (HARDWARE_TESTS 19). An end plate facing out is left out.
- **Shown** through the alert centre, never spoken: give way an icon from 150 m (or 6 s), stop with a
  chime, end of priority road from 50 m until passed. Each has its setting in Settings > Alerts.
- **The diamond** sits on the line under the speed sign, before the car's speed (32 dp), while the car is surely on a 596 stretch, not in a
  roundabout, and no give way or stop is shown on its road. A diamond already shown stays through an
  unsure match on a priority road for up to 5 s: without that it went off and on 32 times in Rune's two
  trips, each from a second or two of an unsure match at a junction. It never comes on while unsure.
- **The diamond is off by default.** 29 of Indre Fosen's 173 sign 206 plates do not stand on a 596
  stretch, so the data miss some priority roads; Rune decides whether to turn it on after seeing it.
- **Review of #21 (2026-12-27):** Rune approved the 5 s hold and counting the roads that leave a node. The
  diamond moved from the sign's lower left corner into the column under the sign: in the corner it covered
  the start of a note such as "School zone may apply". There it takes its room from the sign, which
  shrinks a little, and no note, speed or limit can lie under it (checked at 1024x600 with 110, a note and
  over the limit).

## 2026-12-28: advance give-way signs

- **Why:** Rune (2026-12-28). In Indre Fosen 13 give-way plates facing along have a distance plate (802)
  on their sign post; they stand 100-250 m before their road's end and are advance signs. Shown at their
  own place, 3 gave an early second alert at a minor junction just past them.
- **Fetching:** the give-way plates come with their relations (`inkluder=...,relasjoner`), which name their
  sign post (type 95), and each tile has one more request: its 802 plates with only their relations, 0.3 KB
  compressed (measured on 20 tiles, 2026-12-28). A give-way plate on a post with an 802 is marked an
  advance sign when the tile is fetched; the tile file is O5. The 802's text is not used: it varies ("105",
  "150 m", "200m"). Only give way: Indre Fosen has no stop plate, and no plate facing out has an 802.
- **The rule:** an advance plate is never shown where it stands. Its road is followed the way the plate
  holds, by its road number or a sequence already walked, to the first junction of at least three arms
  where it does not go on, within 300 m. If a give-way or stop plate is already placed on the way there for
  the same way, the advance one is left out; if none is, it is shown at that junction like any give way.
  Nothing when the end is not clear: the road splits, stops, goes on past 300 m, has no road number, or
  meets only roads without one there. Two advance plates for the same end show it once.

## 2026-12-28: adding and removing stations

- **Why:** Rune wants to choose the stations on the wall himself. Plan approved 2026-12-28, with nine
  additions (below).
- **Where:** the radio's Settings, under the favourites. One list of stations for every profile; favourites
  and the last station stay per profile. Built-in stations are hidden, never deleted, and can be put back.
  Added stations are deleted, after one question, only here.
- **Directory:** Radio Browser (api.radio-browser.info, public domain data, no key). The server list comes
  from `all.api.radio-browser.info/json/servers`, then the servers are tried in random order. The search sends
  the name, `countrycode=NO` (unless All countries), `hidebroken`, `is_https=true`, `order=clickcount`,
  `reverse` and `limit=60`, with the generic User-Agent `TTLauncher/<version>`. A click
  (`/json/url/<uuid>`) is sent only for a Test play, not for everyday listening (Rune). HLS is left out
  (Rune). No new dependency: the app's own `fetchText` and kotlinx.serialization.
- **HTTPS only:** the app has no cleartext setting, so Android blocks http, and it stays that way. The search
  asks for HTTPS; `playable` checks `url` and `url_resolved`; Test follows every redirect by hand and refuses
  an http hop or a playlist with only http entries. Counted on 2026-12-28 from the directory's answer: 194
  Norwegian stations not marked broken, 169 with HTTPS, 166 usable (HTTPS, not HLS, MP3 or AAC). Out because
  of http: an http copy of NRK Jazz (the app has its own), Norsk Country Radio, Radio-Topp 40, Radio Nordkapp,
  Radio Vinyl Oslo, Metal Express Radio, Radio Nova, FM101, Radio Modum, Radio Hallingdal, Radio Haugaland,
  Radio Randsfjord, Bygderadio Vest, Nea Radio, historyradio.org, North & Beyond. Out because of HLS: NRK P1+,
  NRK P3 Norway, Tune Tribe Radio.
- **Addresses that expire:** if `url_resolved` holds a token, session or signature (query names such as
  token, session, sid, sig, expires, auth, hdnts, key-pair-id, listenerid), the station's own `url` is saved
  and resolved each time it is played (`#ttl-resolve` on the media item, read by a `ResolvingDataSource`),
  also on reconnect. None of the 166 usable Norwegian stations had one on 2026-12-28; only cache-busters.
  Playlists (.pls, .m3u) are also resolved when played.
- **Test:** its own ExoPlayer, so the radio's queue, favourites and last station are untouched. It stops what
  plays (radio or podcast) and starts it again after Save, Back, a failure, or the screen closing. Save is
  only offered once the stream plays.
- **Duplicates:** a station found is marked "In the app" when its `url` or `url_resolved` has the same host and
  path as a station the app has (scheme, port, query, case and a trailing slash do not count), or the same
  directory id. Its name can be edited before saving.
- **Hiding or deleting the station playing:** it plays on, and stays on the wall in its own place (or last,
  if deleted), until another is chosen. Next and Previous then step from its place. The last visible station
  has no remove button. A hidden station's favourite is kept but not shown, so it comes back with Put back;
  deleting removes it from every profile's favourites and last station, in one transaction.
- **Without the directory:** "could not be reached" or "gave an answer the app could not read"; the app's own
  stations keep working.
- **Database 11:** two new tables, `added_stations` and `hidden_stations`; nothing else changes. The migration
  test is compiled, not run; the upgrade was checked by hand on the emulator (every table's rows the same).
- **Keyboard:** while the keyboard is open, the media screen's panels leave out the Back bar and the menu, so
  the field and the list have room (the keyboard's back closes it). This also helps the station and podcast
  searches.

## 2026-12-28: similar stations and the directory search

- **The wall with few stations:** the ring keeps repeating them, also with one station (Rune).
- **Similar:** a station found whose name matches one in the app (built-in, hidden or added), but whose stream
  does not, is marked "Similar: <name>" and can still be chosen; "In the app" still goes by stream and
  cannot be chosen (Rune). Names are compared without letter case, spaces and dashes, and without endings in
  brackets such as "(NO)" or "(AAC HQ)" (`nameKey`). "P4 – Lyden av Norge" is therefore not similar to "P4".
- **Norway or All countries** after a search searches again with the words last searched.
- **A new search cancels the one before it** (`DirectorySearch`), and an answer is only shown if no newer
  search has started, also if its fetch could not be stopped in time.

## 2026-12-28: Google place search

- **Why:** Android's address lookup often misses places by name. Plan approved by Rune 2026-12-28: plain
  web calls with the app's own `httpCall` and no new dependency; Norway, Sweden and Denmark; at most 9,000 of
  each kind of call a month; the car's position rounded to about 1 km.
- **Calls:** Places API (New). Autocomplete is `POST places:autocomplete` with `includedRegionCodes`
  `no`, `se`, `dk`, `languageCode` `nb`, a session token (a v4 UUID) and, when the position is known,
  `locationBias` as a 50 km circle round the position rounded to two decimals. A bias, never a restriction:
  "Oslo" is found from Vanvikan (checked on the emulator, 411 km). Place Details is
  `GET places/{id}?sessionToken=…` with `X-Goog-FieldMask: id,location` only, so it stays in Essentials;
  it ends the session, and the next search gets a new token. The field mask for Autocomplete asks only for
  the place ID and the two texts the list shows.
- **Key:** the same key as the map, read from the manifest at run time. It goes in `X-Goog-Api-Key`, never
  in the address, and is never logged. The key is restricted to Android apps, so each call also sends
  `X-Android-Package` and `X-Android-Cert` (SHA-1 of the certificate the app is signed with, upper-case hex
  without colons, from `PackageManager.GET_SIGNING_CERTIFICATES`). Tested with the restricted key: the right
  certificate is accepted; a wrong one is refused.
- **Fallback:** a refusal (403, 429 or any other error) or an answer that cannot be read switches that search
  screen to Android's address lookup at once, with a short note; Google is not tried again until the screen
  opens again. Nothing is retried. Without a network, only that one search goes to the lookup. When the
  month's 9,000 calls of a kind are used up, the lookup is used with its own note. The calls are counted in the
  settings file by Google's Pacific billing month, like routes.
- **Attribution:** the official white Google Maps logo (Google's attribution assets, unchanged; the white one
  because every theme is dark), 18 dp high with 10 dp clear space at the sides and top and 5 dp below, read as
  "Google Maps" by TalkBack. It shows from the moment the search opens while Google answers, above the
  suggestions, and not while the address lookup is used. Not "Powered by Google".
- **What is kept (EEA terms, billing address in Norway):** the place ID may be kept; the position for at most
  30 days; Google's names and addresses are not kept. Outside the place IDs and positions, Places content must
  not be used with any map. So a place found through Google is saved as: its **label** (the words typed,
  trimmed, with a capital first letter), its place ID, its position and when the position was fetched. The
  address field is empty. Google's name and address are shown only in the suggestion list, never on or beside
  a map, in the turn text, alerts, the notification or the log; the map's "Finding the route to …" and the
  waypoint title use the label. Checked on the emulator: none of Google's text is in the settings file, the
  database, the log or the notifications.
- **Labels:** the same place keeps the label it has. Another place with the same label gets a number ("Moa 2"),
  told apart by the place ID, so one never replaces the other. Rune can rename a recent place (any place)
  while parked, with the same numbering; he never has to, since the route starts at once when a suggestion is
  chosen.
- **30 days:** positions older than 30 days are dropped from the recent places at each start of the app, and
  are never used before that either. A place without a usable position is fetched again by its place ID
  when needed. With no network and no usable position, the launcher says the place cannot be found right now
  and does not guess.
- **Routes:** Navigation SDK 8.2.0 has `Waypoint.Builder.setPlaceIdString`. It took a Places (New) ID on the
  emulator on 2026-12-28 (one route, counted). The launcher starts by place ID; if the SDK refuses the ID
  (`UnsupportedPlaceIdException` or `WAYPOINT_ERROR`), it uses the position (fetched again if older than 30
  days), and a second route asked for is counted too. Google Maps, when the launcher cannot guide, gets
  `https://www.google.com/maps/dir/?api=1&destination=…&destination_place_id=…&travelmode=driving&dir_action=navigate`:
  Maps URLs need a destination beside the place ID, so it is the position while usable, else the label.
- **Places saved earlier** keep working unchanged: they have an address and no place ID.
- **Destination buttons** are typed by Rune with an address and do not use the place search, so they are
  unchanged. If they ever take a place from the search, they keep Rune's name and the place ID, no address.
- **Coming map screen:** it must not show suggestions over or beside the map. The search stays a screen of its
  own (EEA terms, Places content "with any map").

## 2026-12-28: the place search's look

- **Model:** Rune's keyboard-target picture (dp on 1024 x 600), approved 2026-12-28. Built in `PlaceLook.kt`
  and shared by the search, the Navigation screen and Rename.
- **Field:** x 74-950, y 76-138, radius 12, glass #2B4657 with a 1.5 dp edge #56A0C3 and a soft glow, the
  search icon (#76D5F5 from the picture), text 28 sp, a grey clear button with a 64 dp touch area while there
  is text. State-based `BasicTextField` (`TextFieldState`), at most as many characters as before.
- **List:** the same width, from y 158 down to the keyboard (16 dp above the screen's bottom, 8 dp while the
  keyboard is open). Glass #213442 to #263D4F, rows of 73 dp: a pin, the name in semibold 21 sp, the address in
  grey 17 sp (#A9BBC9 from the picture), thin dividers. A tap anywhere on the row starts the route, so "Go" and
  the Search button beside the field are gone; the keyboard's Search still looks up at once.
- **Logo:** in a strip at the bottom of the list's box, always above the keyboard, with Google's clear space.
  It shows only with Google's answers, or before the first search while Google is used (`showsGoogleLogo`).
  The fix: when Google could not be reached, that search's address-lookup answers were shown with the logo.
  When Google refused or the month's calls are used up, the strip holds the short note instead.
- **Top:** HomeCorner and StatusRow as on the media screen. No Messages corner, and no "Navigation" title: Back
  is the system's back. The driver's name and the turn in the picture wait for the map screen.
- **Navigation screen and Rename** use the same glass box and rows; the month's routes are in the strip at
  the bottom. Rename is the glass field with the name chosen and Save and Cancel as rows; the keyboard's Done
  saves. Other names (pages, profiles) keep the old editor.
- **Other themes:** every colour is turned from ice blue to the theme's accent with `tintOf`, as the dock's are.
- **Changed in the review of #29 (Rune):** `PlaceScreen` keeps clear of the system bars with
  `safeDrawingPadding`, as the media screen does (the status row too, Home stays in the corner); with the bars
  hidden nothing moves (the emulator's screenshot was the same to the pixel). On the Navigation screen the
  recent places come right under "Search for a place", then Navigation apps and Spoken directions.
- **Google's logo in the search field (Rune, in the review of #29):** in the place search only, while Google
  is used, the official Google Maps logo (`google_maps_logo_white`, 18 dp high, unchanged and not tinted)
  stands at the start of the field in place of the magnifier, with 10 dp clear at its left, right and top and
  5 dp under it; the text and the placeholder start after it (118 dp in). The rule is `showsGoogleLogo`: with
  the address lookup's answers, or once Google refused or the month's calls are used up, the magnifier is
  back. The strip under the list shows the logo only while Google's suggestions are listed
  (`showsGoogleLogoInStrip`); before the first search the field's logo is enough and the empty strip is left
  out. The notes in the strip are as before. TalkBack reads the logo as "Google Maps". No coloured G or
  Google pin. Rename keeps its pencil, and the keyboard's Search key its magnifier.

## 2026-12-28: the launcher's own keyboard

- **Why:** the system keyboard on the 600 dp high screen leaves room for about one row of results. Ours is
  229 dp high, only in the launcher's own fields, and not an Android keyboard (no IME service) for other apps.
  Plan approved by Rune 2026-12-28. Code in `feature/keyboard`.
- **Look:** after the keyboard-target picture: y 371-600 on #162029 with the dock's lit top line; rows
  centred at y 404, 459, 513 and 568; letter keys 78 x 45 dp, 11 apart, radius 6; keys #46606F in the middle
  to #424A55 at the sides, shift, 123 and backspace #29323D; a pressed key #378BAA with a glow and no bubble;
  Search (with the magnifier), Done or Next in the chosen dock button's glass with a lit outline. Capitals on
  the keys as in the picture; shift is lit while on. Every colour turned to the theme's accent with `tintOf`.
  The second row is set in as in the picture (Rune, in the review of #29): 11 keys 74 wide from x 66 to 996,
  about 11.6 apart; A and Æ still reach the screen's edges for touch.
- **Outlines,** measured in the picture: a 1.5 dp edge on all four sides about 24 levels lighter than the
  key (#5A6A76 on #42525E, #3E4C56 on #29343E), drawn as white at 12 %, with a thin dark ring just outside
  (black at 30 %, 1 dp).
- **Keys:** QWERTYUIOPÅ / ASDFGHJKLØÆ / shift Z-M backspace / 123 , Space . action. 123 gives
  1-0 and -, then / & ( ) ' : # + @ ° ", and ! ? ; % * = _ in the third row (no shift there). A key types when
  it is touched; each key's touch area takes half of every gap and those at the edges reach the edges, so a
  tap anywhere on the keyboard hits a key. Several fingers may be down at once.
- **Typing:** at the cursor or over the selection; backspace removes the selection or the character before
  the cursor. A held backspace waits 450 ms, then deletes every 90 ms, after ten every 45 ms. Shift: a capital at
  the start for names (Sentences), at each word for addresses and station names (Words), none for searches;
  a tap on shift turns it on or off for the next letter. It is worked out inside each key press from the text
  the press leaves (`pressTyping`, `pressBackspace`), so two fast letters cannot both become capitals; a
  watch on the field only catches changes made otherwise (the cursor moved, the clear button, a paste) and
  skips the states our own keys made. No swipe or autocorrect; what is typed is not logged or saved.
- **Android's keyboard kept closed:** each field is wrapped in Compose's `InterceptPlatformTextInput` with an
  interceptor that never starts the input method (`awaitCancellation`, as Compose's own sample does), so the
  text field's session runs without the system keyboard. Ours shows while one of our fields has focus and goes
  when focus leaves; Back closes it first. It sits under the screen, which gets the room above it.
  `keyboardOpen()` is true while either keyboard is open: the media screen then leaves out its Back bar and
  menu, and the place screens the space under the list.
- **Setting:** Settings has Launcher's keyboard / Android's keyboard (`own_keyboard` in the settings
  DataStore, ours by default). With Android's, nothing is intercepted. Without the keyboard's host (for
  example in a preview) the fields use Android's keyboard.
- **Cursor, paste, TalkBack:** a tap places the cursor and the handles select, as before. A long press gives
  the text menu (Cut, Copy, Paste); a paste longer than the field's limit is left out (`maxLengthReject`).
  Fields without a limit of their own get 100 characters. Every key is a button for TalkBack, read as its
  letter or name (Shift, Backspace, Space, Search, Comma, Full stop).
- **Fields:** all eight on `TextFieldState`: the place search and Rename (`PlaceField`), the destination's name
  and address, the podcast search, the station search, the directory search and the found station's name, and
  the page and profile names (`NameEditor`), through `LauncherTextField` or `KeyboardField`. Search and Done in
  the place, station, directory and podcast searches close either keyboard (by clearing the focus), so the
  results show; a tap in the field opens it again.

## 2026-12-28: the map start page (step 2 of the new look)

From Rune's plan and map-turn-target.jpg (map-target.jpg was not on the Mac, so the one picture gave both
the layout and the positions, in dp on 1024 x 600).
- **The places changed from TASKS (Rune's plan is right):** the arrival is in a card at the top left
  (x 19-285, y 83-151), and the next turn is in the top bar. The turn window (step 3) takes the radio card's
  place at the right.
- **Pages:** the map page is always the first, and it is not saved. The saved pages follow unchanged, with the
  same status bar, grid and database. The page count in their status bar counts the map page ("2 of 3").
  Home, the Home button and the Home corner always lead to the map page. Cancelling the "I am parked" question
  after a long press stays on the page. Settings > Edit this page is dimmed on the map page, as it cannot be
  edited.
- **The dock:** Navigation is now **Map**, lit on the map page. From other screens it leads to the map page; on
  it, it opens the Navigation screen, where End route is at the top while a route runs. The dock's old End route
  button, with its "End the route to ...?" question, is gone: nothing else used it. Ending is now one tap on
  the Navigation screen's End route, without a question.
- **Top bar:** the Home corner, then the driver's name in a tab of the same slant (it opens the profile page),
  the next turn while guiding (Google's short road name, else the full one, left out when Google gives none;
  the distance; Google's arrow), then the internet and the clock. The turn shows only while Google reports
  being on the route (`NavState.ENROUTE`), not while it finds a new one. The status row does not repeat the
  arrival here. No Messages corner yet.
- **Arrival card:** the flag, the arrival time and the distance left; LIVE TRAFFIC under them only while
  online, as the start page's map then shows traffic (`setTrafficEnabled(online)`); no battery.
- **Speed card:** the same `SpeedSignModel` as the speed widget, so the same limit, warnings and chime. A limit
  that is not live is faded and the bolt says so; the speed turns red only over a live limit. The priority road
  diamond and a variable limit's note show as on the widget. The speed stays white, not the picture's coloured
  number, as the car's speed never follows the colour. Mute is not on the card; when the chime is off, a small
  amber speaker says so. The next limit and the signs come as alerts, as before.
- **Radio card:** the logo, the station and what is on, and Previous, Play/Stop and Next as plain icons with
  64 dp touch areas. A tap elsewhere opens Media.
- **Map:** without a route, Maps Compose's camera at zoom 17, tilted 45°, heading up. The heading is the GPS
  bearing from 3 m/s and with 30° accuracy or better; otherwise the last heading stays (`cameraHeading`), so the
  map does not spin when slow or still. While guiding, `followMyLocation(CameraPerspective.TILTED)` and
  `setForceNightMode(FORCE_NIGHT)`. The padding is 300 dp left and right, so the car is in the middle between
  the cards and Google's logo and copyright line, inside it, are clear of them. The top padding is 278 dp, so
  the camera's centre is at the cards' middle height. The SDK's compass is off there, as on the live map.
  Google draws the route; no own style or map ID.
- **Map buttons:** a tap on the map shows them above the radio card, without the full-screen button. The notes
  about the position and the traffic are at the bottom between the cards, above Google's logo.
- **Alerts:** at the top between the cards (x 300-724, from y 66), never over the speed or the limit.
- **One map:** only the page shown has a Google map (`mayShowMap`); the others show the map's name. Seen on the
  emulator: one `NavigationView` before, halfway through and after a swipe from the map page to a page with a
  map widget. The price: the map is made anew after each swipe and takes a few seconds to follow the car again.
  On the emulator while guiding on the map page: 279 MB PSS (281 MB with the widget page's map), and 0.33 %
  janky frames over 20 s (50th/90th percentile 16/20 ms). Not measured on the XTRONS.
- **Themes:** in Elegance the cards are dark blue glass measured in the picture: the fill stays blue in every
  colour, and the edge follows it, as the tiles do. The name tab follows the colour, as the Home corner beside
  it. The other themes use their own tiles, with a thin edge in the accent where the tile has none.
- **Missing things:** without Play services or a key the page has the map's message and the cards still work.
  Without the internet, the crossed sign and "No traffic: offline"; without a position, its note.
- **Other screens (Rune's review of #30):** the places above are for 1024 x 600 at 160 dpi, where nothing
  moved (`mapPageGeometry(1024, 518)` gives them exactly, tested). On a page with less room the cards, their
  contents, the gaps, the alerts, the notes and the map's padding are scaled by one factor: the smallest of 1,
  width / 1024, and what the left and right columns need in height (the right one keeps a row of map buttons of
  48 dp). Never larger than 1, never under 0.5. The arrival card stays at the top left; the speed and radio cards
  stand on the dock, the radio card and the map's buttons at the right edge; the alerts fill the room between
  the cards. The cards are drawn in a scaled `LocalDensity`, so they keep the picture's proportions; their
  buttons and the alert's mute are given a size that is never under 48 real dp (`touch()`), 64 where there is
  room. The map's buttons are real dp: one above the other where three fit, else in a row of 64, else a row
  as large as fits and never under 48 (`mapButtonsPlacement`). The top bar is not scaled, as on every screen.
  Seen on the emulator at 1024 x 600 at 160, 200, 213 and 240 dpi, and 1280 x 720 at 160. With system bars
  showing only in tests, as the launcher hides them.
- **Notice and muted sign:** the start page shows the saved pages' notice ("Looking for phones...", "Pages
  could not be loaded") in a small card at the top between the cards, under any alert, in the error colour
  for an error. The muted sign stands beside the internet sign, as on the other pages (`StatusSigns`).
- **The next turn in the top bar** stands as in map-turn-target.jpg: the road name centred at x 512, the
  distance ending at x 729, the arrow at x 752-776 (24 dp), scaled with the width (`topBarTurnPlaces`). Where
  the signs at the right are nearer (a denser screen, or the muted sign), the distance and arrow move left of
  them, 12 dp apart. The road name's box is centred and ends 12 dp short of the name tab's slant and of the
  distance, so a long name is cut with dots there; when the middle cannot be kept, it takes the room between
  them, and under 40 dp it is left out. Seen on the emulator at 160 dpi: name centred at 511, distance ending
  at 726 (the glyph's edge in its 729 box), arrow 754-773.

## 2026-12-28: the launcher draws at least 1024 x 600 dp
From Rune's plan after #30. The launcher is laid out for the XTRONS at 160 dpi, and a denser screen gave
fewer dp, so Media, the place search and the map page had to be fitted screen by screen (2026-12-23). Now the
root of the UI (`FitScreen`, around `LauncherApp`) gives Compose a density that makes the screen at least
1024 x 600 dp: the system's density times min(1, width / 1024, height / 600) in the system's dp
(`screenFit`, plain Kotlin with tests). Never larger than the system's, so a screen that already has the
room is unchanged. Android's text size setting still counts.
- **The whole screen, not the window,** is measured (`WindowManager.maximumWindowMetrics`, the real display
  metrics on Android 10), so the density does not change when the system bars are swiped in. With bars
  showing the page is lower, and `mapPageGeometry` still scales the map page to fit; it is kept as a safety net.
- **What does not follow:** Google's maps (the live map and `NavigationView`) draw their labels, logo,
  copyright and buttons at the system's density, so on a denser screen they are larger and the map shows a
  smaller area at the same zoom. Their padding is given in px from the launcher's density, so the car and
  the logo stay between the cards. Toasts and Google's terms dialog are drawn by Android at the system's
  density. The launcher has no other dialogs; its questions are screens. The station wall, the glows, app
  icons and every touch area are sized in dp through Compose, so they follow.
- **Settings' last line** shows the real size, the system's dpi and dp, the text size, and the factor and
  the dp the launcher draws at ("Drawn at 67 %: 1024 x 600 dp").
- Seen on the emulator at 1024 x 600 at 160, 213 and 240 dpi, and 1280 x 720 at 240 dpi (drawn at 80 %:
  1067 x 600 dp): Home, a widget page, Media, place search with results above the keyboard, Settings and
  the page editor. At 160 dpi every screen is the same as before, pixel for pixel, apart from the live map,
  the clock and the new end of Settings' last line. At 213 and 240 they are the same as at 160 apart from
  Google's maps. Not yet seen on the XTRONS.

## 2026-12-29: painted glass, alerts in glass, one top bar
From Rune's plan after #30 (pull request G) and his glass pictures.
- **Painted, not blurred.** One glass (`ui/theme/Glass.kt`) for the map cards, the notices, the profile offer,
  the alert banner, the dock, the media screen's menu and the top bar. Each part makes its brushes once for its
  size (`drawWithCache`) and only draws them after that. The fill is opaque: at 97 % the map's white labels
  still showed sharply through it.
- **The colours.** The cards' fill runs from #192C3C at the top to #131F2E at the bottom, a little darker than
  before, so that with a streak over it the middle is about Rune's #1B2D3C. A light of 35 % in the top left
  corner (reaching 60 dp, so every card is lit alike) gives about #234256 there, a weaker one in the bottom
  right, and two sets of faint (1.5 % and 1 %), wide diagonal streaks. The edge is brightest at the top left.
  The dock's band runs #142029 to #171F2A with the streaks, the top bar #0E1F2F to #13283C. In other colours
  the lights and edges follow the accent, the fill stays dark blue. Sport and Neutral keep their tiles.
- **Contrast.** Tested in every colour: inside the cards' padding text has at least 10:1, secondary text 7:1
  and the accent 4.5:1, with a streak at its brightest; in the middle half of a card, where the speed, the
  station and an alert's title are, text reads at least as well as on the old cards. In the lit top left
  corner, with a streak over it, contrast is up to about 15 % lower than before, still above those limits:
  the price of the light Rune measured. One constant (`TopLightAlpha`) makes it weaker.
- **Alerts.** The banner has the glass on every page and on the full-screen map. Normal alerts have the bar,
  icon and edge in the accent. High and critical keep amber and red in every theme, with an edge in their
  colour and no light behind the icon. The red is now #FF3B30 (was #D0101E), so it stands out on the glass at
  least as much as on black (tested). Amber on the glass is about 8:1 where it was about 11:1 on black; the
  edge and bar in amber make up for it. The mute is a round glass button with the same touch area.
- **One top bar** (`PageTopBar`) for the map page and the widget pages: Home, the name tab, the next turn (map
  page) or the page count and notice (widget pages), the muted sign, the internet, the clock, and the
  Messages corner, dimmed and not tappable until Rune decides what it shows.
- **The media card** starts at the large tile's right edge on every width (`mediaCardSpan`): at 1280 x 720 the
  tile keeps its size while the card's left edge was scaled, which left 9 dp between them.
- **Frame times** on the emulator, 40 s of driving on the map page: 1957 frames, median 16 ms, 99th percentile
  17 ms, 2.0 % janky, against 2020 frames, 16 ms, 20 ms and 2.1 % before. Not yet measured on the XTRONS.

## 2026-12-29: the radio after a lost network
From Rune's plan (pull request R). Found with a log in the Reconnector, on the emulator with NRK mP3.
- **The cause.** When a connection to a live stream ends cleanly, Media3 gives the stream's source a duration
  (what it had loaded, here about 4 s) and keeps it for the source's lifetime, also after `stop()` and
  `prepare()`. The station repeats (REPEAT_MODE_ONE), plays past that duration, and 60 s later Media3 1.11's
  stuck-player check ("playing past its duration") stops the player with `ERROR_CODE_TIMEOUT`. The error is
  set only on the app side and is cleared about 20 ms later, when the playback thread confirms the stop. The
  Reconnector tried again only while an error was there, so one second later it found none and did nothing.
- **Live radio restarts with a new source** at the live point: the same list and station, given to the player
  again (`setMediaItems`). This happens after a failed connection, when the stream ends and repeats, and after
  a call. Seeking to the default position before `prepare()` was not run: the Media3 source shows it keeps the
  same source and so its old duration. A new source starts at the live point and has none. An episode is
  prepared again where it was.
- **Any stop while Rune wants to listen is tried again** (`RetryRules`, plain Kotlin, tested): idle, Play
  pressed, something in the player; with or without an error. The pauses are 1, 2, 5, 10, 20 and then every
  30 s, and start short again once there is sound. Stop, or another app taking the sound for good, ends the
  attempts. During a call Media3 holds the sound back without stopping, so nothing is tried.
- **The stuck-player check stays on.** It was right: the player was playing past an end that would never come.
  The wrong part was the duration, which the new source removes.
- **The log.** The Reconnector writes the error's code and cause class names, the player's state, position and
  duration, and each attempt to logcat (tag `RadioReconnect`), with no addresses or other personal data.

## 2026-12-29: frosted glass over the map
From Rune's plan after #33 (pull request H): the painted glass was too flat and dark beside his picture with
the turn window.
- **How.** The map page's map is drawn once for each frame into a graphics layer and from there, unchanged, to
  the screen (`ui/theme/GlassBackdrop.kt`). Each card over it draws that layer again in a layer of its own,
  moved to its place, blurred by 24 dp (`BlurEffect`), dimmed by a colour matrix and clipped to its shape, then
  its tint, light, streaks and edge (`Modifier.glass(behind = …)`). A card records this only when it or the
  map moves on the screen; the GPU then draws the map's new frames into it by itself. Standing still, the map
  page drew 2 frames in 20 s with the blur and 0 without. No new dependency. Nothing is drawn outside the
  cards, so the map, Google's logo and its copyright line are as before.
- **What can be recorded.** Google's map on the start page and the Navigation SDK's `NavigationView` both draw
  through a `GLTextureView` (seen in the view tree while guiding on the emulator), which a layer can record. A
  `SurfaceView` cannot. The launcher looks for one in its window after each layout; while one is shown, the
  cards are painted glass, and logcat says so (tag `Glass`).
- **When it is painted.** Below Android 12 (no `RenderEffect`), while a SurfaceView is shown, with Settings'
  "Glass: Painted", in Neutral and Sport (they have tiles, not glass) and where there is no map behind: the
  dock, the top bar and every card or alert on the other pages. "Glass: Blurred" is the default
  (`blurred_glass` in the settings, `GlobalSettings.blurredGlass`).
- **The colours.** A tint 70 % opaque over the blurred map, with its own colour for each kind of map. Over the
  dark map it runs from #3A5C76 at the top to #304F66 at the bottom: in Rune's picture the cards are lighter
  than the map, and Google's dark map (#133949 on the emulator) is lighter than the one in the picture, so a
  tint as dark as the picture's cards made them darker than the map. Over satellite it runs from #1F3750 to
  #1A2E3F, as there the blurred picture can be nearly white. A tint alone could not keep text at 7:1 over a
  light satellite picture between 65 and 75 %, so the map is also dimmed: its colour kept to 35 % and its light
  to 45 % on the dark map and 25 % on satellite. The dark map blurred is never light, as its white names and
  icons are small: in the middle of Trondheim its lightest was #455D89, where the blurred satellite picture
  reached #CDCED9 (emulator, measured with a blur of the same size). The cards are tested to be lighter than
  #133949 and the lightest streets show as soft light. Under an urgent alert the tint is the painted fill at
  92 %, so red and amber stand out as before.
- **The light** in the top left corner reaches a third of the card's width (it reached 60 dp), on the
  blurred and the painted glass. On the blurred glass it is #2C5372 at 70 %, clearly lighter than the middle;
  it cannot be lighter, or white text over the lightest streets falls under 7:1.
- **Contrast** (Rune: 7:1 for main text, 4.5:1 for secondary text; the rule "at least as good as the old card"
  is gone). Tested in every colour, inside the cards' padding, on the speed, radio and arrival cards, the alert
  banner and the turn window's size, with a streak at its brightest: the painted glass, and the blurred glass
  over the dark map up to #6A84B0 and over satellite up to white. On the map's glass the accent is used only
  for icons, the alert's bar and edges, never for text, so it is held to 3:1, as for anything that is not
  text; the map page's notice ("Waiting for the phone") is now in the text's colour, not the accent. The alert
  red (#FF3B30) cannot reach 4.5:1 there either, so an error notice is white with a red bar at its left, in a
  lighter red (`redOnGlass`, 3:1 where it is drawn).
- **Streaks** on the dock and the top bar are twice as bright as on the cards (`BarStreaks`).
- **The speed card's note** ("Unsure which road" and the like) is centred under the speed, 8 dp under km/h,
  and the speed shrinks before km/h is cut.
- **Frame times** on the emulator, 45 s on the map page each, median / 90th / 99th percentile, GPU in brackets:
  without a route, driving north, blurred 16 / 17 / 22 ms (13 / 14 / 18), 2.3 % janky; painted 16 / 17 / 17 ms
  (13 / 14 / 15), 2.1 %. With a route and the SDK's simulator, blurred 16 / 16 / 17 ms (14 / 14 / 15), 1.6 %;
  painted 16 / 16 / 18 ms (14 / 15 / 16), 1.5 %. The app's memory (PSS) was within the same range with and
  without (241 to 261 MB without a route, 282 to 307 MB with). Not yet measured on the XTRONS.
- **Over the speed limit** (Rune's review of #34) the speed card is like an urgent alert: the nearly opaque
  glass without the light, with a red edge, and the speed number in a lighter red. The sign's red (#D0101E)
  was about 1.85:1 on the blurred glass and 2.8:1 on the painted. Rune asked for about #FF453A; that reaches
  only 3.9:1 at the glass's lightest point (a streak at its brightest), so it is #FF645A, the nearest red that
  reaches 4.5:1 (4.66 painted, 4.54 blurred, in every colour, over the dark map and satellite;
  `SpeedCardLookTest`). The sign itself keeps the real sign red, and the home page's speed widget is unchanged.
- **The map's own round buttons** (layers, mute, open in Maps) and the layer choices have the cards' painted
  glass, its dark ring and thin edge in Elegance (dark as before in Neutral and Sport). They are painted, not
  blurred: they are part of the map that is recorded for the blur, so they cannot show it blurred behind them.
- **The accent at 3:1** for icons, bars and edges on the map's glass is approved by Rune.

## 2026-12-29: the turn window
Rune's plan B after the map start page (step 3 of the new look), in the glass of H.
- **When.** It opens when Google's distance to the next turn is 150 m or less (`TurnWindowMeters`). The rule
  has no memory: after a turn Google gives the next one, so the window stays when that is within 150 m too and
  closes when it is farther. It is gone when guidance stops, while Google finds a new route (the turn may be
  old), and when Google's last update is over 5 s old (`TurnDataOldMillis`; they come about once a second).
  It opens and closes without an animation.
- **Where.** In place of the radio card, from the arrival card's top to the radio card's bottom (x 739-997,
  y 83-491 on 1024 x 600; `withTurnWindow`, scaled as the rest of the page). The map's buttons stand in a column
  at its left, and the alerts and the map's padding end before them, so nothing covers an alert. The top bar
  leaves the turn out while the window shows it.
- **The drawing** is made from Google's `StepInfo.getManeuver()` (66 values in SDK 8.2.0, read from the SDK
  itself, `TurnWindow.kt`): turns at 45, 90 and 135 degrees, keep, forks, on and off ramps, merges, U-turns
  (clockwise is round to the right), roundabouts driven the way Google says with the exit at its angle, and a
  large icon for a ferry (boat or train) and the destination. Depart and name change are straight on. For
  UNKNOWN, or a value a later SDK adds, Google's own arrow is shown large. The junction's real shape from NVDB
  stays step 4.
- **Only the roads Google's manoeuvre says are there** (Rune's review of #35): Google gives only the way to
  go. A turn or an on-ramp shows the car's road up to the junction and the road to take, with no road straight
  on or opposite; a roundabout shows the ring, the way in and the exit to take. Keep, fork, off-ramp and merge
  show the other road too, as the manoeuvre itself says it is there. Real side roads come with NVDB in step 4.
- **The whole arrow inside.** The geometry is plain Kotlin (`TurnDrawing.kt`); the card only paints it. The
  arrow's ends stay the glow's half width (or, without glow, the head's corners) plus 2 px from every edge, and
  an arrow out to the side is shortened where the box ends. Tested for every shape Google's manoeuvres give,
  every roundabout exit both ways round and every lane arrow, in the picture with and without the lanes row,
  the small sign and the lanes (`TurnDrawingTest`, which failed before). A lane with a U-turn is drawn as one.
- **The head points the way out** (Rune's second review of #35): out along a roundabout's exit, straight up
  for straight on and a merge, straight down for a U-turn, else along the turn; it is not taken from the line's
  last points, which on the 48 dp sign were still the ring's arc (straight on, counterclockwise, pointed 81°
  off, up to the left). The small sign and a lane have their own ring, in the middle of the arrow's box and
  small enough that the way in and every exit have a straight part at least one arrow width long; a way back
  down (an off-ramp at -135°) bends higher where the box is too short below. Tested for every shape and
  roundabout exit both ways round, as picture, sign and lane: the head within 5° of the way out, on a straight
  last part along it (`TurnDrawingTest`, which failed before). A roundabout without a known exit is left out.
- **"Finding the route to …"** stands on the map buttons' painted glass in Elegance, like them.
- **The exit number** in a roundabout is Google's `StepInfo.getRoundaboutTurnNumber()`, shown only in a
  roundabout and only when Google gives one above 0.
- **Lanes** are Google's `StepInfo.getLanes()`, shown only when there are two or more, Google says to take some
  but not all, and every arrow is one the launcher knows.
- **The bar** is 0 at 150 m and full at the turn. It moves forward over a second to each new distance, so it
  is up to a second behind the car and never ahead; for a new turn it goes back at once.

## 2026-12-31: the car glides on the map

Rune saw the car jump forward on the map instead of gliding (reported 2026-12-31). Measured on
the emulator with a straight drive at 50 and 80 km/h, one fix a second, before the change: the camera stood
still in 21 to 31 % of frames, in runs of about 0.2 s every second (`camera.animate(..., 800)` eased to a stop
before the next fix) and then moved up to 1.5 times too fast; Google's My Location dot jumped once a fix, by
up to 45 px, and stood about 70 px from the camera's target, as it took its own position.
- **One smooth position for drawing only** (`SmoothPosition.kt`, plain Kotlin): between fixes the car goes on
  with the fix's speed, its change of speed and the bend it is in (from the heading before); a new fix is
  blended in over 1 s (`BlendMillis`, smoothstep), never jumped to. The speed sign, alerts, road matching and
  trips keep the real fixes.
- **No guessing for long:** carried on at most 2 s past the last fix, then slowed to a stop over 1 s, so a
  tunnel stops the car 2.5 s' way on. Not carried on without a speed, below 3 m/s (`HeadingFromSpeedMps`), with
  a heading over 30° unsure, a speed over 5 m/s unsure or a position rougher than 50 m. Standing still (under
  1 m/s) the car stays where it is while the fixes wander up to 10 m. A fix over 100 m away, or after 5 s
  without one, is moved to straight away. The heading is kept while slow, as before (`cameraHeading`), and
  blended the short way round through north.
- **The camera follows it frame by frame**, heading and tilt on the start page, north up in the widget; one
  frame loop for all fixes (started over for each, it lost a frame a second), only while the map is shown
  (`repeatOnLifecycle(STARTED)`), only while the drawn position changes, and the camera is moved only when it
  does. Standing still the start page draws 1 frame in 10 s (main: 10); with Settings over it, none.
- **The car's own arrow**, as Google's dot had a position of its own: 40 dp, in the theme's accent with a white
  edge and a light halo, lying on the road with the map's tilt, at the middle of the map inside its padding,
  which is the camera's target with and without tilt. A dot where no heading is known yet. Grey
  (`markerFresh`) when the last fix is over 4 s old (one missing fix does not grey it) or rougher than 50 m;
  the map's note says "uncertain" from 10 s as before.
- **60 updates a second, not 30:** on the emulator, 45 s at 80 km/h each, janky frames were 1.41 % (60/s) and
  1.25 % (30/s) with Blurred glass and 1.05 % and 1.09 % with Painted; the 99th percentile 48 and 32 ms Blurred,
  32 and 32 ms Painted. The app draws about 58 frames a second either way while the map moves, so 30 saves
  nothing and moves the car in steps twice as large. To be measured on the XTRONS.
- **After the change**, same drive: the camera stands still in 0 to 4 frames of 1 660 and moves the real
  distance each frame (median 0.22 m at 50 km/h, 0.37 m at 80 km/h); the larger steps are frames the emulator
  drew late, and right for the time that passed.
- **With a route** Google's navigation map moves its own marker and camera; not changed. It glides: in a
  15 s screen recording with the simulator the screen changed every frame (60 a second, no gap over 19 ms),
  against 52 a second with 15 gaps of up to 168 ms on the start page before this change and 59 a second with
  one gap of 50 ms after it.
- **Replayed with Rune's two drives of 2026-12-31** (the XTRONS's fixes, 55 min, in a JVM test, not in the repo):
  a GPS fix every second, with speed, heading and their accuracies; a straight-line guess from one fix lands
  within 3 m of the next in 99 % of cases. The car never stood still while moving nor jumped, at most 0.49 m a
  frame. Two things were changed after it. The head unit gives speeds up to 3.9 m/s unsure at 60 km/h, so the
  limit of 3 m/s stopped the carry for a second now and then; it is 5 m/s now (none over 5 while moving), as a
  speed 4 m/s off moves the guess at most 4 m before the next fix blends it out. And a fix not carried on
  while the car was (a poor heading, slowing below 3 m/s) pulled the car back along the road to the fix for a
  second; now it waits where it is drawn for the next fix, and only the part to the side is blended. Left: after
  a slow turn (around 3 m/s) the heading kept while slow swings to the real one over a second, as before.
