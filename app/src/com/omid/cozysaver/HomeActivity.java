package com.omid.cozysaver;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Cozy Home: a calm TV home screen. A morning or night photo fills the screen (same folders as the
 * screensaver), a soft clock sits top left, and a single row of big tiles sits at the bottom.
 */
public class HomeActivity extends Activity {
    private static final long BG_MS = 180_000;
    private static final long FADE_MS = 2_000;

    /** label, package (null = Android settings) */
    private static final String[][] TILES = {
            {"YouTube", "com.google.android.youtube.tv"},
            {"YouTube Music", "com.google.android.youtube.tvmusic"},
            {"Settings", null},
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ImageView[] bg = new ImageView[2];
    private Bitmap[] bgBmp = new Bitmap[2];
    private int front = 0;
    private TextView clock, date;
    private List<File> playlist = new ArrayList<>();
    private String playlistPart = "";
    private int index = 0;
    private LinearLayout row;
    private View shade;
    private boolean tilesShown = true;
    private static final long HIDE_MS = 8_000;

    private final Runnable hideTiles = new Runnable() {
        @Override public void run() {
            tilesShown = false;
            row.animate().alpha(0f).setDuration(800).start();
            shade.animate().alpha(0f).setDuration(800).start();
        }
    };

    private void showTiles() {
        tilesShown = true;
        row.animate().alpha(1f).setDuration(250).start();
        shade.animate().alpha(1f).setDuration(250).start();
        handler.removeCallbacks(hideTiles);
        handler.postDelayed(hideTiles, HIDE_MS);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        boolean wasHidden = !tilesShown;
        if (event.getAction() == KeyEvent.ACTION_DOWN) showTiles();
        if (wasHidden && event.getKeyCode() != KeyEvent.KEYCODE_HOME) return true; // wake only
        return super.dispatchKeyEvent(event);
    }

    private final Runnable nextBg = new Runnable() {
        @Override public void run() { showNextBackground(); handler.postDelayed(this, BG_MS); }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Date now = new Date();
            clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now));
            date.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now));
            handler.postDelayed(this, 15_000);
        }
    };

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        FrameLayout root = new FrameLayout(this);
        GradientDrawable fallback = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(196, 186, 222), Color.rgb(160, 190, 214), Color.rgb(176, 208, 190)});
        root.setBackground(fallback);

        for (int i = 0; i < 2; i++) {
            ImageView v = new ImageView(this);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setAlpha(0f);
            root.addView(v, new FrameLayout.LayoutParams(-1, -1));
            bg[i] = v;
        }

        // soft shade at the bottom so the tiles read well on any photo
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.argb(90, 0, 0, 0), Color.argb(0, 0, 0, 0)}));
        root.addView(shade, new FrameLayout.LayoutParams(-1, dp(130), Gravity.BOTTOM));
        this.shade = shade;

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        clock = text(40, Color.WHITE);
        date = text(14, Color.argb(220, 255, 255, 255));
        top.addView(clock);
        top.addView(date);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        tlp.setMargins(dp(48), dp(28), 0, 0);
        root.addView(top, tlp);

        row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        for (String[] t : TILES) {
            View tile = tile(t[0], t[1]);
            if (tile != null) row.addView(tile);
        }
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        rlp.setMargins(0, 0, dp(48), dp(28));
        root.addView(row, rlp);

        setContentView(root);
        if (row.getChildCount() > 0) row.getChildAt(0).requestFocus();
    }

    private TextView text(float sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setShadowLayer(10f, 0f, 0f, Color.argb(170, 0, 0, 0));
        return t;
    }

    private View tile(String label, final String pkg) {
        final PackageManager pm = getPackageManager();
        Drawable art = null;
        if (pkg != null) {
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                art = pm.getApplicationBanner(ai);
                if (art == null) art = pm.getApplicationIcon(ai);
            } catch (PackageManager.NameNotFoundException e) {
                return null; // app not on the TV: no tile
            }
        }

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setFocusable(true);
        box.setFocusableInTouchMode(true);
        box.setPadding(dp(5), dp(5), dp(5), dp(5));
        final GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(9));
        shape.setColor(Color.argb(70, 255, 255, 255));
        box.setBackground(shape);

        if (art != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(art);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            box.addView(img, new LinearLayout.LayoutParams(dp(76), dp(43)));
        } else {
            TextView gear = text(22, Color.WHITE);
            gear.setText("⚙");
            gear.setGravity(Gravity.CENTER);
            box.addView(gear, new LinearLayout.LayoutParams(dp(76), dp(43)));
        }

        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean has) {
                shape.setColor(has ? Color.argb(150, 255, 255, 255) : Color.argb(70, 255, 255, 255));
                shape.setStroke(has ? dp(2) : 0, Color.WHITE);
                v.animate().scaleX(has ? 1.12f : 1f).scaleY(has ? 1.12f : 1f).setDuration(150).start();
            }
        });
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { open(pkg); }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(7), 0, dp(7), 0);
        box.setLayoutParams(lp);
        return box;
    }

    private void open(String pkg) {
        Intent i;
        if (pkg == null) {
            i = new Intent(Settings.ACTION_SETTINGS);
        } else {
            PackageManager pm = getPackageManager();
            i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        }
        if (i == null) return;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (ActivityNotFoundException ignored) { }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true; // the home screen has nowhere to go back to
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacksAndMessages(null);
        handler.post(tick);
        handler.post(nextBg);
        showTiles();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacksAndMessages(null);
        super.onPause();
    }

    private void refreshPlaylist() {
        String key = Pictures.key(this);
        if (key.equals(playlistPart) && !playlist.isEmpty() && index < playlist.size()) return;
        List<File> files = Pictures.current(this);
        Collections.shuffle(files);
        playlist = files;
        playlistPart = key;
        index = 0;
    }

    private static Bitmap load(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int sample = 1;
        while (o.outWidth / (sample * 2) >= 1920 && o.outHeight / (sample * 2) >= 1080) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
    }

    private void showNextBackground() {
        refreshPlaylist();
        if (playlist.isEmpty()) return;
        Bitmap bmp = null;
        for (int tries = 0; tries < playlist.size() && bmp == null; tries++) {
            bmp = load(playlist.get(index % playlist.size()));
            index++;
        }
        if (bmp == null) return;
        int back = 1 - front;
        Bitmap old = bgBmp[back];
        bg[back].setImageBitmap(bmp);
        bgBmp[back] = bmp;
        if (old != null) old.recycle();
        ObjectAnimator.ofFloat(bg[back], "alpha", bg[back].getAlpha(), 1f).setDuration(FADE_MS).start();
        ObjectAnimator.ofFloat(bg[front], "alpha", bg[front].getAlpha(), 0f).setDuration(FADE_MS).start();
        front = back;
    }
}
