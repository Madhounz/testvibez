package com.madhoun.chesscoach.core;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Turns a located board into pieces. Squares are in screen order: 0 is top left, 63 bottom right. */
public final class BoardReader {
    public static final class Read {
        public final char[] cells = new char[64];
        public final float[] conf = new float[64];
        public final boolean[] lit = new boolean[64];   // square tinted by the app (last move, selection)
        public float minConf = 1;
    }

    private final TileNet net;
    private final ExecutorService pool;
    private final float[][] lastTile = new float[64][];
    private final float[][] lastProb = new float[64][];

    public BoardReader(TileNet net, int threads) {
        this.net = net;
        pool = Executors.newFixedThreadPool(threads);
    }

    public void close() { pool.shutdownNow(); }

    public Read read(final Frame f, final BoardFinder.Box b) throws Exception {
        final float[][] prob = new float[64][];
        Future<?>[] jobs = new Future<?>[64];
        for (int i = 0; i < 64; i++) {
            final int cell = i;
            jobs[i] = pool.submit(new Runnable() {
                @Override public void run() {
                    float[] t = tile(f, b, cell);
                    if (lastTile[cell] == null || !same(lastTile[cell], t)) {
                        lastProb[cell] = net.classify(t);
                        lastTile[cell] = t;
                    }
                    prob[cell] = lastProb[cell];
                }
            });
        }
        for (Future<?> j : jobs) j.get();

        Read r = new Read();
        int[] pick = new int[64];
        for (int i = 0; i < 64; i++) {
            boolean edge = i < 8 || i >= 56;
            for (int c = 1; c < 13; c++) {
                if (edge && (c == 6 || c == 12)) continue;       // no pawns on the first or last rank
                if (prob[i][c] > prob[i][pick[i]]) pick[i] = c;
            }
        }
        oneKing(prob, pick, 1);
        oneKing(prob, pick, 7);
        for (int i = 0; i < 64; i++) {
            r.cells[i] = TileNet.LABELS.charAt(pick[i]);
            r.conf[i] = prob[i][pick[i]];
            r.minConf = Math.min(r.minConf, r.conf[i]);
        }
        tints(f, b, r.lit);
        return r;
    }

    /** Exactly one king per side: keep the most likely one, let extra ones become their second choice. */
    private static void oneKing(float[][] prob, int[] pick, int king) {
        int best = 0, other = king == 1 ? 7 : 1;
        for (int i = 0; i < 64; i++) if (pick[i] != other && prob[i][king] > prob[best][king]) best = i;
        for (int i = 0; i < 64; i++) {
            if (pick[i] != king || i == best) continue;
            int alt = 0;
            for (int c = 0; c < 13; c++)
                if (c != king && c != other && !((i < 8 || i >= 56) && (c == 6 || c == 12)) && prob[i][c] > prob[i][alt]) alt = c;
            pick[i] = alt;
        }
        if (prob[best][king] > 0.02f) pick[best] = king;
    }

    private static boolean same(float[] a, float[] b) {
        for (int i = 0; i < a.length; i++) if (Math.abs(a[i] - b[i]) > 0.012f) return false;
        return true;
    }

    /** Same bilinear resampling the network was trained with. */
    static float[] tile(Frame f, BoardFinder.Box b, int cell) {
        float[] out = new float[1024];
        float k = b.size / 256f;
        int tx0 = (cell & 7) * 32, ty0 = (cell >> 3) * 32;
        for (int y = 0; y < 32; y++) {
            float sy = b.y + (ty0 + y + .5f) * k - .5f;
            int fy = (int) Math.floor(sy); float wy = sy - fy;
            for (int x = 0; x < 32; x++) {
                float sx = b.x + (tx0 + x + .5f) * k - .5f;
                int fx = (int) Math.floor(sx); float wx = sx - fx;
                out[y * 32 + x] = ((f.lumaAt(fx, fy) * (1 - wx) + f.lumaAt(fx + 1, fy) * wx) * (1 - wy)
                        + (f.lumaAt(fx, fy + 1) * (1 - wx) + f.lumaAt(fx + 1, fy + 1) * wx) * wy) / 255f;
            }
        }
        return out;
    }

    private static void tints(Frame f, BoardFinder.Box b, boolean[] lit) {
        float c = b.cell();
        int[][][] col = new int[64][3][];
        for (int i = 0; i < 64; i++) {
            int[][] v = new int[3][4];
            for (int q = 0; q < 4; q++) {
                int x = Math.round(b.x + ((i & 7) + ((q & 1) == 0 ? .10f : .90f)) * c);
                int y = Math.round(b.y + ((i >> 3) + (q < 2 ? .10f : .90f)) * c);
                int p = f.px[Math.max(0, Math.min(f.h - 1, y)) * f.w + Math.max(0, Math.min(f.w - 1, x))];
                for (int k = 0; k < 3; k++) v[k][q] = (p >> (8 * k)) & 255;
            }
            for (int k = 0; k < 3; k++) { Arrays.sort(v[k]); col[i][k] = new int[]{(v[k][1] + v[k][2]) / 2}; }
        }
        int[][] med = new int[2][3];
        for (int s = 0; s < 2; s++)
            for (int k = 0; k < 3; k++) {
                int[] a = new int[32]; int n = 0;
                for (int i = 0; i < 64; i++) if ((((i >> 3) + i) & 1) == s) a[n++] = col[i][k][0];
                Arrays.sort(a);
                med[s][k] = a[16];
            }
        for (int i = 0; i < 64; i++) {
            int s = ((i >> 3) + i) & 1, d = 0;
            for (int k = 0; k < 3; k++) d = Math.max(d, Math.abs(col[i][k][0] - med[s][k]));
            lit[i] = d > 26;
        }
    }

    /** Background colour of every square as 0xFFRRGGBB, taken from its corners. */
    public static int[] squares(Frame f, BoardFinder.Box b) {
        int[] out = new int[64];
        float c = b.cell();
        for (int i = 0; i < 64; i++) {
            Integer[] v = new Integer[4];
            for (int q = 0; q < 4; q++) {
                int x = Math.round(b.x + ((i & 7) + ((q & 1) == 0 ? .07f : .93f)) * c), y = Math.round(b.y + ((i >> 3) + (q < 2 ? .07f : .93f)) * c);
                v[q] = f.px[Math.max(0, Math.min(f.h - 1, y)) * f.w + Math.max(0, Math.min(f.w - 1, x))];
            }
            Arrays.sort(v, (p, q) -> Frame.luma(p) - Frame.luma(q));
            int p = v[1];
            out[i] = 0xFF000000 | (p & 255) << 16 | (p & 0xFF00) | (p >> 16) & 255;
        }
        return out;
    }

    /** Coarse brightness fingerprint of the board, used to notice changes cheaply. */
    public static byte[] print(Luma f, BoardFinder.Box b) {
        byte[] out = new byte[64 * 25];
        float c = b.cell();
        for (int i = 0; i < 64; i++)
            for (int q = 0; q < 25; q++)
                out[i * 25 + q] = (byte) f.lumaAt((int) (b.x + ((i & 7) + .14f + .18f * (q % 5)) * c), (int) (b.y + ((i >> 3) + .14f + .18f * (q / 5)) * c));
        return out;
    }

    /** Number of squares that look different between two fingerprints. */
    public static int changed(byte[] a, byte[] b, boolean[] skip) {
        int n = 0;
        for (int i = 0; i < 64; i++) {
            if (skip != null && skip[i]) continue;
            int d = 0;
            for (int q = 0; q < 25; q++) if (Math.abs((a[i * 25 + q] & 255) - (b[i * 25 + q] & 255)) > 14) d++;
            if (d >= 3) n++;
        }
        return n;
    }
}
