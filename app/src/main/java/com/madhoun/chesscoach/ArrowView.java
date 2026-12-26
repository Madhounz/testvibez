package com.madhoun.chesscoach;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.graphics.Typeface;
import android.view.View;
import java.util.Collections;
import java.util.List;

/** Exactly covers the board. Cells are in screen order. */
final class ArrowView extends View {
    static final class Mark {
        final int from, to, color; final float width; final String label;
        /** to = -1 draws a ring around one square. */
        Mark(int from, int to, int color, float width, String label) { this.from = from; this.to = to; this.color = color; this.width = width; this.label = label; }
    }

    static final int BOLD = 0, THIN = 1, WHISPER = 2, PULSE = 3, LITE = 4;
    private static final long BEAT = 1500, CYCLE = 4500, ARRIVE = 1300, LAG = 200;
    private volatile long since;
    private volatile boolean moving;
    private static final int[] SHIFT = {15, 25, 40};     // brightness steps away from the square's own colour
    private int style = BOLD, tone = 1;
    private boolean peek;
    private int[] base = new int[64];                    // colour of every square, as captured

    private List<Mark> marks = Collections.emptyList();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);

    ArrowView(Context c) {
        super(c);
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(0xCC0B0F12);
        edge.setStrokeJoin(Paint.Join.ROUND);
        txt.setTextAlign(Paint.Align.CENTER);
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setColor(0xFF0B0F12);
    }

    void set(List<Mark> m) {
        marks = m;
        since = SystemClock.uptimeMillis();
        moving = false;
        for (Mark k : m) if (k.color != Ui.THREAT || style == WHISPER) moving = true;
        invalidate();
    }

    /** True while the board may look different because of a moving mark, plus the time a capture needs to catch up. */
    boolean animating() {
        if (!moving) return false;
        long t = SystemClock.uptimeMillis() - since;
        return style == PULSE ? t % CYCLE < BEAT + LAG : style == WHISPER && t < ARRIVE + LAG;
    }

    private static float swell(long t, long from, long to) {
        if (t <= from || t >= to) return 0;
        float s = (float) Math.sin(Math.PI * (t - from) / (to - from));
        return s * s;
    }

    /** A soft light on dark squares, a soft shade on light ones, so it always looks like part of the board. */
    private void glow(Canvas cv, float c, int cell, float x, float y, float radius, float strength) {
        if (cell < 0 || strength <= 0) return;
        int b = base[cell], luma = (((b >> 16) & 255) * 77 + ((b >> 8) & 255) * 150 + (b & 255) * 29) >> 8;
        int tint = luma > 165 ? 0x000000 : 0xFFFFFF, a = Math.min(255, Math.round(strength * 255));
        fill.setShader(new RadialGradient(x, y, radius, new int[]{a << 24 | tint, a * 3 / 5 << 24 | tint, tint}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        fill.setColor(0xFF000000);
        cv.save();
        cv.clipRect(cell % 8 * c, cell / 8 * c, (cell % 8 + 1) * c, (cell / 8 + 1) * c);
        cv.drawCircle(x, y, radius, fill);
        cv.restore();
        fill.setShader(null);
    }

    /** Nothing stays on the board: the piece breathes, a glint slides to the target, the target breathes. Then rest. */
    private void pulse(Canvas cv, float c) {
        Mark m = null;
        for (Mark k : marks) if (k.color != Ui.THREAT) { m = k; break; }
        if (m == null) return;
        long t = (SystemClock.uptimeMillis() - since) % CYCLE;
        if (t < BEAT) {
            float s = new float[]{.13f, .21f, .33f}[tone];
            float x1 = (m.from % 8 + .5f) * c, y1 = (m.from / 8 + .5f) * c;
            glow(cv, c, m.from, x1, y1, c * .72f, s * swell(t, 0, 620));
            if (m.to >= 0) {
                float x2 = (m.to % 8 + .5f) * c, y2 = (m.to / 8 + .5f) * c;
                if (t > 330 && t < 930) {
                    float u = (t - 330) / 600f;
                    u = u * u * (3 - 2 * u);
                    float x = x1 + (x2 - x1) * u, y = y1 + (y2 - y1) * u, r = c * .2f;
                    for (int j = (int) ((y - r) / c); j <= (int) ((y + r) / c); j++)
                        for (int i = (int) ((x - r) / c); i <= (int) ((x + r) / c); i++)
                            if (i >= 0 && j >= 0 && i < 8 && j < 8) glow(cv, c, j * 8 + i, x, y, r, s * 1.7f * swell(t, 280, 980));
                }
                glow(cv, c, m.to, x2, y2, c * .72f, s * 1.25f * swell(t, 760, BEAT));
            }
            postInvalidateOnAnimation();
        } else postInvalidateDelayed(CYCLE - t);
    }
    void look(int style, int tone, int[] base) { this.style = style; this.tone = tone; if (base != null) this.base = base; invalidate(); }
    void peek(boolean on) { peek = on; invalidate(); }

    /**
     * Marks a square in its own colour, only a little lighter or darker, always in the same corner. Close up the eye
     * finds it at once because it knows where to look. From further away it is too small and too soft to separate
     * from the board.
     */
    private void whisper(Canvas cv, float c, int cell, boolean target, boolean threat) {
        int b = base[cell], r = (b >> 16) & 255, g = (b >> 8) & 255, l = b & 255;
        int luma = (r * 77 + g * 150 + l * 29) >> 8, d = SHIFT[tone];
        long age = SystemClock.uptimeMillis() - since;
        float fresh = age < ARRIVE ? 1 - age / (float) ARRIVE : 0;   // arrives larger and stronger, then settles
        fresh *= fresh;
        d = Math.round(d * (1 + 1.6f * fresh));
        if (luma > 165) d = -d;                          // light squares get a shade, dark squares a glint
        int warm = threat ? Math.abs(d) * 2 / 3 : 0;     // a threat leans slightly to red
        fill.setColor(0xFF000000 | clamp(r + d + warm) << 16 | clamp(g + d - warm / 2) << 8 | clamp(l + d - warm / 2));
        float x = (cell % 8 + (threat ? 0 : 1)) * c, y = (cell / 8 + (threat ? 1 : 0)) * c, s = threat ? 1 : -1;
        float in = c * .035f, len = c * (.20f + .16f * fresh), th = c * .035f;
        x += s * in; y -= s * in;
        Path p = new Path();
        p.moveTo(x, y);
        p.lineTo(x + s * len, y);
        if (target) p.lineTo(x, y - s * len);            // folded corner
        else {                                           // thin bracket
            p.lineTo(x + s * len, y - s * th);
            p.lineTo(x + s * th, y - s * th);
            p.lineTo(x + s * th, y - s * len);
            p.lineTo(x, y - s * len);
        }
        p.close();
        cv.drawPath(p, fill);
    }

    private void dot(Canvas cv, float x, float y, float r, boolean ring) {
        fill.setColor(0xFF0B0F12);
        cv.drawCircle(x, y, r * 1.25f, fill);
        fill.setColor(Ui.BEST);
        cv.drawCircle(x, y, r, fill);
        if (ring) { fill.setColor(0xFF0B0F12); cv.drawCircle(x, y, r * .5f, fill); }
    }

    private static int clamp(int v) { return v < 0 ? 0 : v > 255 ? 255 : v; }

    private void thin(Canvas cv, float c, Mark m) {
        float x1 = (m.from % 8 + .5f) * c, y1 = (m.from / 8 + .5f) * c;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(c * .04f);
        p.setColor((m.color & 0xFFFFFF) | 0xB0000000);
        if (m.to < 0) { cv.drawCircle(x1, y1, c * .44f, p); return; }
        float x2 = (m.to % 8 + .5f) * c, y2 = (m.to / 8 + .5f) * c, len = (float) Math.hypot(x2 - x1, y2 - y1);
        float ux = (x2 - x1) / len, uy = (y2 - y1) / len, h = c * .15f;
        x1 += ux * c * .3f; y1 += uy * c * .3f;
        Path q = new Path();
        q.moveTo(x1, y1); q.lineTo(x2, y2);
        q.moveTo(x2 - (ux + uy) * h, y2 - (uy - ux) * h); q.lineTo(x2, y2); q.lineTo(x2 - (ux - uy) * h, y2 - (uy + ux) * h);
        cv.drawPath(q, p);
    }

    @Override protected void onDraw(Canvas cv) {
        float c = getWidth() / 8f;
        if (style == PULSE && !peek) { pulse(cv, c); return; }
        if (style == LITE && !peek) {                    // two still dots: a ring by the piece, a full dot on the target
            for (Mark m : marks) {
                float r = c * .085f;
                dot(cv, (m.from % 8 + .86f) * c, (m.from / 8 + .14f) * c, r, true);
                if (m.to >= 0) dot(cv, (m.to % 8 + .86f) * c, (m.to / 8 + .14f) * c, r, false);
                break;
            }
            return;
        }
        if (style == WHISPER && !peek) {
            if (SystemClock.uptimeMillis() - since < ARRIVE) postInvalidateOnAnimation();
            boolean first = true;
            for (Mark m : marks) {                       // only the best move and the threat, alternatives stay in the panel
                boolean threat = m.color == Ui.THREAT;
                if (!threat && !first) continue;
                if (!threat) first = false;
                whisper(cv, c, m.from, false, threat);
                if (m.to >= 0) whisper(cv, c, m.to, true, threat);
            }
            return;
        }
        if (style != BOLD) { for (int i = marks.size() - 1; i >= 0; i--) thin(cv, c, marks.get(i)); return; }
        for (int i = marks.size() - 1; i >= 0; i--) {
            Mark m = marks.get(i);
            float x1 = (m.from % 8 + .5f) * c, y1 = (m.from / 8 + .5f) * c;
            if (m.to < 0) {
                Paint p = new Paint(edge);
                p.setStrokeWidth(c * .15f); cv.drawCircle(x1, y1, c * .42f, p);
                p.setColor(m.color); p.setStrokeWidth(c * .10f); cv.drawCircle(x1, y1, c * .42f, p);
                continue;
            }
            float x2 = (m.to % 8 + .5f) * c, y2 = (m.to / 8 + .5f) * c;
            float len = (float) Math.hypot(x2 - x1, y2 - y1), ux = (x2 - x1) / len, uy = (y2 - y1) / len;
            float w = c * m.width / 2, hl = c * .40f, hw = w + c * .14f;
            float sx = x1 + ux * c * .12f, sy = y1 + uy * c * .12f, tx = x2 + ux * c * .12f, ty = y2 + uy * c * .12f;
            float nx = tx - ux * hl, ny = ty - uy * hl;
            Path p = new Path();
            p.moveTo(sx - uy * w * .7f, sy + ux * w * .7f);
            p.lineTo(nx - uy * w, ny + ux * w);
            p.lineTo(nx - uy * hw, ny + ux * hw);
            p.lineTo(tx, ty);
            p.lineTo(nx + uy * hw, ny - ux * hw);
            p.lineTo(nx + uy * w, ny - ux * w);
            p.lineTo(sx + uy * w * .7f, sy - ux * w * .7f);
            p.close();
            edge.setStrokeWidth(c * .045f);
            cv.drawPath(p, edge);
            fill.setColor(m.color);
            cv.drawPath(p, fill);
            if (m.label != null) {
                float lx = x1 + ux * c * .30f, ly = y1 + uy * c * .30f, r = c * .16f;
                fill.setColor(Ui.IVORY);
                cv.drawCircle(lx, ly, r, fill);
                txt.setTextSize(c * .24f);
                cv.drawText(m.label, lx, ly + c * .085f, txt);
            }
        }
    }
}
