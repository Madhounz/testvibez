package com.madhoun.chesscoach.core;

import java.util.ArrayList;
import java.util.List;

/** Chess rules: just enough to validate positions, track moves and write them in normal notation. a1 = 0, h8 = 63. */
public final class Position {
    public final char[] b = new char[64];
    public boolean white = true;
    public String castle = "-";
    public int ep = -1, clock;
    public Position prev;                                // the position one move earlier, when known

    private static final int[][] KN = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] DIR = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    public Position() { java.util.Arrays.fill(b, '.'); }

    public Position(Position o) { System.arraycopy(o.b, 0, b, 0, 64); white = o.white; castle = o.castle; ep = o.ep; }

    public static Position fromFen(String fen) {
        Position p = new Position();
        String[] t = fen.split(" ");
        int r = 7, f = 0;
        for (char c : t[0].toCharArray()) {
            if (c == '/') { r--; f = 0; } else if (Character.isDigit(c)) f += c - '0'; else p.b[r * 8 + f++] = c;
        }
        p.white = t.length < 2 || t[1].equals("w");
        if (t.length > 2) p.castle = t[2];
        if (t.length > 3 && !t[3].equals("-")) p.ep = sq(t[3]);
        return p;
    }

    /** Builds a position from screen order cells. */
    public static Position fromScreen(char[] cells, boolean whiteBottom) {
        Position p = new Position();
        for (int i = 0; i < 64; i++) p.b[toSquare(i, whiteBottom)] = cells[i];
        p.guessCastling();
        return p;
    }

    /** Screen cell to board square and back (the mapping is its own inverse). */
    public static int toSquare(int cell, boolean whiteBottom) { return whiteBottom ? cell ^ 56 : cell ^ 7; }

    public void guessCastling() {
        String c = "";
        if (b[4] == 'K') { if (b[7] == 'R') c += "K"; if (b[0] == 'R') c += "Q"; }
        if (b[60] == 'k') { if (b[63] == 'r') c += "k"; if (b[56] == 'r') c += "q"; }
        castle = c.isEmpty() ? "-" : c;
    }

    public String placement() {
        StringBuilder s = new StringBuilder();
        for (int r = 7; r >= 0; r--) {
            int e = 0;
            for (int f = 0; f < 8; f++) {
                char c = b[r * 8 + f];
                if (c == '.') { e++; continue; }
                if (e > 0) s.append(e);
                e = 0;
                s.append(c);
            }
            if (e > 0) s.append(e);
            if (r > 0) s.append('/');
        }
        return s.toString();
    }

    public String fen() { return placement() + (white ? " w " : " b ") + castle + " " + (ep < 0 ? "-" : name(ep)) + " 0 1"; }

    public static int sq(String s) { return (s.charAt(1) - '1') * 8 + s.charAt(0) - 'a'; }
    public static String name(int s) { return "" + (char) ('a' + (s & 7)) + (char) ('1' + (s >> 3)); }

    private static boolean own(char c, boolean w) { return c != '.' && (c < 'a') == w; }

    public boolean attacked(int s, boolean byWhite) {
        int r = s >> 3, f = s & 7;
        int pr = r + (byWhite ? -1 : 1);
        if (pr >= 0 && pr < 8) {
            char p = byWhite ? 'P' : 'p';
            if (f > 0 && b[pr * 8 + f - 1] == p) return true;
            if (f < 7 && b[pr * 8 + f + 1] == p) return true;
        }
        for (int[] d : KN) {
            int y = r + d[0], x = f + d[1];
            if (y >= 0 && y < 8 && x >= 0 && x < 8 && b[y * 8 + x] == (byWhite ? 'N' : 'n')) return true;
        }
        for (int i = 0; i < 8; i++) {
            int y = r + DIR[i][0], x = f + DIR[i][1];
            for (int n = 1; y >= 0 && y < 8 && x >= 0 && x < 8; n++, y += DIR[i][0], x += DIR[i][1]) {
                char c = b[y * 8 + x];
                if (c == '.') continue;
                if (own(c, byWhite)) {
                    char u = Character.toUpperCase(c);
                    if (u == 'Q' || (u == 'R' && i < 4) || (u == 'B' && i >= 4) || (u == 'K' && n == 1)) return true;
                }
                break;
            }
        }
        return false;
    }

    public int king(boolean w) {
        for (int i = 0; i < 64; i++) if (b[i] == (w ? 'K' : 'k')) return i;
        return -1;
    }

    public boolean inCheck(boolean w) { int k = king(w); return k >= 0 && attacked(k, !w); }

    /** Would an engine accept this position with the current side to move? */
    public boolean sane() {
        int wk = 0, bk = 0, wp = 0, bp = 0, wa = 0, ba = 0;
        for (int i = 0; i < 64; i++) {
            char c = b[i];
            if (c == '.') continue;
            if (c < 'a') wa++; else ba++;
            if (c == 'K') wk++; else if (c == 'k') bk++; else if (c == 'P') wp++; else if (c == 'p') bp++;
            if ((c == 'P' || c == 'p') && (i < 8 || i >= 56)) return false;
        }
        return wk == 1 && bk == 1 && wp <= 8 && bp <= 8 && wa <= 16 && ba <= 16 && !inCheck(!white);
    }

    /** Moves are from | to << 6 | promotion char << 12. */
    public List<Integer> legal() {
        List<Integer> out = new ArrayList<>();
        for (int m : pseudo()) if (!after(m).inCheck(white)) out.add(m);
        return out;
    }

    private List<Integer> pseudo() {
        List<Integer> m = new ArrayList<>();
        for (int s = 0; s < 64; s++) {
            char c = b[s];
            if (!own(c, white)) continue;
            int r = s >> 3, f = s & 7;
            switch (Character.toUpperCase(c)) {
                case 'P': {
                    int d = white ? 8 : -8;
                    if (b[s + d] == '.') {
                        pawn(m, s, s + d);
                        if (r == (white ? 1 : 6) && b[s + 2 * d] == '.') m.add(s | (s + 2 * d) << 6);
                    }
                    if (f > 0 && (own(b[s + d - 1], !white) || s + d - 1 == ep)) pawn(m, s, s + d - 1);
                    if (f < 7 && (own(b[s + d + 1], !white) || s + d + 1 == ep)) pawn(m, s, s + d + 1);
                    break;
                }
                case 'N': for (int[] d : KN) step(m, s, r + d[0], f + d[1]); break;
                case 'K':
                    for (int[] d : DIR) step(m, s, r + d[0], f + d[1]);
                    int k = white ? 4 : 60;
                    if (s == k && !attacked(s, !white)) {
                        if (castle.indexOf(white ? 'K' : 'k') >= 0 && b[k + 1] == '.' && b[k + 2] == '.' && !attacked(k + 1, !white)) m.add(k | (k + 2) << 6);
                        if (castle.indexOf(white ? 'Q' : 'q') >= 0 && b[k - 1] == '.' && b[k - 2] == '.' && b[k - 3] == '.' && !attacked(k - 1, !white)) m.add(k | (k - 2) << 6);
                    }
                    break;
                default: {
                    char u = Character.toUpperCase(c);
                    for (int i = u == 'B' ? 4 : 0; i < (u == 'R' ? 4 : 8); i++)
                        for (int y = r + DIR[i][0], x = f + DIR[i][1]; step(m, s, y, x) && b[y * 8 + x] == '.'; y += DIR[i][0], x += DIR[i][1]) { }
                }
            }
        }
        return m;
    }

    private boolean step(List<Integer> m, int s, int y, int x) {
        if (y < 0 || y > 7 || x < 0 || x > 7 || own(b[y * 8 + x], white)) return false;
        m.add(s | (y * 8 + x) << 6);
        return true;
    }

    private static void pawn(List<Integer> m, int s, int t) {
        if (t < 8 || t >= 56) for (char c : "qrbn".toCharArray()) m.add(s | t << 6 | c << 12);
        else m.add(s | t << 6);
    }

    public Position after(int m) {
        Position p = new Position(this);
        int s = m & 63, t = (m >> 6) & 63, pr = m >> 12;
        char c = b[s];
        p.b[s] = '.';
        p.b[t] = pr == 0 ? c : white ? Character.toUpperCase((char) pr) : (char) pr;
        p.ep = -1;
        if (c == 'P' || c == 'p') {
            if (t == ep && (t & 7) != (s & 7)) p.b[t + (white ? -8 : 8)] = '.';
            if (Math.abs(t - s) == 16) {
                int mid = (s + t) / 2;
                char e = white ? 'p' : 'P';
                if (((t & 7) > 0 && b[t - 1] == e) || ((t & 7) < 7 && b[t + 1] == e)) p.ep = mid;
            }
        }
        if ((c == 'K' || c == 'k') && Math.abs(t - s) == 2) {
            boolean ks = t > s;
            p.b[ks ? s + 1 : s - 1] = b[ks ? s + 3 : s - 4];
            p.b[ks ? s + 3 : s - 4] = '.';
        }
        String k = "";
        for (char x : castle.toCharArray()) {
            int rook = x == 'K' ? 7 : x == 'Q' ? 0 : x == 'k' ? 63 : 56, home = x < 'a' ? 4 : 60;
            if (x != '-' && s != rook && t != rook && s != home) k += x;
        }
        p.castle = k.isEmpty() ? "-" : k;
        p.clock = c == 'P' || c == 'p' || b[t] != '.' ? 0 : clock + 1;
        p.prev = this;
        p.white = !white;
        return p;
    }

    public int parse(String uci) {
        for (int m : legal()) if (uci(m).equals(uci)) return m;
        return -1;
    }

    public static String uci(int m) {
        return name(m & 63) + name((m >> 6) & 63) + (m >> 12 == 0 ? "" : "" + (char) (m >> 12));
    }

    public String san(int m) {
        int s = m & 63, t = (m >> 6) & 63;
        char u = Character.toUpperCase(b[s]);
        StringBuilder o = new StringBuilder();
        if (u == 'K' && Math.abs(t - s) == 2) o.append(t > s ? "O-O" : "O-O-O");
        else {
            boolean cap = b[t] != '.' || (u == 'P' && t == ep);
            if (u == 'P') { if (cap) o.append((char) ('a' + (s & 7))); }
            else {
                o.append(u);
                boolean any = false, file = false, rank = false;
                for (int x : legal()) {
                    int xs = x & 63;
                    if (((x >> 6) & 63) != t || xs == s || b[xs] != b[s]) continue;
                    any = true;
                    if ((xs & 7) == (s & 7)) file = true;
                    if (xs >> 3 == s >> 3) rank = true;
                }
                if (any) { if (!file) o.append((char) ('a' + (s & 7))); else if (!rank) o.append((char) ('1' + (s >> 3))); else o.append(name(s)); }
            }
            if (cap) o.append('x');
            o.append(name(t));
            if (m >> 12 != 0) o.append('=').append(Character.toUpperCase((char) (m >> 12)));
        }
        Position n = after(m);
        if (n.inCheck(n.white)) o.append(n.legal().isEmpty() ? '#' : '+');
        return o.toString();
    }
}
