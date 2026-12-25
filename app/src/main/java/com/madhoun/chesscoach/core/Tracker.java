package com.madhoun.chesscoach.core;

/** Works out which side is at the bottom and whose turn it is, using the previous position and move highlights. */
public final class Tracker {
    static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
    public boolean whiteBottom = true;
    private boolean sideKnown, autoSide = true, flipped, flipBase;
    public Position last;

    public void forget() { last = null; sideKnown = false; flipped = false; }

    /** Corrects a wrong guess. Lasts until the board itself clearly turns around, for example in the next game. */
    public void flipSide() { flipped = !flipped; flipBase = autoSide; last = null; }

    /** forced: 0 automatic, 1 white at the bottom, 2 black at the bottom. Returns null when the read is not a real position. */
    public Position update(BoardReader.Read r, int forced) {
        autoSide = forced == 0 ? bottom(r.cells) : forced == 1;
        if (flipped && autoSide != flipBase) flipped = false;
        boolean wb = autoSide != flipped;
        if (wb != whiteBottom) last = null;
        whiteBottom = wb;
        Position p = Position.fromScreen(r.cells, wb);
        if (last != null && last.placement().equals(p.placement())) return last;

        Position tracked = null;
        if (last != null) {
            for (int m : last.legal()) { Position n = last.after(m); if (n.placement().equals(p.placement())) { tracked = n; break; } }
            if (tracked == null) outer:
                for (int m : last.legal()) {
                    Position a = last.after(m);
                    if (distance(a, p) > 4) continue;
                    for (int m2 : a.legal()) { Position n = a.after(m2); if (n.placement().equals(p.placement())) { tracked = n; break outer; } }
                }
        }
        if (tracked != null) return last = tracked;

        if (p.placement().equals(START)) p.white = true;
        else {
            int mover = mover(r);
            p.white = mover == 0 ? wb : mover < 0;      // unknown: assume it is the user's turn
        }
        if (!p.sane()) { p.white = !p.white; if (!p.sane()) return null; }
        return last = p;
    }

    public void flipTurn() {
        if (last == null) return;
        Position p = new Position(last);
        p.white = !p.white; p.ep = -1;
        if (p.sane()) last = p;
    }

    private static int distance(Position a, Position b) {
        int n = 0;
        for (int i = 0; i < 64; i++) if (a.b[i] != b.b[i]) n++;
        return n;
    }

    /** 1 white just moved, -1 black just moved, 0 unknown. A last move leaves one tinted empty square and one tinted piece. */
    static int mover(BoardReader.Read r) {
        int empty = 0, w = 0, b = 0;
        for (int i = 0; i < 64; i++) {
            if (!r.lit[i]) continue;
            if (r.cells[i] == '.') empty++; else if (r.cells[i] < 'a') w++; else b++;
        }
        if (empty < 1 || empty > 2 || w + b != 1) return 0;
        return w == 1 ? 1 : -1;
    }

    private boolean bottom(char[] c) {
        float ws = 0, bs = 0; int wn = 0, bn = 0;
        for (int i = 0; i < 64; i++) {
            if (c[i] == 'P') { ws += i >> 3; wn++; }
            if (c[i] == 'p') { bs += i >> 3; bn++; }
        }
        if (wn > 0 && bn > 0) {
            float d = ws / wn - bs / bn;
            // far advanced pawns can mislead late in a game, so a known side needs strong evidence to change
            if (Math.abs(d) > (sideKnown ? 2.5f : 0.2f)) { sideKnown = true; return d > 0; }
        }
        if (sideKnown) return autoSide;
        int wk = 0, bk = 0;
        for (int i = 0; i < 64; i++) { if (c[i] == 'K') wk = i >> 3; if (c[i] == 'k') bk = i >> 3; }
        return wk >= bk;
    }
}
