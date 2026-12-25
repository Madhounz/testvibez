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
    interface Actions { void opened(); void scan(); void auto(); void flip(); void turn(); void stop(); }

    private final TextView eval, title, detail, autoBtn;
    private final LinearLayout body;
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
        autoBtn = btn("", a::auto);
        body.addView(row(btn("Scan now", a::scan), autoBtn));
        body.addView(row(btn("Switch turn", a::turn), btn("Flip side", a::flip)));
        body.addView(row(btn("Stop coach", a::stop)));
        addView(body);

        head.setOnTouchListener(new OnTouchListener() {
            float dx, dy; int ox, oy; boolean moved;
            final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: dx = e.getRawX(); dy = e.getRawY(); ox = lp.x; oy = lp.y; moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!moved && Math.hypot(e.getRawX() - dx, e.getRawY() - dy) < slop) return true;
                        moved = true;
                        place(ox + (int) (e.getRawX() - dx), oy + (int) (e.getRawY() - dy));
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) Prefs.of(getContext()).edit().putInt(Prefs.X, lp.x).putInt(Prefs.Y, lp.y).apply();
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

    void open(boolean on) { body.setVisibility(on ? VISIBLE : GONE); }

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

    void auto(boolean on) {
        autoBtn.setText(on ? "Auto: on" : "Auto: off");
        Ui.paint(autoBtn, on ? Ui.BEST : Ui.CARD, on ? Ui.INK : Ui.IVORY);
    }

    void show(String ev, String t, String d) {
        eval.setVisibility(ev == null ? GONE : VISIBLE);
        if (ev != null) eval.setText(ev);
        title.setText(t);
        detail.setText(d == null ? "" : d);
        detail.setVisibility(d == null || d.isEmpty() ? GONE : VISIBLE);
    }

    Rect rect() { return new Rect(lp.x, lp.y, lp.x + getWidth(), lp.y + getHeight()); }
}
