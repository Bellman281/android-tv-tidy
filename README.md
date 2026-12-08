# android-tv-tidy

Make a cluttered Android TV calm again: no ad rows, no apps you never use, quiet in the background, and a photo home screen and screensaver that follow the time of day and the weather.

It's three things in one repo:

| | |
|---|---|
| `SKILL.md` | A Claude skill: the full step-by-step playbook. Add it to Claude and say "tidy up my Android TV". |
| `app/` | **Cozy Home + Cozy Screensaver**: a tiny ad-free app (one APK, no libraries) with a photo home screen with a few small tiles, and a slow cross-fading screensaver with a clock. |
| `pictures/` | 31 calm pictures, sorted into morning/night × clear/cloudy/rain/snow, ready to copy to the TV. |
| `scripts/tv.py` | A small Python helper that controls the TV over ADB: run commands, read the screen, take screenshots, copy pictures in. |

Built and tested on a Sony BRAVIA KE-65XH9077 (Android TV 10). Most of it works on any Android TV.

## Quick start

```bash
git clone https://github.com/Bellman281/android-tv-tidy.git
cd android-tv-tidy

# 1. on the TV: Settings > System > About > press "Build" 7 times,
#    then Settings > System > Developer options > ADB debugging ON

# 2. build + install the app (downloads Google's Android build tools into app/.sdk on the first run)
TV=192.168.1.50:5555 bash app/build.sh          # use your TV's IP

# 3. copy the pictures
python3 -m venv .venv && .venv/bin/pip install adb-shell rsa
TV=192.168.1.50 .venv/bin/python scripts/tv.py pics pictures
TV=192.168.1.50 .venv/bin/python scripts/tv.py location "Your City"   # for the weather pictures
```

Before building, set your apps for the home tiles (`TILES` in `app/src/com/omid/cozysaver/HomeActivity.java`). The weather location is not in the code: `tv.py location` stores it on the TV only.

## Security notes

- **The app** asks for one permission, `INTERNET`, used only to fetch the current weather from Open-Meteo (HTTPS, no account, no tracking). It reads pictures only from its own folder, and the screensaver service is bound with `BIND_DREAM_SERVICE`.
- **Signing:** `build.sh` makes a signing key with a random password on your computer, in `app/.sdk/` (gitignored, private permissions). Keys are never committed.
- **Downloads:** the build tools come over HTTPS from `dl.google.com`, Google's official Android repository.
- **ADB:** the TV trusts only keys you approve on screen. `tv.py` keeps its key in `~/.config/android-tv-tidy/` (private). **Turn ADB debugging off when you're done.**
- **Sony IP control:** if you set a pre-shared key, pick a real one, and turn IP control off when you don't need it.
- Removing apps uses `pm uninstall --user 0` / `pm disable-user`. Nothing is wiped from the system, and everything can be restored (`cmd package install-existing <pkg>`, `pm enable <pkg>`).

## Licence

Code: MIT (see `LICENSE`). Pictures: CC BY 4.0, generated for this project on our own GPU.
