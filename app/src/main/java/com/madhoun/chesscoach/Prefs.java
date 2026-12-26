package com.madhoun.chesscoach;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String SHOW = "what", THINK = "think", LINES = "lines", SIDE = "plays", STYLE = "look", FLASH = "flash", TONE = "tone", AUTO = "auto", BOTTOM = "bottom", LEVEL = "level", ENGINE = "engine", X = "x", Y = "y";
    static final int[] MILLIS = {350, 900, 3000};

    static SharedPreferences of(Context c) { return c.getSharedPreferences("coach", Context.MODE_PRIVATE); }
    static int what(Context c) { return of(c).getInt(SHOW, 1); }       // 0 moves and threats, 1 moves only, 2 threats only, 3 hint
    /** What the analyst should answer: 0 moves, 1 threats, 2 hint. */
    static int show(Context c) { return Math.max(0, what(c) - 1); }
    /** Moves only with fast thinking skips the score and everything else. */
    static boolean quick(Context c) { return what(c) == 1 && of(c).getInt(THINK, 1) == 0; }
    static int millis(Context c) { return MILLIS[of(c).getInt(THINK, 1)]; }
    static int lines(Context c) { return of(c).getInt(LINES, 1) + 1; }
    static int side(Context c) { return of(c).getInt(SIDE, 0); }       // 0 the colour at the bottom, 1 white, 2 black
    static final int MIN = 400, MAX = 3200;                                        // full engine strength
    static int level(Context c) { return of(c).getInt(LEVEL, 1500); }  // 400 to 3100, or MAX
    static int engine(Context c) { return of(c).getInt(ENGINE, 0); }   // 0 automatic, 1 Maia, 2 Stockfish
    static int style(Context c) { return of(c).getInt(STYLE, 1); }     // 0 bold, 1 whisper
    static boolean flash(Context c) { return of(c).getInt(FLASH, 1) == 1; }   // whisper marks flash instead of sitting still
    static int tone(Context c) { return of(c).getInt(TONE, 1); }       // whisper strength: 0 faint, 1 soft, 2 clear
    static boolean auto(Context c) { return of(c).getBoolean(AUTO, true); }
}
