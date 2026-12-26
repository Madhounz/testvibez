package com.madhoun.chesscoach;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int CAPTURE = 7;
    private TextView start, status, help;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final int pad = Ui.dp(this, 22);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col);
        getWindow().setDecorFitsSystemWindows(false);
        col.setOnApplyWindowInsetsListener((v, in) -> {
            Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(pad, i.top + pad, pad, i.bottom + pad);
            return in;
        });

        col.addView(Ui.text(this, "Chess Coach", 32, Ui.IVORY, true));
        add(col, Ui.text(this, "Draws the best moves and the threats on top of your chess app.", 16, Ui.MUTED, false), 6);

        start = Ui.button(this, "", Ui.BRASS, Ui.INK);
        start.setTextSize(18);
        start.setMinHeight(Ui.dp(this, 60));
        start.setOnClickListener(v -> toggle());
        add(col, start, 26);
        status = Ui.text(this, "", 14, Ui.MUTED, false);
        add(col, status, 10);
        help = Ui.text(this, "Switch greyed out? Open app info, tap the three dots at the top, choose Allow restricted settings, then try again.", 14, Ui.BRASS, false);
        help.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        help.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        add(col, help, 2);

        strength(col);
        choice(col, "Engine", Prefs.ENGINE, 0, "Auto", "Maia", "Stockfish");
        add(col, Ui.text(this, "Maia learned from real players and makes human moves and human mistakes, from 400 to 1500. Stockfish covers 1320 to full power. Auto uses Maia up to 1500 and Stockfish above. Ratings are approximate.", 13, Ui.MUTED, false), 10);
        choice(col, "What to show", Prefs.SHOW, 1, "Both", "Moves only", "Threats only", "Hint");
        choice(col, "Look", Prefs.STYLE, 1, "Bold arrows", "Whisper");
        choice(col, "Whisper style", Prefs.FLASH, 1, "Classic", "Pulse");
        choice(col, "Whisper: how visible", Prefs.TONE, 1, "Faint", "Soft", "Clear");
        add(col, Ui.text(this, "Whisper marks the corners of two squares in the board\u2019s own colour. Your move is top right, a threat is bottom left.\n\nClassic keeps the marks still. Bracket: the piece to move. Folded corner: where it goes.\n\nPulse uses a smaller folded corner on both squares. They swell softly for a moment, piece first, then target, every five seconds, and rest almost unseen in between.\n\nHold the grey dot to see full arrows, tap it for the controls. Filled dot: your move is ready. Ring: thinking or waiting for the opponent. Cross: it can\u2019t see or read a board.", 13, Ui.MUTED, false), 10);
        choice(col, "Thinking time", Prefs.THINK, 1, "Fast", "Normal", "Deep");
        add(col, Ui.text(this, "Fast together with Moves only is the quickest: just the next move, no score.", 13, Ui.MUTED, false), 10);
        choice(col, "Moves to suggest", Prefs.LINES, 1, "1", "2", "3");
        choice(col, "I am playing", Prefs.SIDE, 0, "Bottom colour", "White", "Black");
        add(col, Ui.text(this, "Bottom colour is right for most apps. Pick White or Black only if your app does not turn the board for you. It goes back by itself when the board turns.", 13, Ui.MUTED, false), 10);

        add(col, legend(), 26);
        add(col, Ui.text(this, "Made for games against bots, puzzles and studying. Using an engine in games against other people is cheating and gets accounts banned.", 13, Ui.MUTED, false), 18);
        add(col, Ui.text(this, "Everything runs on your phone. No internet, no ads. Engines: Stockfish 16 and Maia (both GPL v3). Board reading model: fenshot (MIT).", 13, Ui.MUTED, false), 10);
        setContentView(sv);
    }

    private View legend() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        String[] t = {"Green arrow: best move", "Blue arrow: other good moves", "Red arrow: what your opponent wants"};
        int[] c = {Ui.BEST, Ui.ALT, Ui.THREAT};
        for (int i = 0; i < 3; i++) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(android.view.Gravity.CENTER_VERTICAL);
            View d = new View(this);
            d.setBackground(Ui.round(c[i], 99));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 6));
            p.rightMargin = Ui.dp(this, 12);
            r.addView(d, p);
            r.addView(Ui.text(this, t[i], 15, Ui.IVORY, false));
            r.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            l.addView(r);
        }
        return l;
    }

    private void add(LinearLayout col, View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = Ui.dp(this, top);
        col.addView(v, p);
    }

    private android.widget.SeekBar level;

    private void strength(LinearLayout col) {
        final TextView name = Ui.text(this, "", 20, Ui.IVORY, true), who = Ui.text(this, "", 14, Ui.MUTED, false);
        add(col, Ui.text(this, "Strength", 14, Ui.MUTED, true), 24);
        add(col, name, 6);
        add(col, who, 2);
        level = new android.widget.SeekBar(this);
        level.setMax((Prefs.MAX - Prefs.MIN) / 100);
        level.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.BRASS));
        level.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.BRASS));
        level.setPadding(Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14));
        level.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int v, boolean user) {
                int l = Prefs.MIN + v * 100;
                name.setText(l >= Prefs.MAX ? "Max" : "" + l);
                who.setText(Analyst.who(l, Prefs.engine(MainActivity.this)));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) {
                Prefs.of(MainActivity.this).edit().putInt(Prefs.LEVEL, Prefs.MIN + s.getProgress() * 100).apply();
                if (CoachService.live != null) CoachService.live.settingsChanged();
            }
        });
        name.setText("" + Prefs.MIN);
        who.setText(Analyst.who(Prefs.MIN, Prefs.engine(this)));
        level.setProgress((Prefs.level(this) - Prefs.MIN) / 100);
        add(col, level, 4);
    }

    private void showLevel() {
        int v = (Prefs.level(this) - Prefs.MIN) / 100;
        level.setProgress(v == 0 ? 1 : 0);      // forces the text to refresh
        level.setProgress(v);
    }

    private LinearLayout sideRow;

    private void choice(LinearLayout col, String title, final String key, int def, String... names) {
        add(col, Ui.text(this, title, 14, Ui.MUTED, true), 20);
        final LinearLayout row = new LinearLayout(this);
        row.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 14)));
        int m = Ui.dp(this, 3);
        row.setPadding(m, m, m, m);
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            TextView t = Ui.button(this, names[i], Ui.CARD, Ui.IVORY);
            t.setOnClickListener(v -> {
                Prefs.of(this).edit().putInt(key, n).putInt(Prefs.BOTTOM, key.equals(Prefs.SIDE) ? -1 : Prefs.of(this).getInt(Prefs.BOTTOM, -1)).apply();
                mark(row, n);
                if (key.equals(Prefs.ENGINE)) showLevel();
                if (CoachService.live != null) CoachService.live.settingsChanged();
            });
            row.addView(t, new LinearLayout.LayoutParams(0, -2, names[i].length() > 8 ? 1.4f : 1));
        }
        if (key.equals(Prefs.SIDE)) sideRow = row;
        mark(row, Prefs.of(this).getInt(key, def));
        add(col, row, 8);
    }

    private void mark(LinearLayout row, int on) {
        for (int i = 0; i < row.getChildCount(); i++) {
            row.getChildAt(i).setSelected(i == on);
            Ui.paint((TextView) row.getChildAt(i), i == on ? Ui.IVORY : Ui.CARD, i == on ? Ui.INK : Ui.IVORY);
        }
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        showLevel();
        if (sideRow != null) mark(sideRow, Prefs.side(this));
        boolean on = CoachService.live != null, ok = Settings.canDrawOverlays(this);
        start.setText(on ? "Stop coach" : ok ? "Start coach" : "Allow display over other apps");
        status.setText(on ? "Running. Open your chess app and the arrows appear by themselves."
                : ok ? "Android will ask to share your screen. Choose the entire screen, then open your chess app."
                : "One-time setup: find Chess Coach in the list, switch it on, then come back here.");
        help.setVisibility(ok ? View.GONE : View.VISIBLE);
    }

    private void toggle() {
        if (CoachService.live != null) { stopService(new Intent(this, CoachService.class)); start.postDelayed(this::refresh, 300); return; }
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0
                && !Prefs.of(this).getBoolean("askedNote", false)) {
            Prefs.of(this).edit().putBoolean("askedNote", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            return;
        }
        ask();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { ask(); }

    private void ask() {
        MediaProjectionManager m = getSystemService(MediaProjectionManager.class);
        startActivityForResult(Build.VERSION.SDK_INT >= 34
                ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : m.createScreenCaptureIntent(), CAPTURE);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != CAPTURE) return;
        if (res != RESULT_OK || data == null) {
            Toast.makeText(this, "The coach needs to see the screen to read the board.", Toast.LENGTH_LONG).show();
            return;
        }
        startForegroundService(new Intent(this, CoachService.class).putExtra("code", res).putExtra("data", data));
        Toast.makeText(this, "Coach is on. Open your chess app.", Toast.LENGTH_LONG).show();
        moveTaskToBack(true);
    }
}
