package com.madhoun.chesscoach;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowManager;
import com.madhoun.chesscoach.core.BoardFinder;
import com.madhoun.chesscoach.core.BoardReader;
import com.madhoun.chesscoach.core.Engine;
import com.madhoun.chesscoach.core.Frame;
import com.madhoun.chesscoach.core.Maia;
import com.madhoun.chesscoach.core.Position;
import com.madhoun.chesscoach.core.TileNet;
import com.madhoun.chesscoach.core.Tracker;
import java.util.Collections;
import java.util.List;

public class CoachService extends Service implements Panel.Actions {
    static final String TAG = "ChessCoach";
    static volatile CoachService live;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private MediaProjection projection;
    private volatile Capture capture;
    private Panel panel;
    private ArrowView arrows;
    private WindowManager.LayoutParams arrowLp;
    private int screenW, screenH;
    private float scale;                       // captured pixels per screen pixel
    private Thread worker;

    private volatile boolean running, scanNow, auto, flipSide, flipTurn, fresh, peeking;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent in, int flags, int id) {
        if (in == null || "stop".equals(in.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (running) return START_NOT_STICKY;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("coach", "Coach running", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, CoachService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "coach")
                .setSmallIcon(R.drawable.ic_note).setContentTitle("Chess Coach is watching the board")
                .setContentText("Tap for settings").setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build()).build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        projection = getSystemService(MediaProjectionManager.class).getMediaProjection(in.getIntExtra("code", 0), in.getParcelableExtra("data"));
        if (projection == null) { stopSelf(); return START_NOT_STICKY; }
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopSelf(); }
        }, ui);

        Display d = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        wm = createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null).getSystemService(WindowManager.class);
        Rect b = wm.getMaximumWindowMetrics().getBounds();
        screenW = b.width(); screenH = b.height();
        scale = Math.min(1f, 720f / Math.min(screenW, screenH));
        capture = new Capture(projection, Math.round(screenW * scale), Math.round(screenH * scale), getResources().getDisplayMetrics().densityDpi);

        auto = Prefs.auto(this);
        arrows = new ArrowView(this);
        arrowLp = params(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        arrowLp.width = arrowLp.height = 1;
        // Android blocks taps that pass through an overlay more opaque than 80%
        arrowLp.alpha = 0.79f;
        wm.addView(arrows, arrowLp);
        WindowManager.LayoutParams p = params(0);
        p.width = p.height = WindowManager.LayoutParams.WRAP_CONTENT;
        p.x = Prefs.of(this).getInt(Prefs.X, Ui.dp(this, 90));
        p.y = Prefs.of(this).getInt(Prefs.Y, Ui.dp(this, 44));
        panel = new Panel(this, wm, p, screenW, screenH, this);
        panel.auto(auto);
        panel.side(Prefs.side(this) != 2);
        restyle();
        wm.addView(panel, p);

        running = true;
        live = this;
        worker = new Thread(this::work, "coach");
        worker.start();
        return START_NOT_STICKY;
    }

    private WindowManager.LayoutParams params(int extra) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams();
        p.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        p.format = PixelFormat.TRANSLUCENT;
        p.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | extra;
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.setFitInsetsTypes(0);
        return p;
    }

    // --- buttons -------------------------------------------------------------------------------
    @Override public void peek(boolean on) {
        if (on) { peeking = true; arrows.peek(true); return; }
        arrows.peek(false);
        // let the clean picture reach the capture before the loop compares again
        ui.postDelayed(() -> peeking = false, 250);
    }
    private void restyle() {
        arrows.look(Prefs.style(this), Prefs.flash(this), Prefs.tone(this), null);
        panel.quiet(Prefs.style(this) == ArrowView.WHISPER);
        panel.level(Prefs.level(this));
    }
    @Override public void opened() { if (!auto) scanNow = true; }
    @Override public void scan() { scanNow = true; panel.open(false); }
    @Override public void auto() {
        auto = !auto;
        Prefs.of(this).edit().putBoolean(Prefs.AUTO, auto).apply();
        panel.auto(auto);
        if (auto) scanNow = true;
    }
    @Override public void flip() {
        flipSide = true; scanNow = true;
    }
    @Override public void level(int step) {
        int v = Math.max(Prefs.MIN, Math.min(Prefs.MAX, Prefs.level(this) + step));
        Prefs.of(this).edit().putInt(Prefs.LEVEL, v).apply();
        settingsChanged();
    }
    private Maia maia;
    /** Loads the network for a level when it is first needed. Only one is kept in memory. */
    private Maia human(int level) throws java.io.IOException {
        int l = Maia.net(level);
        if (maia == null || maia.level != l) maia = new Maia(l, new java.io.BufferedInputStream(getAssets().open("maia-" + l + ".bin")));
        return maia;
    }
    @Override public void side() {
        Prefs.of(this).edit().putInt(Prefs.SIDE, tracker.userWhite ? 2 : 1).putInt(Prefs.BOTTOM, tracker.whiteBottom ? 1 : 0).apply();
        panel.side(!tracker.userWhite);
        fresh = true; scanNow = true;
    }
    @Override public void turn() { flipTurn = true; scanNow = true; }
    @Override public void stop() { stopSelf(); }
    void settingsChanged() { restyle(); fresh = true; scanNow = true; }

    // --- the loop ------------------------------------------------------------------------------
    private final Tracker tracker = new Tracker();

    private void work() {
        Engine engine = null;
        BoardReader reader = null;
        try {
            say(null, "Loading engine", null);
            int cores = Runtime.getRuntime().availableProcessors();
            reader = new BoardReader(new TileNet(getAssets().open("tiles.bin")), Math.max(2, Math.min(6, cores - 2)));
            engine = startEngine();
            int trouble = 0, cut = 0;
            BoardFinder.Box box = null;
            byte[] seen = null;                  // how the board looked with our arrows on it
            String shown = null;                 // position the current advice belongs to
            Analyst.Advice advice = null;
            int again = 0;
            say(null, "Looking for a board", "Open a game in your chess app.");

            while (running) {
              try {
                if (peeking) { nap(60); continue; }
                boolean asked = scanNow;
                scanNow = false;
                if (!asked && seen != null && box != null) {
                    // whisper marks sit in the corners, too small to count as a change, even while they flash
                    byte[] now = capture.print(box);
                    if (now == null || BoardReader.changed(seen, now, null) == 0) { nap(120); continue; }
                    seen = null;
                    draw(null, null);
                }
                if (!asked && !auto) {
                    if (advice != null) { advice = null; shown = null; say(null, "Tap to scan", null); }
                    nap(120); continue;
                }

                // look at the board without our own drawings on it, once pieces stopped moving
                draw(null, null);
                boolean hid = box != null && covers(box);
                if (hid) fade(0f);
                nap(90);
                if (box != null) {
                    byte[] a = capture.print(box);
                    for (int i = 0; i < 12 && running && a != null; i++) {
                        nap(90);
                        byte[] c = capture.print(box);
                        boolean calm = c != null && BoardReader.changed(a, c, null) == 0;
                        a = c;
                        if (calm) break;
                    }
                }
                Frame f = capture.grab();
                if (f == null) { if (hid) fade(1f); nap(200); continue; }
                long t0 = System.nanoTime();
                if (box == null || !BoardFinder.still(f, box)) {
                    BoardFinder.Box nb = BoardFinder.find(f);
                    if (nb == null || box == null || Math.abs(nb.x - box.x) + Math.abs(nb.y - box.y) > 8) { shown = null; }
                    box = nb;
                    if (box != null && !hid && covers(box)) { fade(0f); hid = true; nap(120); f = capture.grab(); }
                }
                if (box == null) {
                    if (hid) fade(1f);
                    advice = null;
                    say(null, "Looking for a board", "Open a game in your chess app.", true);
                    nap(700);
                    continue;
                }
                BoardReader.Read r = reader.read(f, box);
                byte[] clean = BoardReader.print(f, box);
                final int[] tones = BoardReader.squares(f, box);
                if (hid) fade(1f);
                if (flipSide) { flipSide = false; tracker.flipSide(); }
                int unsure = 0;
                for (float c : r.conf) if (c < 0.55f) unsure++;
                Position p = unsure > 4 ? null : tracker.update(r, Prefs.side(this));
                if (p != null && Prefs.side(this) != 0) {
                    // a colour picked by hand belongs to the way the board was turned back then
                    int was = Prefs.of(this).getInt(Prefs.BOTTOM, -1), is = tracker.whiteBottom ? 1 : 0;
                    if (was < 0) Prefs.of(this).edit().putInt(Prefs.BOTTOM, is).apply();
                    else if (was != is) {
                        Prefs.of(this).edit().putInt(Prefs.SIDE, 0).apply();
                        tracker.last = null;
                        p = tracker.update(r, 0);
                    }
                }
                final boolean me = tracker.userWhite;
                ui.post(() -> panel.side(me));
                if (flipTurn) { flipTurn = false; tracker.flipTurn(); p = tracker.last; }
                long t1 = System.nanoTime();
                if (p == null) {
                    advice = null; shown = null;
                    if (again++ < 2) { nap(400); continue; }     // likely a piece in mid air
                    again = 0;
                    say(null, "Can't read this position", "Try a flat 2D piece set in your chess app, or tap Scan now.", true);
                    seen = clean;
                    continue;
                }
                String fen = p.fen(), key = fen + tracker.whiteBottom + tracker.userWhite + (Prefs.quick(this));
                Log.i(TAG, "READ " + fen + " bottom=" + (tracker.whiteBottom ? "w" : "b") + " me=" + (tracker.userWhite ? "w" : "b") + " min=" + r.minConf + " ms=" + (t1 - t0) / 1000000
                        + " box=" + box.x / scale + "," + box.y / scale + "," + box.size / scale);
                if (fresh || !key.equals(shown) || advice == null) {
                    fresh = false;
                    say(null, "Thinking", null);
                    final byte[] base = clean; final BoardFinder.Box bx = box;
                    final boolean over = covers(box);
                    // Android may end helper programs in the background, so make sure it is still there
                    if (!engine.alive()) { Log.w(TAG, "engine was gone, starting it again"); engine.close(); engine = startEngine(); }
                    final boolean stubborn = cut >= 3;   // something on the board keeps moving, finish anyway
                    final Engine.Abort abort = () -> {
                        if (!running || scanNow) return true;
                        if (over || stubborn) return false;
                        byte[] n = capture.print(bx);
                        return n != null && BoardReader.changed(base, n, null) > 0;
                    };
                    Analyst.Advice next = Prefs.quick(this)
                            ? Analyst.lite(engine, this::human, Prefs.level(this), Prefs.engine(this), p, tracker.whiteBottom, tracker.userWhite, abort)
                            : Analyst.of(engine, this::human, Prefs.level(this), Prefs.engine(this), Prefs.what(this) != 1, p, tracker.whiteBottom, tracker.userWhite, Prefs.show(this), Prefs.lines(this), Prefs.millis(this), abort);
                    if (next == null) { cut++; advice = null; shown = null; continue; }
                    cut = 0; trouble = 0;
                    advice = next; shown = key;
                    Log.i(TAG, "ADVICE " + advice.eval + " | " + advice.title + " | " + advice.detail.replace('\n', '/') + " ms=" + (System.nanoTime() - t1) / 1000000);
                }
                say(advice.eval, advice.title, advice.detail);
                ui.post(() -> arrows.look(Prefs.style(this), Prefs.flash(this), Prefs.tone(this), tones));
                draw(box, advice.marks);
                nap(200);
                while (peeking) nap(60);
                seen = capture.print(box);
                // did a move slip in while the arrows were being drawn?
                if (seen != null && BoardReader.changed(clean, seen, touched(box, advice.marks)) > 0 && again++ < 2) seen = null;
                else again = 0;
              } catch (java.io.IOException | RuntimeException e) {
                // one bad moment must not end the coach: clean up, start a new engine and look again
                Log.e(TAG, "recovering", e);
                if (!running) break;
                problem = e.toString();
                fade(1f);
                box = null; seen = null; shown = null; advice = null; cut = 0;
                tracker.forget();
                engine.close();
                if (++trouble > 5) say(null, "Trouble, still trying", "" + e.getMessage(), true);
                nap(Math.min(5000, 300 * trouble));
                try { engine = startEngine(); } catch (java.io.IOException x) { Log.e(TAG, "engine", x); }
              }
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable e) {
            Log.e(TAG, "coach stopped", e);
            if (running) say(null, "Something broke", "Stop the coach and start it again. (" + e.getMessage() + ")", true);
        } finally {
            if (engine != null) engine.close();
            if (reader != null) reader.close();
        }
    }

    private volatile String problem = "none";

    private Engine startEngine() throws java.io.IOException {
        int cores = Runtime.getRuntime().availableProcessors();
        return new Engine(Math.max(1, Math.min(2, cores / 2)), getApplicationInfo().nativeLibraryDir + "/libstockfish.so");
    }

    /** Saves what the coach sees and thinks as one picture in the gallery. Nothing is sent anywhere. */
    @Override public void report() {
        panel.open(false);
        final String text = "Chess Coach " + BuildInfo.version(this) + "  |  " + android.os.Build.MODEL + ", Android " + android.os.Build.VERSION.RELEASE
                + "\nSays: " + panel.summary()
                + "\nPosition: " + (tracker.last == null ? "none" : tracker.last.fen())
                + "\nBottom: " + (tracker.whiteBottom ? "white" : "black") + "  I play: " + (tracker.userWhite ? "white" : "black")
                + "  Show: " + Prefs.what(this) + "  Look: " + Prefs.style(this) + "/" + Prefs.flash(this) + "/" + Prefs.tone(this)
                + "  Level: " + Prefs.level(this) + "  Auto: " + auto + "\nLast problem: " + problem;
        ui.postDelayed(() -> new Thread(() -> {
            String done;
            try { Report.save(this, capture.grab(), text); done = "Saved in your gallery, album ChessCoach"; }
            catch (Exception e) { Log.e(TAG, "report", e); done = "Could not save: " + e.getMessage(); }
            final String d = done;
            ui.post(() -> android.widget.Toast.makeText(this, d, android.widget.Toast.LENGTH_LONG).show());
        }).start(), 500);
    }

    private void nap(long ms) throws InterruptedException {
        for (long left = ms; left > 0 && running; left -= 60) Thread.sleep(Math.min(60, left));
        if (!running) throw new InterruptedException();
    }

    private Rect onScreen(BoardFinder.Box b) {
        return new Rect(Math.round(b.x / scale), Math.round(b.y / scale), Math.round((b.x + b.size) / scale), Math.round((b.y + b.size) / scale));
    }

    private boolean covers(BoardFinder.Box b) { return Rect.intersects(onScreen(b), panel.rect()); }

    /** Squares our arrows or the floating bar sit on, which are expected to look different. */
    private boolean[] touched(BoardFinder.Box b, List<ArrowView.Mark> marks) {
        boolean[] t = new boolean[64];
        for (ArrowView.Mark m : marks) {
            t[m.from] = true;
            if (m.to < 0) continue;
            for (int i = 0; i <= 40; i++) for (int j = 0; j < 9; j++) {
                double x = m.from % 8 + .5 + (m.to % 8 - m.from % 8) * i / 40.0 + (j % 3 - 1) * .32, y = m.from / 8 + .5 + (m.to / 8 - m.from / 8) * i / 40.0 + (j / 3 - 1) * .32;
                if (x >= 0 && y >= 0 && x < 8 && y < 8) t[(int) y * 8 + (int) x] = true;
            }
        }
        Rect s = onScreen(b), p = panel.rect();
        for (int i = 0; i < 64; i++) {
            float c = s.width() / 8f;
            if (Rect.intersects(p, new Rect((int) (s.left + i % 8 * c), (int) (s.top + i / 8 * c), (int) (s.left + (i % 8 + 1) * c), (int) (s.top + (i / 8 + 1) * c)))) t[i] = true;
        }
        return t;
    }

    private void say(String ev, String t, String d) { say(ev, t, d, false); }
    private void say(String ev, String t, String d, boolean bad) { ui.post(() -> { if (running) panel.show(ev, t, d, bad); }); }

    private void fade(float a) { ui.post(() -> { if (running) panel.setAlpha(a); }); }

    private void draw(BoardFinder.Box box, List<ArrowView.Mark> marks) {
        final Rect r = box == null ? null : onScreen(box);
        ui.post(() -> {
            if (!running) return;
            if (r == null) { arrows.set(Collections.emptyList()); return; }
            if (arrowLp.x != r.left || arrowLp.y != r.top || arrowLp.width != r.width()) {
                arrowLp.x = r.left; arrowLp.y = r.top; arrowLp.width = arrowLp.height = r.width();
                wm.updateViewLayout(arrows, arrowLp);
            }
            arrows.set(marks);
        });
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (running) draw(null, null);
    }

    @Override public void onDestroy() {
        running = false;
        live = null;
        if (worker != null) { worker.interrupt(); try { worker.join(1500); } catch (InterruptedException ignored) { } }
        if (panel != null) wm.removeView(panel);
        if (arrows != null) wm.removeView(arrows);
        if (capture != null) capture.close();
        if (projection != null) projection.stop();
        super.onDestroy();
    }
}
