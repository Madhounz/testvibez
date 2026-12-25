package com.madhoun.chesscoach.core;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Small CNN that names the piece on one 32x32 gray square. Weights: fenshot (MIT). */
public final class TileNet {
    public static final String LABELS = ".KQRBNPkqrbnp";
    private final float[] w1, b1, w2, b2, w3, b3, w4, b4, w5, b5;

    public TileNet(InputStream in) throws IOException {
        DataInputStream d = new DataInputStream(in);
        w1 = read(d, 32 * 9); b1 = read(d, 32);
        w2 = read(d, 64 * 32 * 9); b2 = read(d, 64);
        w3 = read(d, 64 * 64 * 9); b3 = read(d, 64);
        w4 = read(d, 256 * 1024); b4 = read(d, 256);
        w5 = read(d, 13 * 256); b5 = read(d, 13);
        d.close();
    }

    private static float[] read(DataInputStream d, int n) throws IOException {
        byte[] raw = new byte[n * 4];
        d.readFully(raw);
        float[] out = new float[n];
        ByteBuffer.wrap(raw).asFloatBuffer().get(out);
        return out;
    }

    /** Returns 13 probabilities in LABELS order. */
    public float[] classify(float[] tile) {
        float[] a = convPool(tile, 1, 32, 32, w1, b1);
        a = convPool(a, 32, 64, 16, w2, b2);
        a = convPool(a, 64, 64, 8, w3, b3);
        float[] h = dense(a, w4, b4);
        for (int i = 0; i < h.length; i++) if (h[i] < 0) h[i] = 0;
        float[] o = dense(h, w5, b5);
        float max = o[0];
        for (float v : o) max = Math.max(max, v);
        float sum = 0;
        for (int i = 0; i < o.length; i++) { o[i] = (float) Math.exp(o[i] - max); sum += o[i]; }
        for (int i = 0; i < o.length; i++) o[i] /= sum;
        return o;
    }

    private static float[] dense(float[] x, float[] w, float[] b) {
        float[] o = new float[b.length];
        int n = x.length;
        for (int i = 0; i < o.length; i++) {
            float s = b[i];
            int off = i * n;
            for (int j = 0; j < n; j++) s += w[off + j] * x[j];
            o[i] = s;
        }
        return o;
    }

    /** 3x3 same-padding convolution, ReLU, 2x2 max pool. */
    private static float[] convPool(float[] in, int ci, int co, int n, float[] w, float[] b) {
        int p = n + 2, h = n / 2;
        float[] pad = new float[ci * p * p];
        for (int c = 0; c < ci; c++)
            for (int y = 0; y < n; y++)
                System.arraycopy(in, (c * n + y) * n, pad, (c * p + y + 1) * p + 1, n);
        float[] out = new float[co * h * h];
        float[] acc = new float[n * n];
        for (int o = 0; o < co; o++) {
            java.util.Arrays.fill(acc, b[o]);
            for (int c = 0; c < ci; c++) {
                int k = (o * ci + c) * 9;
                float a0 = w[k], a1 = w[k + 1], a2 = w[k + 2], a3 = w[k + 3], a4 = w[k + 4],
                        a5 = w[k + 5], a6 = w[k + 6], a7 = w[k + 7], a8 = w[k + 8];
                for (int y = 0; y < n; y++) {
                    int r0 = (c * p + y) * p, r1 = r0 + p, r2 = r1 + p, d = y * n;
                    for (int x = 0; x < n; x++) {
                        acc[d + x] += a0 * pad[r0 + x] + a1 * pad[r0 + x + 1] + a2 * pad[r0 + x + 2]
                                + a3 * pad[r1 + x] + a4 * pad[r1 + x + 1] + a5 * pad[r1 + x + 2]
                                + a6 * pad[r2 + x] + a7 * pad[r2 + x + 1] + a8 * pad[r2 + x + 2];
                    }
                }
            }
            for (int y = 0; y < h; y++)
                for (int x = 0; x < h; x++) {
                    int q = 2 * y * n + 2 * x;
                    float m = Math.max(Math.max(acc[q], acc[q + 1]), Math.max(acc[q + n], acc[q + n + 1]));
                    out[(o * h + y) * h + x] = m > 0 ? m : 0;
                }
        }
        return out;
    }
}
