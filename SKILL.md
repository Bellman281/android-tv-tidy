---
name: android-tv-tidy
description: Use when someone wants their Android TV / Google TV (Sony BRAVIA etc.) found on the home network, cleaned of bloat and ads, made quieter on the network, or given a calm photo home screen and screensaver.
---

# Android TV tidy-up

The steps below take a cluttered smart TV to a calm one. The TV is found and controlled over the home network, unused apps are removed, the ad and recommendation rows are cleared, background reporting is switched off, the voice remote is fixed, and a small app of our own gives the TV a photo home screen and screensaver. It was first done on a Sony BRAVIA KE-65XH9077 (Android TV 10). Most of it works on any Android TV.

## Ground rules

- **Ask before removing anything.** List the apps in plain words (what each one is) and let the person choose. Keep the apps they use, the Play Store, Google account services and the TV's own control services.
- **Remove apps for this user only:** use `pm uninstall --user 0 <pkg>` or `pm disable-user --user 0 <pkg>`. Both can be undone with `cmd package install-existing <pkg>` or `pm enable <pkg>`.
- **Never type passwords or read them from a password manager.** If the Play Store asks for the Google password, the person types it on the TV, or uses "Try another way" so their phone confirms instead.
- **You cannot see the TV.** Read the screen before every OK press: `tv.py ui` (screen text) or `tv.py shot` (screenshot). A press of OK on the wrong screen can open a "Rent / Buy" page, start "Remove account", or similar.
- If a safety check blocks a step (for example building or installing an app yourself), do not work around it. Prepare everything and hand the person one command to run.

## 1. Find the TV and get control

1. Ask for the TV's IP address. It's on the TV under Settings → Network → (Wi-Fi) → IP address, or in the router's device list.
2. **Sony only, without ADB.** The REST API at `http://<ip>/sony/<service>` takes JSON-RPC `POST` bodies like `{"method":"getPowerStatus","id":1,"params":[],"version":"1.0"}`.
   - Model, power and app list need a key. The person sets it on the TV: Settings → Network → Home network → IP control → Authentication → **Normal and Pre-Shared Key**. Then send the header `X-Auth-PSK: <key>`.
   - Useful calls: `system/getSystemInformation`, `system/getNetworkSettings` (params `[{"netif":""}]`), `audio/getVolumeInformation`, `appControl/getApplicationList`, `appControl/setActiveApp` (params `[{"uri": <app uri>}]`).
   - From a browser pane, run `fetch()` inside a page on the TV's own address so it is same-origin.
3. **ADB, needed for removing apps and changing settings.**
   - The person enables it on the TV: Settings → System → About → press **Build** 7 times. Then Settings → System → Developer options → **ADB debugging** on. Sony calls it ADB debugging; other brands call it USB debugging.
   - Install `adb-shell` in a venv (see `scripts/tv.py`). It connects to `<ip>:5555`, and the TV shows "Allow ADB debugging?" once.
   - If the session's network cannot reach the home LAN, the person must allow it, or run the commands themselves.

## 2. Look before changing

- **All apps:** `pm list packages`. The user-facing ones: `appControl/getApplicationList`, or the launcher's Apps page.
- **Where an app came from:** `dumpsys package <pkg> | grep -E 'firstInstallTime|installerPackageName'`. Useful when the person doesn't recognise an app.
- **Data per app:** `dumpsys netstats detail`, summing `rb`+`tb` per `uid=` in the "UID stats" part, mapped to packages with `pm list packages -U`. Usually the video app is nearly all of it. The background noise is small.
- **Wi-Fi check:** time ten `getPowerStatus` calls. Readings of 15–25 ms on Wi-Fi are normal.

## 3. Clean up (with the person's choices)

- **Unused streaming apps.** Examples: `com.amazon.amazonvideo.livingroom`, `com.netflix.ninja`, `com.disney.disneyplus`, `com.hbo.hbonow`, `com.spotify.tv.android`, `com.tubitv`, `com.apple.atve.sony.appletv`, `com.google.android.videos` (Play Movies; it also feeds the "Top-selling movies" row).
- **Sony extras:** `com.sony.dtv.promos` (My BRAVIA ads), `com.sony.dtv.sonyselect`, `com.sony.dtv.livingfit` (Living Decor), `com.sony.dtv.calibrationmonitor` (Calman), `com.sony.dtv.ecodashboard`, `com.sony.dtv.smarthelp`, `com.sony.dtv.recapp` (USB recordings), `com.sony.dtv.osat.music`, `com.sony.dtv.smartmediaapp`, `com.vewd.core.integration.dia` (browser).
- **Background reporting, safe to disable:** `com.sonyericsson.idd.agent` (Sony usage data), `com.sony.dtv.sonybugreportsys`, `com.sony.dtv.sonyloglevelsettingsys`, `com.google.android.feedback`, `com.google.android.partnersetup`, `com.google.android.tvrecommendations`, `com.google.android.backdrop` (once you have your own screensaver).
- **Keep:** Google account services (`gms`, `gsf`), the Play Store, `com.sony.dtv.webapi.core` (the Sony control API), Chromecast (`mediashell`), and voice (`katniss`). Keep these unless the person says they never use them.
- **Home screen clutter:**
  - Settings → System → Home screen → Customise channels: **Play Next off**, promotional channels off, video and audio previews off.
  - The newer Google home has a **Shop** tab and server-fed rows. Settings → Apps → Android TV Home → **Uninstall updates** brings back the factory version without tabs. Then remove leftover rows on the home screen: move to the row's logo, press LEFT, then press the − button.
- **Play Store:** profile icon → Settings → Auto-update apps → **Don't auto-update apps**. Otherwise the new home comes back.
- **Voice search never worked?** The remote is probably only on infrared. Settings → Remotes & accessories → Remote control → **Connect via Bluetooth**. Hold VOL – and press the mic button for 3 s. Check that the remote appears under `dumpsys bluetooth_manager` "Bonded devices".

## 4. Calm home screen and screensaver (our own app, no ads)

`app/` holds the complete source: a DreamService (screensaver) and a HOME activity (launcher) in one APK, with no libraries and no Gradle.

1. Edit `TILES` in `HomeActivity.java` (only the apps the person uses). Set the weather location with `tv.py location "<city>"` after installing. It is stored only on the TV, never in the code or the repo.
2. The person runs `TV=<ip>:5555 bash build.sh` on their computer. It downloads Google's build-tools, platform-29 and platform-tools into `app/.sdk/`, then builds, signs, installs, sets the screensaver and sets the home activity. On macOS the platform-tools download is named `darwin`, not `macosx`. If `javac` is missing: `brew install openjdk@17`.
3. If Home still opens Google's launcher, run `pm disable-user --user 0 com.google.android.tvlauncher`. To undo: `pm enable com.google.android.tvlauncher`.
4. Pictures:
   - Wide calm photos, about 1920×1080 JPEG at roughly 300 KB. Use the person's own photos or generated ones; never pictures taken from Pinterest or other people's sites.
   - The ready-made set lives in `pictures/` (31 calm pictures, already sorted). Copy the whole tree with `tv.py pics pictures`. Copy single files with `tv.py put`, into `/sdcard/Android/data/com.omid.cozysaver/files/{morning,night}[/cloudy|/rain|/snow]/`.
   - About 9 clear plus 3 of each weather type for morning, and about 5 + 2–3 each for night, gives enough variety.
   - Soft, muted palettes (greens, soft blues, lavender) suit a living room. Show the person numbered contact sheets and let them choose.
5. Check the result with `tv.py shot` and send the person the screenshot.

## Before you finish: lock it back down

- **Turn ADB debugging off again** (Settings → System → Developer options). ADB still needs an approved key, but switched off is safer. Turn it on only for the next change.
- **Change or turn off the Sony IP-control key** if a short test key was used. Anyone on the home Wi-Fi who knows it can switch inputs, change the volume and launch apps.
- The ADB key `tv.py` makes lives in `~/.config/android-tv-tidy/` (private). Never share it. Delete it to forget the TV.
- Never put the TV's IP address, keys or screenshots that show account names into a public repo or chat.

## Lessons

- Plain `adb push` from `adb-shell` stalled on the Sony. Base64 chunks through `shell` (`tv.py put`) work.
- Opening Settings with `am start -a android.settings.SETTINGS` can resume a deep page. Run `am force-stop com.android.tv.settings` first.
- Removing Netflix or Play Movies does not remove their home-screen rows straight away. The factory launcher plus removing the row clears them.
- The person decides what counts as clutter: tabii, YouTube Music, local TV and so on differ per household. Ask, and keep what they use.
