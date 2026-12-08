package com.omid.cozysaver;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which pictures to show now: by time of day and by the local weather (location from files/location.txt).
 *
 * Folders (in the app's own folder on the TV):
 *   morning/clear  morning/cloudy  morning/rain  morning/snow
 *   night/clear    night/cloudy    night/rain    night/snow
 * Pictures put straight into morning/ or night/ count as "clear".
 * If the folder for the current weather is empty, the clear pictures are used, then any picture of that part of day.
 */
final class Pictures {
    private Pictures() {}

    // The location lives on the TV, not in the code: files/location.txt holds "latitude,longitude"
    // (written by `tv.py location <city>`). Without it no weather is fetched and the clear pictures are used.
    private static final String WEATHER_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s&current=weather_code";
    private static volatile File locationFile;
    private static final long WEATHER_EVERY_MS = 30 * 60_000L;

    private static volatile String weather = "clear";
    private static volatile long weatherAt = 0;
    private static volatile boolean fetching = false;

    static String partOfDay() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return (h >= 6 && h < 18) ? "morning" : "night";
    }

    /** Current weather word; starts a background refresh when the last one is old. */
    static String weather() {
        if (locationFile == null || !locationFile.isFile()) return "clear";
        if (System.currentTimeMillis() - weatherAt > WEATHER_EVERY_MS && !fetching) {
            fetching = true;
            new Thread(new Runnable() {
                @Override public void run() {
                    try { weather = fromCode(fetchCode()); weatherAt = System.currentTimeMillis(); }
                    catch (Exception ignored) { weatherAt = System.currentTimeMillis() - WEATHER_EVERY_MS + 5 * 60_000L; }
                    finally { fetching = false; }
                }
            }).start();
        }
        return weather;
    }

    /** A key that changes when the pictures to show change. */
    static String key(Context ctx) {
        File base = ctx.getExternalFilesDir(null);
        if (base != null) locationFile = new File(base, "location.txt");
        return partOfDay() + "/" + weather();
    }

    static List<File> current(Context ctx) {
        File base = ctx.getExternalFilesDir(null);
        List<File> out = new ArrayList<>();
        if (base == null) return out;
        String part = partOfDay();
        File dir = new File(base, part);
        out.addAll(list(new File(dir, weather())));
        if (out.isEmpty()) { out.addAll(list(new File(dir, "clear"))); out.addAll(list(dir)); }
        if (out.isEmpty()) out.addAll(listDeep(dir));
        if (out.isEmpty()) out.addAll(listDeep(new File(base, part.equals("morning") ? "night" : "morning")));
        return out;
    }

    private static int fetchCode() throws Exception {
        String[] ll = readLocation();
        HttpURLConnection c = (HttpURLConnection) new URL(String.format(Locale.ROOT, WEATHER_URL, ll[0], ll[1])).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        try { String line; while ((line = r.readLine()) != null) sb.append(line); }
        finally { r.close(); c.disconnect(); }
        // the "current" object: ..."current":{"time":"...","interval":900,"weather_code":3}
        int at = sb.indexOf("\"current\"");
        Matcher m = Pattern.compile("\"weather_code\"\\s*:\\s*(\\d+)").matcher(at >= 0 ? sb.substring(at) : sb.toString());
        if (!m.find()) throw new IllegalStateException("no weather_code");
        return Integer.parseInt(m.group(1));
    }

    /** "lat,lon" from location.txt, checked to be two plain numbers. */
    private static String[] readLocation() throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(new java.io.FileInputStream(locationFile), "UTF-8"));
        String line;
        try { line = r.readLine(); } finally { r.close(); }
        String[] p = line == null ? new String[0] : line.trim().split("\\s*,\\s*");
        if (p.length != 2) throw new IllegalStateException("location.txt: expected lat,lon");
        double lat = Double.parseDouble(p[0]), lon = Double.parseDouble(p[1]);
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) throw new IllegalStateException("location out of range");
        return new String[]{String.format(Locale.ROOT, "%.2f", lat), String.format(Locale.ROOT, "%.2f", lon)};
    }

    /** WMO weather codes (Open-Meteo) to our four folders. */
    static String fromCode(int c) {
        if (c >= 71 && c <= 77 || c == 85 || c == 86) return "snow";
        if (c >= 51 && c <= 67 || c >= 80 && c <= 82 || c >= 95) return "rain";
        if (c == 2 || c == 3 || c == 45 || c == 48) return "cloudy";
        return "clear";
    }

    private static List<File> list(File dir) {
        List<File> out = new ArrayList<>();
        File[] fs = dir.listFiles();
        if (fs == null) return out;
        for (File f : fs) if (f.isFile() && isPicture(f)) out.add(f);
        return out;
    }

    private static List<File> listDeep(File dir) {
        List<File> out = new ArrayList<>();
        File[] fs = dir.listFiles();
        if (fs == null) return out;
        for (File f : fs) {
            if (f.isDirectory()) out.addAll(list(f));
            else if (isPicture(f)) out.add(f);
        }
        return out;
    }

    private static boolean isPicture(File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp");
    }
}
