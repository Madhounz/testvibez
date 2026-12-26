package com.madhoun.chesscoach;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The small floating bar. Tap to open the controls, drag to move. */
@SuppressLint({"ViewConstructor", "ClickableViewAccessibility"})
final class Panel extends LinearLayout {
    interface Actions { void peek(boolean on); void opened(); void scan(); void auto(); void flip(); void turn(); void side(); void level(int step); void report(); void stop(); }

    private final TextView eval, title, detail, autoBtn, sideBtn, levelText;
    private final LinearLayout body;
    private final View dot;
    private final android.graphics.drawable.Drawable solid;
    private boolean quiet, busy = true, bad;
    final WindowManager.LayoutParams lp;
    private final WindowManager wm;
    private final int maxW, maxH;

    Panel(Context c, WindowManager wm, WindowManager.LayoutParams lp, int maxW, int maxH, Actions a) {
        super(c);
        this.wm = wm; this.lp = lp; this.maxW = maxW; this.maxH = maxH;
        setOrientation(VERTICAL);
        android.graphics.drawable.GradientDrawable bg = Ui.round(0xF514191D, Ui.dp(c, 22));
        bg.setStroke(Ui.dp(c, 1), Ui.LINE);
        setBackground(bg);
        solid = bg;
        int p = Ui.dp(c, 6);
        setPadding(p, p, p, p);

        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setMinimumHeight(Ui.dp(c, 36));
        eval = Ui.text(c, "", 14, Ui.INK, true);
        eval.setBackground(Ui.round(Ui.IVORY, Ui.dp(c, 14)));
        eval.setPadding(Ui.dp(c, 9), Ui.dp(c, 4), Ui.dp(c, 9), Ui.dp(c, 4));
        eval.setVisibility(GONE);
        title = Ui.text(c, "Starting", 15, Ui.IVORY, true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
        dot = new View(c) {
            final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas cv) {
                float r = getWidth() * .11f;
                p.setColor(0x669A9A9A);
                p.setStyle(busy ? android.graphics.Paint.Style.STROKE : android.graphics.Paint.Style.FILL);
                p.setStrokeWidth(r * .4f);
                if (bad) {                               // a small cross: it can't see or read a board
                    float x = getWidth() / 2f, y = getHeight() / 2f;
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setColor(0x99B0A080);
                    cv.drawLine(x - r, y - r, x + r, y + r, p);
                    cv.drawLine(x - r, y + r, x + r, y - r, p);
                    return;
                }
                cv.drawCircle(getWidth() / 2f, getHeight() / 2f, r, p);
            }
        };
        dot.setVisibility(GONE);
        dot.setContentDescription("Chess Coach");
        head.addView(dot, new LayoutParams(Ui.dp(c, 36), Ui.dp(c, 36)));
        head.addView(eval);
        head.addView(title);
        addView(head);

        body = new LinearLayout(c);
        body.setOrientation(VERTICAL);
        body.setVisibility(GONE);
        detail = Ui.text(c, "", 14, Ui.MUTED, false);
        detail.setPadding(Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 8));
        detail.setMaxWidth(Ui.dp(c, 270));
        body.addView(detail);
        LinearLayout lv = new LinearLayout(c);
        lv.setGravity(Gravity.CENTER);
        TextView less = btn("\u2212", () -> a.level(-100)), more = btn("+", () -> a.level(100));
        less.setContentDescription("Weaker"); more.setContentDescription("Stronger");
        less.setTextSize(20); more.setTextSize(20);
        levelText = Ui.text(c, "", 15, Ui.IVORY, true);
        levelText.setGravity(Gravity.CENTER);
        lv.addView(less, new LayoutParams(Ui.dp(c, 56), -2));
        lv.addView(levelText, new LayoutParams(Ui.dp(c, 150), -2));
        lv.addView(more, new LayoutParams(Ui.dp(c, 56), -2));
        body.addView(lv);
        autoBtn = btn("", a::auto);
        body.addView(row(btn("Scan now", a::scan), autoBtn));
        body.addView(row(btn("Switch turn", a::turn), btn("Flip board", a::flip)));
        sideBtn = btn("", a::side);
        body.addView(row(sideBtn, btn("Report problem", a::report)));
        body.addView(row(btn("Stop coach", a::stop)));
        addView(body);

        head.setOnTouchListener(new OnTouchListener() {
            float dx, dy; int ox, oy; boolean moved, held;
            final Runnable hold = () -> { held = true; a.peek(true); };
            final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: dx = e.getRawX(); dy = e.getRawY(); ox = lp.x; oy = lp.y; moved = held = false; if (quiet) postDelayed(hold, 230); return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!moved && Math.hypot(e.getRawX() - dx, e.getRawY() - dy) < slop) return true;
                        if (held) return true;
                        moved = true; removeCallbacks(hold);
                        place(ox + (int) (e.getRawX() - dx), oy + (int) (e.getRawY() - dy));
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                    case MotionEvent.ACTION_UP:
                        removeCallbacks(hold);
                        if (held) a.peek(false);
                        else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
                        else if (moved) Prefs.of(getContext()).edit().putInt(Prefs.X, lp.x).putInt(Prefs.Y, lp.y).apply();
                        else {
                            open(body.getVisibility() != VISIBLE);
                            if (body.getVisibility() == VISIBLE) a.opened();
                        }
                        return true;
                }
                return true;
            }
        });
    }

    void open(boolean on) { body.setVisibility(on ? VISIBLE : GONE); skin(); }

    /** Quiet: shrinks to a faint dot while closed. The dot is hollow while thinking and filled when advice is ready. */
    void quiet(boolean on) { quiet = on; skin(); }

    private void skin() {
        boolean small = quiet && body.getVisibility() != VISIBLE;
        setBackground(small ? null : solid);
        dot.setVisibility(small ? VISIBLE : GONE);
        title.setVisibility(small ? GONE : VISIBLE);
        eval.setVisibility(small || eval.getText().length() == 0 ? GONE : VISIBLE);
        dot.invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { post(() -> place(lp.x, lp.y)); }

    private void place(int x, int y) {
        lp.x = Math.max(0, Math.min(maxW - getWidth(), x));
        lp.y = Math.max(0, Math.min(maxH - getHeight(), y));
        if (isAttachedToWindow()) wm.updateViewLayout(this, lp);
    }

    private LinearLayout row(TextView... b) {
        LinearLayout r = new LinearLayout(getContext());
        for (TextView t : b) {
            LayoutParams p = new LayoutParams(Ui.dp(getContext(), b.length == 1 ? 262 : 128), -2);
            int m = Ui.dp(getContext(), 3);
            p.setMargins(m, m, m, m);
            r.addView(t, p);
        }
        return r;
    }

    private TextView btn(String s, Runnable r) {
        TextView t = Ui.button(getContext(), s, Ui.CARD, Ui.IVORY);
        t.setOnClickListener(v -> r.run());
        return t;
    }

    void level(int v) { levelText.setText(v >= Prefs.MAX ? "Level: Max" : "Level: " + v); }

    void side(boolean white) { sideBtn.setText(white ? "I play: White" : "I play: Black"); }

    void auto(boolean on) {
        autoBtn.setText(on ? "Auto: on" : "Auto: off");
        Ui.paint(autoBtn, on ? Ui.BEST : Ui.CARD, on ? Ui.INK : Ui.IVORY);
    }

    String summary() { return (eval.getText() + " " + title.getText()).trim(); }

    void show(String ev, String t, String d, boolean bad) {
        this.bad = bad;
        eval.setText(ev == null ? "" : ev);
        busy = ev == null || t.equals("Their turn");
        title.setText(t);
        detail.setText(d == null ? "" : d);
        detail.setVisibility(d == null || d.isEmpty() ? GONE : VISIBLE);
        skin();
    }

    Rect rect() { return new Rect(lp.x, lp.y, lp.x + getWidth(), lp.y + getHeight()); }
}
