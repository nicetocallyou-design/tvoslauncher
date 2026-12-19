# Feature implementation report and limitations

**Verification status for every row: written, reviewed by reading, NOT compiled, NOT run on a device.**
"Verify" says how to confirm it once you have an APK. Categories follow your brief:
**A** fully inside a launcher, **B** needs a system permission or supported hardware, **C** needs an external service,
**D** Apple-only (not claimed).

| # | Feature | What it does | Cat. | Verify on the box |
|---|---|---|---|---|
| 1 | Hero carousel | Rotates up to 6 featured apps (now playing, recent, favorites, a video app) every 8 s, with dots; left on Play and right on More Info step manually; accent glow and background cross-fade follow the app; pauses while the buttons have focus | A | Watch it rotate; press left/right on the buttons |
| 1 | Dock, favorites, recents | Dock = favorites (or first 12 apps); hold OK or MENU for add, remove, move earlier/later, hide | A | Add a favorite and reorder it |
| 1 | Customizable home | Show or hide hero, dock and each row; reorder rows (Settings > Launcher Behavior) | A | Move "Your Apps" to the top |
| 1 | Continue Watching | Only from real media-session data: video-like session, known duration of 10+ min, watched 30+ s, under 95 %. Card shows the real title and progress bar. Needs media access | B | Play a movie in a video app that reports a session, pause, return Home |
| 2 | Control Center (MENU or the Control Center button) | Network and Bluetooth status with shortcuts to the system screens, real volume bar and mute, display mode with shortcut, sound output shortcut, sleep timer, screensaver start, system information, launcher settings, Now Playing, play/pause, search, profile switch | A / B | Open it, change volume, open each shortcut |
| 3 | Profiles | Name, avatar color, own favorites, hidden apps, wallpaper (incl. custom image), history, theme, scale, animation and section layout. Switch from the avatar button, Control Center or Settings | A | Create two profiles, give each different favorites and wallpaper |
| 4 | Screensaver | Starts after 1 to 30 min idle in the launcher, or from Control Center; cross-fade with slow zoom; clock option that moves each minute; any key closes it. Also installed as a system screensaver ("Glass Screensaver") for use outside the launcher | A / B | Preview from Settings; set idle to 1 min |
| 4 | Photo collections | Folders via the system picker (photos directly inside the folder) or gallery folders via storage permission | B | Add a USB folder |
| 5 | Search | Large D-pad keyboard (also accepts a physical keyboard); apps by name, package or category; category browsing; local videos, music and photos (storage permission); movie and TV details when you add a TMDB key; voice if the box has a speech recognizer | A / B / C | Search "you", a category, a file name |
| 6 | Now Playing | Title, artist, art, real position and duration, previous / play-pause / next when the app allows them, open app. Needs media access | B | Play something, open Now Playing |
| 7 | App library | Apps tab with filter chips (All, Favorites, Recent, each category, Hidden) and Refresh; details, uninstall shortcut, hide, reorder | A | Hide an app, find it under Hidden |
| 8 | Personalization | Dark, Pure Black and Light themes; interface size 85 to 130 %; animation intensity; wallpapers (6 original, Dynamic, custom); all per profile | A | Switch theme and size |
| 9 | Audio and display | Real volume and mute; audio output and display settings shortcuts; supported display modes with a launcher-window mode request; screen timeout (needs permission); keep-awake; sleep timer | A / B | Change volume; change timeout after granting permission |
| 10 | Remote | D-pad, OK, BACK, MENU, long press, search and voice keys; focus scale and ring on every control; focus returns to where it was after dialogs | A | Walk every screen with the remote only |

## Limitations (stated plainly)
- **Not built or tested.** No Android SDK was reachable here. Expect small compile or runtime fixes. Memory, frame rate and
  ARMv7 behavior are unmeasured; nothing in this repository claims a frame rate.
- **No real blur.** Glass is translucent panels with edges and shadows; real-time blur is too costly on ARMv7 GPUs.
- **Movies, TV shows, posters:** Android gives launchers no catalog. Rows list real apps. Metadata exists only in Search, and only
  with your own TMDB key (category C). Poster images are not loaded.
- **Continue Watching** appears only for apps that publish media sessions with a duration, and only while the launcher's
  media-access service has been enabled. It cannot resume inside the other app; it opens the app. If the app was killed
  during playback, the saved position is the last one reported (updated at least every 60 s while playing).
- **Sleep timer cannot power the box off.** It stops playback, then shows a black screen. Showing it over another app needs
  "display over other apps". HDMI-CEC power-off and true suspend need system permission.
- **Resolution:** only the launcher window can request a display mode; changing the HDMI output mode for the whole box is a
  system setting, so the app links to it. Wi-Fi and Bluetooth can not be switched from an app on Android 10+; the tiles show
  status and open the system screens. SSID is not shown (needs location permission).
- **Screen timeout** needs the special "modify system settings" permission (adb command in the README).
- **Screensaver photos:** real photography can not be bundled (size, licensing, no network assumption), so the built-in set is
  original landscapes drawn in code. Folder collections read the top level of the folder only. Remote air-mouse movement does not
  close the screensaver; any key or touch does.
- **Voice search** uses the box's own speech recognizer. If none is installed the Voice key is not shown.
- **Interface size** re-lays out the whole UI; on a 720p box at 213 dpi choose 85 % so the top bar fits.
- **Category D (Apple-only), not provided:** Apple ID and iCloud sign-in, AirPlay, HomeKit control, Siri, App Store, Apple TV+ and
  system-wide Continue Watching. The closest Android equivalents above are what exist.
