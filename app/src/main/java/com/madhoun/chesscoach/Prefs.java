package com.madhoun.chesscoach;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String SHOW = "show", THINK = "think", LINES = "lines", SIDE = "plays", STYLE = "style", TONE = "tone", AUTO = "auto", BOTTOM = "bottom", X = "x", Y = "y";
    static final int[] MILLIS = {350, 900, 3000};

    static SharedPreferences of(Context c) { return c.getSharedPreferences("coach", Context.MODE_PRIVATE); }
    static int show(Context c) { return of(c).getInt(SHOW, 0); }       // 0 moves and threats, 1 threats only, 2 hint
    static int millis(Context c) { return MILLIS[of(c).getInt(THINK, 1)]; }
    static int lines(Context c) { return of(c).getInt(LINES, 1) + 1; }
    static int side(Context c) { return of(c).getInt(SIDE, 0); }       // 0 the colour at the bottom, 1 white, 2 black
    static int style(Context c) { return of(c).getInt(STYLE, 2); }     // 0 bold, 1 thin, 2 whisper
    static int tone(Context c) { return of(c).getInt(TONE, 1); }       // whisper strength: 0 faint, 1 soft, 2 clear
    static boolean auto(Context c) { return of(c).getBoolean(AUTO, true); }
}
