package com.omid.cozysaver;

import android.animation.ObjectAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Cozy Screensaver: shows calm pictures that follow the time of day.
 * Pictures live in the app's own folder on the TV (no permission needed):
 *   /sdcard/Android/data/com.omid.cozysaver/files/morning/   used 06:00-17:59
 *   /sdcard/Android/data/com.omid.cozysaver/files/night/     used 18:00-05:59
 * Each picture stays about a minute, cross-fades into the next and drifts slowly (gentle zoom).
 * A small, soft clock sits in the lower right corner.
 */
public class CozyDream extends DreamService {
    private static final long SHOW_MS = 60_000;
    private static final long FADE_MS = 2_500;
    private static final int MORNING_FROM = 6, NIGHT_FROM = 18;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ImageView[] views;
    private int front = 0;
    private TextView clock;
    private List<File> playlist = new ArrayList<>();
    private String playlistPart = "";
    private int index = 0;
    private Bitmap[] shown = new Bitmap[2];

    private final Runnable next = new Runnable() {
        @Override public void run() {
            showNext();
            handler.postDelayed(this, SHOW_MS);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            handler.postDelayed(this, 15_000);
        }
    };

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        views = new ImageView[2];
        for (int i = 0; i < 2; i++) {
            ImageView v = new ImageView(this);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setAlpha(0f);
            root.addView(v, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            views[i] = v;
        }

        clock = new TextView(this);
        clock.setTextColor(Color.argb(200, 255, 255, 255));
        clock.setTextSize(34);
        clock.setShadowLayer(12f, 0f, 0f, Color.argb(160, 0, 0, 0));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, 64, 48);
        root.addView(clock, lp);

        setContentView(root);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        handler.post(tick);
        handler.post(next);
    }

    @Override
    public void onDreamingStopped() {
        handler.removeCallbacksAndMessages(null);
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        for (int i = 0; i < 2; i++) {
            if (shown[i] != null) { shown[i].recycle(); shown[i] = null; }
        }
        super.onDetachedFromWindow();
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

    private Bitmap load(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int sample = 1;
        while (o.outWidth / (sample * 2) >= 1920 && o.outHeight / (sample * 2) >= 1080) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
    }

    private void showNext() {
        refreshPlaylist();
        if (playlist.isEmpty()) return;
        Bitmap bmp = null;
        for (int tries = 0; tries < playlist.size() && bmp == null; tries++) {
            bmp = load(playlist.get(index % playlist.size()));
            index++;
        }
        if (bmp == null) return;

        int back = 1 - front;
        ImageView in = views[back];
        ImageView out = views[front];
        Bitmap old = shown[back];
        in.setImageBitmap(bmp);
        shown[back] = bmp;
        if (old != null) old.recycle();
        in.setScaleX(1.0f);
        in.setScaleY(1.0f);
        ObjectAnimator.ofFloat(in, "alpha", in.getAlpha(), 1f).setDuration(FADE_MS).start();
        ObjectAnimator.ofFloat(in, "scaleX", 1f, 1.07f).setDuration(SHOW_MS + FADE_MS).start();
        ObjectAnimator.ofFloat(in, "scaleY", 1f, 1.07f).setDuration(SHOW_MS + FADE_MS).start();
        ObjectAnimator.ofFloat(out, "alpha", out.getAlpha(), 0f).setDuration(FADE_MS).start();
        in.bringToFront();
        clock.bringToFront();
        front = back;
    }
}
