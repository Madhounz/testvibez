package com.madhoun.chesscoach.core;

/**
 * Finds an axis-aligned 8x8 board on a phone screen. Square corners are almost never covered by a
 * piece, so a box fits only when the four corners of all 64 squares follow the light/dark pattern.
 */
public final class BoardFinder {
    public static final class Box {
        public final float x, y, size, score;
        Box(float x, float y, float size, float score) { this.x = x; this.y = y; this.size = size; this.score = score; }
        public float cell() { return size / 8f; }
    }

    static final float ACCEPT = 0.80f;

    public static Box find(Frame f) {
        int cw = 180;
        float k = f.w / (float) cw;
        int ch = (int) (f.h / k);
        int[] small = shrink(f, cw, ch, k);
        // keep the best few distinct coarse candidates
        float[][] top = new float[6][4];
        int over = 5;
        for (int size = cw * 55 / 100; size <= cw + over; size++) {
            float c = size / 8f;
            int[] lo = new int[8], hi = new int[8];
            float inset = Math.max(1f, c * 0.09f);
            for (int i = 0; i < 8; i++) { lo[i] = (int) (i * c + inset); hi[i] = (int) ((i + 1) * c - inset); }
            for (int y0 = 0; y0 + size <= ch; y0++) {
                for (int x0 = -over; x0 + size <= cw + over; x0++) {
                    if (!quick(small, cw, x0, y0, lo, hi)) continue;
                    float s = coarse(small, cw, x0, y0, lo, hi);
                    if (s > 0.7f) offer(top, s, x0, y0, size);
                }
            }
        }
        Box best = null;
        for (float[] t : top) {
            if (t[0] == 0) continue;
            Box b = refine(f, t[1] * k, t[2] * k, t[3] * k, k * 1.6f);
            if (best == null || b.score > best.score) best = b;
        }
        return best != null && best.score >= ACCEPT ? best : null;
    }

    /** Cheap check that the board found last time is still there. */
    public static boolean still(Frame f, Box b) { return fine(f, b.x, b.y, b.size, 0.05f) >= ACCEPT; }

    private static int[] shrink(Frame f, int cw, int ch, float k) {
        int[] out = new int[cw * ch];
        for (int y = 0; y < ch; y++)
            for (int x = 0; x < cw; x++) {
                int s = 0;
                for (int j = 0; j < 2; j++)
                    for (int i = 0; i < 2; i++) s += f.lumaAt((int) ((x + .25f + i * .5f) * k), (int) ((y + .25f + j * .5f) * k));
                out[y * cw + x] = s >> 2;
            }
        return out;
    }

    private static boolean quick(int[] g, int w, int x0, int y0, int[] lo, int[] hi) {
        int agree = 0;
        for (int i = 1; i < 7; i++) {
            // the two sides of an inner grid line, on three separate rows, must differ in the right direction
            int r = (i * 3) & 7, row = (y0 + lo[r]) * w + x0;
            int a = row + hi[i - 1], b = row + lo[i];
            if (x0 + hi[i - 1] < 0 || x0 + lo[i] >= w) continue;
            int d = g[a] - g[b];
            if (((i - 1 + r) & 1) == 1) d = -d;
            if (d > 7) agree++;
        }
        return agree >= 4;
    }

    private static float coarse(int[] g, int w, int x0, int y0, int[] lo, int[] hi) {
        int[] v = new int[256];
        int n = 0;
        long sl = 0, sd = 0; int nl = 0, nd = 0;
        for (int r = 0; r < 8; r++)
            for (int c = 0; c < 8; c++)
                for (int q = 0; q < 4; q++) {
                    int x = x0 + ((q & 1) == 0 ? lo[c] : hi[c]), y = y0 + (q < 2 ? lo[r] : hi[r]);
                    int p = x < 0 || x >= w ? -1 : g[y * w + x];
                    v[n++] = p;
                    if (p < 0) continue;
                    if (((r + c) & 1) == 0) { sl += p; nl++; } else { sd += p; nd++; }
                }
        return inliers(v, sl / (float) nl, sd / (float) nd);
    }

    /** Share of samples close to the mean of their own colour, 0 when there is no contrast. */
    private static float inliers(int[] v, float light, float dark) {
        float gap = light - dark;
        if (gap < 9) return 0;
        for (int pass = 0; pass < 2; pass++) {      // second pass ignores highlighted squares
            float tol = Math.max(7, gap * .45f), sl = 0, sd = 0; int nl = 0, nd = 0, ok = 0, all = 0;
            for (int i = 0; i < 256; i++) {
                if (v[i] < 0) continue;
                all++;
                boolean isLight = (((i >> 2) + (i >> 5)) & 1) == 0;
                if (Math.abs(v[i] - (isLight ? light : dark)) <= tol) {
                    ok++;
                    if (isLight) { sl += v[i]; nl++; } else { sd += v[i]; nd++; }
                }
            }
            if (pass == 1 || nl == 0 || nd == 0) return ok / (float) all;
            light = sl / nl; dark = sd / nd; gap = light - dark;
            if (gap < 9) return 0;
        }
        return 0;
    }

    private static float fine(Frame f, float x0, float y0, float size, float insetShare) {
        float c = size / 8f, inset = Math.max(1.5f, c * insetShare);
        int[] v = new int[256];
        long sl = 0, sd = 0; int n = 0, nl = 0, nd = 0;
        for (int r = 0; r < 8; r++)
            for (int q0 = 0; q0 < 8; q0++)
                for (int q = 0; q < 4; q++) {
                    int x = Math.round(x0 + ((q & 1) == 0 ? q0 * c + inset : (q0 + 1) * c - inset - 1));
                    int y = Math.round(y0 + (q < 2 ? r * c + inset : (r + 1) * c - inset - 1));
                    int p = x < 0 || x >= f.w || y < 0 || y >= f.h ? -1 : f.lumaAt(x, y);
                    v[n++] = p;
                    if (p < 0) continue;
                    if (((r + q0) & 1) == 0) { sl += p; nl++; } else { sd += p; nd++; }
                }
        if (nl < 100 || nd < 100) return 0;
        return inliers(v, sl / (float) nl, sd / (float) nd);
    }

    private static void offer(float[][] top, float s, float x, float y, float size) {
        int worst = 0;
        for (int i = 0; i < top.length; i++) {
            if (top[i][0] > 0 && Math.abs(top[i][1] - x) + Math.abs(top[i][2] - y) + Math.abs(top[i][3] - size) < 9) {
                if (s > top[i][0]) { top[i][0] = s; top[i][1] = x; top[i][2] = y; top[i][3] = size; }
                return;
            }
            if (top[i][0] < top[worst][0]) worst = i;
        }
        if (s > top[worst][0]) { top[worst][0] = s; top[worst][1] = x; top[worst][2] = y; top[worst][3] = size; }
    }

    /** Hill-climb at full resolution, sampling right next to the grid lines, then centre in the best plateau. */
    private static Box refine(Frame f, float x, float y, float size, float reach) {
        float step = Math.max(1, reach / 2);
        for (float inset = 0.07f; ; inset = 0.02f) {
            for (float st = step; st >= 0.5f; st /= 2) {
                float bs = -1, bx = x, by = y, bz = size; int n = 0; float ax = 0, ay = 0, az = 0;
                for (int i = -2; i <= 2; i++)
                    for (int j = -2; j <= 2; j++)
                        for (int k = -2; k <= 2; k++) {
                            float cx = x + i * st, cy = y + j * st, cz = size + k * st;
                            float s = fine(f, cx - k * st / 2, cy - k * st / 2, cz, inset);
                            if (s > bs + 1e-6) { bs = s; n = 0; ax = ay = az = 0; }
                            if (s >= bs - 1e-6) { n++; ax += cx - k * st / 2; ay += cy - k * st / 2; az += cz; }
                        }
                x = ax / n; y = ay / n; size = az / n;
            }
            if (inset == 0.02f) break;
            step = Math.max(1, reach / 4);
        }
        return new Box(x, y, size, fine(f, x, y, size, 0.05f));
    }
}
