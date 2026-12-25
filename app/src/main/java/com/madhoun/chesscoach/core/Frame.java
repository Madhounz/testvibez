package com.madhoun.chesscoach.core;

/** One screen capture. Pixels are 0xAABBGGRR, the way a little-endian RGBA buffer reads. */
public final class Frame implements Luma {
    public final int[] px;
    public final int w, h;

    public Frame(int[] px, int w, int h) { this.px = px; this.w = w; this.h = h; }

    public static int luma(int p) {
        return ((p & 255) * 77 + ((p >> 8) & 255) * 150 + ((p >> 16) & 255) * 29) >> 8;
    }

    @Override public int lumaAt(int x, int y) {
        x = x < 0 ? 0 : x >= w ? w - 1 : x;
        y = y < 0 ? 0 : y >= h ? h - 1 : y;
        return luma(px[y * w + x]);
    }
}
