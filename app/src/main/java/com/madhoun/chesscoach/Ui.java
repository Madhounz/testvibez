package com.madhoun.chesscoach;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.widget.TextView;

final class Ui {
    static final int INK = 0xFF14191D, CARD = 0xFF20282D, LINE = 0xFF39444A, IVORY = 0xFFF4ECDC, MUTED = 0xFFA9B4B5,
            BRASS = 0xFFE3AE55, BEST = 0xFF19C39C, ALT = 0xFF4C9BE8, THREAT = 0xFFFF5A48;

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static TextView button(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 14, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 44));
        t.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        paint(t, bg, fg);
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    static void paint(TextView t, int bg, int fg) {
        t.setTextColor(fg);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), round(bg, dp(t.getContext(), 12)), null));
    }
}
