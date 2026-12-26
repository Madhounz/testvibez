package com.madhoun.chesscoach.core;

/** Works out which side is at the bottom and whose turn it is, using the previous position and move highlights. */
public final class Tracker {
    static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR";
    /** How the board is drawn. Always read from the board itself. */
    public boolean whiteBottom = true;
    /** Which colour the user plays. Usually the bottom one, but some apps never turn the board. */
    public boolean userWhite = true;
    private boolean sideKnown, autoSide = true, flipped, flipBase;
    public Position last;
    private int budget;
    private boolean byHand;                              // the user corrected the turn of this position

    public void forget() { last = null; sideKnown = false; flipped = false; }

    /** Corrects a wrong guess. Lasts until the board itself clearly turns around, for example in the next game. */
    public void flipSide() { flipped = !flipped; flipBase = autoSide; last = null; }

    /** plays: 0 the colour at the bottom, 1 white, 2 black. Returns null when the read is not a real position. */
    public Position update(BoardReader.Read r, int plays) {
        autoSide = bottom(r.cells);
        if (flipped && autoSide != flipBase) flipped = false;
        boolean wb = autoSide != flipped;
        if (wb != whiteBottom) last = null;
        whiteBottom = wb;
        userWhite = plays == 0 ? wb : plays == 1;
        Position p = Position.fromScreen(r.cells, wb);
        if (last != null && last.placement().equals(p.placement())) {
            // same pieces, but the tinted last move may show that the turn was wrong or has changed, as after a takeback
            int m = mover(r);
            if (!byHand && m != 0 && last.white != (m < 0) && !p.placement().equals(START)) {
                Position q = new Position(last);
                q.white = !q.white; q.ep = -1; q.prev = null;
                if (q.sane()) last = q;
            }
            return last;
        }
        byHand = false;

        if (last != null) {
            // replay the one to four moves that lead here, which settles whose turn it is
            budget = 6000;
            int seen = mover(r);
            for (int plies = 1; plies <= 4; plies++) {
                Position t = reach(last, p, plies);
                // when the app tints the last move, a longer replay has to agree with it
                if (t != null && (plies == 1 || seen == 0 || t.white == (seen < 0))) return last = t;
            }
        }

        if (p.placement().equals(START)) p.white = true;
        else {
            int mover = mover(r);
            p.white = mover == 0 ? userWhite : mover < 0;      // unknown: assume it is the user's turn
        }
        if (!p.sane()) { p.white = !p.white; if (!p.sane()) return null; }
        return last = p;
    }

    private Position reach(Position from, Position goal, int plies) {
        for (int m : from.legal()) {
            int s = m & 63, t = (m >> 6) & 63;
            if (from.b[s] == goal.b[s] && from.b[t] == goal.b[t]) continue;     // not part of the change
            if (--budget < 0) return null;
            Position n = from.after(m);
            int d = distance(n, goal);
            if (plies == 1) { if (d == 0) return n; continue; }
            if (d == 0 || d > 4 * (plies - 1)) continue;
            n = reach(n, goal, plies - 1);
            if (n != null) return n;
        }
        return null;
    }

    public void flipTurn() {
        if (last == null) return;
        Position p = new Position(last);
        p.white = !p.white; p.ep = -1;
        if (p.sane()) { last = p; byHand = true; }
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
