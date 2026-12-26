package com.madhoun.chesscoach.core;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Maia (CSSLab, GPL v3): a network trained on human games of one rating band that predicts what such a player would do. */
public final class Maia {
    public static final class Pick {
        public final int move; public final float share;
        Pick(int m, float s) { move = m; share = s; }
    }

    private static final int C = 64, P = 10;
    private static final int[][] DIR = {{0, 1}, {1, 1}, {1, 0}, {1, -1}, {0, -1}, {-1, -1}, {-1, 0}, {-1, 1}};
    private static final int[][] KN = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    public final int level;
    private final List<float[]> w = new ArrayList<>();

    public Maia(int level, InputStream in) throws IOException {
        this.level = level;
        DataInputStream d = new DataInputStream(in);
        for (int k = 0; k < 2 + 6 * 8 + 4; k++) {
            int n = d.readInt();
            float lo = d.readFloat(), hi = d.readFloat(), q = (hi - lo) / 65535f;
            byte[] b = new byte[n * 2];
            d.readFully(b);
            float[] v = new float[n];
            for (int i = 0; i < n; i++) v[i] = lo + ((b[2 * i] & 255) << 8 | (b[2 * i + 1] & 255)) * q;
            w.add(v);
        }
        d.close();
    }

    /** All legal moves with the share of players at this level expected to choose each, most popular first. */
    public List<Pick> predict(Position p) {
        float[] o = forward(planes(p));
        List<Integer> legal = p.legal();
        List<Pick> out = new ArrayList<>();
        float max = -1e9f, sum = 0;
        for (int m : legal) max = Math.max(max, o[index(p, m)]);
        for (int m : legal) sum += Math.exp(o[index(p, m)] - max);
        for (int m : legal) out.add(new Pick(m, (float) Math.exp(o[index(p, m)] - max) / sum));
        out.sort((a, b) -> Float.compare(b.share, a.share));
        return out;
    }

    public static final int LOW = 400, HIGH = 1500;
    // One column per level from 400 to 1500. Tuned by letting the settings play each other.
    private static final int[] NET = {1100, 1100, 1100, 1100, 1100, 1100, 1100, 1400, 1300, 1400, 1500, 1900};
    private static final double[] SHARP = {.45, .52, .59, .67, .75, .87, 1, 1, 1, 1.2, 1.4, 2};
    private static final double[] LEAST = {.003, .003, .003, .003, .003, .003, 0, 0, .05, .08, .08, .1};

    private static int column(int level) { return (Math.max(LOW, Math.min(HIGH, level)) - LOW) / 100; }

    /** Which trained network a level uses. */
    public static int net(int level) { return NET[column(level)]; }

    /**
     * Draws one move by its share instead of taking the most popular one, which would play far better than the players
     * it copies. Lower levels flatten the shares, so slips happen as often as they should. The same position always
     * gives the same answer.
     */
    public static List<Pick> choose(List<Pick> all, Position p, int level, int lines) {
        return choose(all, level, lines, new Random(p.fen().hashCode() * 31L + level).nextDouble());
    }

    public static List<Pick> choose(List<Pick> all, int level, int lines, double luck) {
        double sharp = SHARP[column(level)], least = Math.min(LEAST[column(level)], all.get(0).share), sum = 0;
        for (Pick k : all) if (k.share >= least) sum += Math.pow(k.share, sharp);
        double r = luck * sum;
        Pick first = all.get(0);
        for (Pick k : all) {
            if (k.share < least) continue;
            r -= Math.pow(k.share, sharp);
            if (r <= 0) { first = k; break; }
        }
        List<Pick> out = new ArrayList<>();
        out.add(first);
        for (Pick k : all) if (k != first && out.size() < lines && k.share >= .08f) out.add(k);
        return out;
    }

    private static float[] planes(Position p) {
        float[] x = new float[112 * 64];
        boolean me = p.white;
        Position h = p;
        for (int t = 0; t < 8; t++) {
            for (int s = 0; s < 64; s++) {
                char c = h.b[s];
                if (c == '.') continue;
                int type = "PNBRQK".indexOf(Character.toUpperCase(c));
                x[(t * 13 + ((c < 'a') == me ? 0 : 6) + type) * 64 + (me ? s : s ^ 56)] = 1;
            }
            if (h.prev != null) h = h.prev;
            else if (h.placement().equals(Tracker.START)) break;      // nothing came before the start position
        }
        fill(x, 104, p.castle.indexOf(me ? 'Q' : 'q') >= 0 ? 1 : 0);
        fill(x, 105, p.castle.indexOf(me ? 'K' : 'k') >= 0 ? 1 : 0);
        fill(x, 106, p.castle.indexOf(me ? 'q' : 'Q') >= 0 ? 1 : 0);
        fill(x, 107, p.castle.indexOf(me ? 'k' : 'K') >= 0 ? 1 : 0);
        fill(x, 108, me ? 0 : 1);
        fill(x, 109, p.clock);
        fill(x, 111, 1);
        return x;
    }

    private static void fill(float[] x, int plane, float v) { java.util.Arrays.fill(x, plane * 64, plane * 64 + 64, v); }

    private static int index(Position p, int m) {
        int f = m & 63, t = (m >> 6) & 63, promo = m >> 12;
        char pc = Character.toUpperCase(p.b[f]);
        if (!p.white) { f ^= 56; t ^= 56; }
        int dx = (t & 7) - (f & 7), dy = (t >> 3) - (f >> 3), plane = -1;
        if (pc == 'K' && Math.abs(dx) == 2) dx = dx > 0 ? 3 : -4;      // written as king takes rook
        if (promo != 0 && promo != 'n') plane = 64 + (dx + 1) * 3 + (promo == 'q' ? 2 : promo == 'b' ? 1 : 0);
        for (int i = 0; plane < 0 && i < 8; i++) if (KN[i][0] == dx && KN[i][1] == dy) plane = 56 + i;
        int n = Math.max(Math.abs(dx), Math.abs(dy));
        for (int i = 0; plane < 0 && i < 8; i++) if (DIR[i][0] * n == dx && DIR[i][1] * n == dy) plane = i * 7 + n - 1;
        return plane * 64 + f;
    }

    private float[] forward(float[] x) {
        int k = 0;
        x = conv(x, 112, w.get(k++), w.get(k++), true);
        for (int r = 0; r < 6; r++) {
            float[] y = conv(conv(x, C, w.get(k++), w.get(k++), true), C, w.get(k++), w.get(k++), false);
            float[] w1 = w.get(k++), b1 = w.get(k++), w2 = w.get(k++), b2 = w.get(k++);
            float[] g = new float[C];
            for (int c = 0; c < C; c++) { float s = 0; for (int i = 0; i < 64; i++) s += y[c * 64 + i]; g[c] = s / 64; }
            float[] h = dense(g, w1, b1);
            for (int i = 0; i < h.length; i++) h[i] = Math.max(0, h[i]);
            float[] z = dense(h, w2, b2);
            for (int c = 0; c < C; c++) {
                float a = (float) (1 / (1 + Math.exp(-z[c]))), b = z[C + c];
                for (int i = c * 64; i < c * 64 + 64; i++) x[i] = Math.max(0, x[i] + y[i] * a + b);
            }
        }
        x = conv(x, C, w.get(k++), w.get(k++), true);
        return conv(x, C, w.get(k++), w.get(k), false);
    }

    private static float[] dense(float[] x, float[] w, float[] b) {
        float[] o = new float[b.length];
        for (int i = 0; i < o.length; i++) { float s = b[i]; for (int j = 0; j < x.length; j++) s += w[i * x.length + j] * x[j]; o[i] = s; }
        return o;
    }

    private static float[] conv(float[] in, int ci, float[] w, float[] b, boolean relu) {
        float[] pad = new float[ci * P * P];
        for (int c = 0; c < ci; c++) for (int y = 0; y < 8; y++) System.arraycopy(in, c * 64 + y * 8, pad, (c * P + y + 1) * P + 1, 8);
        float[] out = new float[b.length * 64];
        for (int o = 0; o < b.length; o++) {
            int d = o * 64;
            java.util.Arrays.fill(out, d, d + 64, b[o]);
            for (int c = 0; c < ci; c++) {
                int k = (o * ci + c) * 9;
                float a0 = w[k], a1 = w[k + 1], a2 = w[k + 2], a3 = w[k + 3], a4 = w[k + 4], a5 = w[k + 5], a6 = w[k + 6], a7 = w[k + 7], a8 = w[k + 8];
                for (int y = 0; y < 8; y++) {
                    int r = (c * P + y) * P, e = d + y * 8;
                    for (int x = 0; x < 8; x++)
                        out[e + x] += a0 * pad[r + x] + a1 * pad[r + x + 1] + a2 * pad[r + x + 2] + a3 * pad[r + P + x] + a4 * pad[r + P + x + 1]
                                + a5 * pad[r + P + x + 2] + a6 * pad[r + 2 * P + x] + a7 * pad[r + 2 * P + x + 1] + a8 * pad[r + 2 * P + x + 2];
                }
            }
            if (relu) for (int i = d; i < d + 64; i++) if (out[i] < 0) out[i] = 0;
        }
        return out;
    }
}
