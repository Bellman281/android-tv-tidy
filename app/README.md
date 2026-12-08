# Cozy Screensaver + Cozy Home (Android TV)

A tiny app with no ads. It has two parts:

- **Cozy Home** is a calm home screen. A photo fills the screen, a soft clock sits at the top left, and a few small app tiles sit at the bottom right. The tiles fade out after 8 seconds, and the first button press brings them back.
- **Cozy Screensaver** shows the same photos. Each one stays about a minute, fades slowly into the next and zooms in gently, with a small clock in the corner.

Which photos show depends on the time of day (morning 06:00-17:59, night otherwise) and the local weather (Open-Meteo, free, no key, checked every 30 min). The location is read from `location.txt` in the app's folder on the TV (`tv.py location "<city>"` writes it). Without it, only the clear pictures are used:

    /sdcard/Android/data/com.omid.cozysaver/files/
      morning/            clear-weather mornings (or morning/clear/)
      morning/cloudy/  morning/rain/  morning/snow/
      night/              clear-weather nights (or night/clear/)
      night/cloudy/    night/rain/    night/snow/

An empty weather folder falls back to the clear ones.

Change before building:
- the home tiles: `TILES` in `src/com/omid/cozysaver/HomeActivity.java` (label + package name)

Build and install (macOS or Linux; downloads Google's build tools into `.sdk/` on the first run):

    TV=192.168.1.50:5555 bash build.sh

The TV must have ADB debugging on. Tick "Always allow" on the TV's prompt and run the build again.
