package com.madhoun.chesscoach;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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

    static final int BOLD = 0, WHISPER = 1;
    private static final long HALF = 200, CYCLE = 5000;  // one flash per square, back to back, then a long rest
    private static final int PEAK = 42;                  // every pulse gets this bright, however faint the marks are
    private static final int[] REST = {3, 9, 18};        // marks between pulses
    private long since;
    private boolean flash;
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

    void set(List<Mark> m) { marks = m; since = SystemClock.uptimeMillis(); invalidate(); }

    /** 0 at rest, 1 at the top of the flash. The piece goes first, its target follows at once. */
    private float beat(boolean target) {
        long t = (SystemClock.uptimeMillis() - since) % CYCLE - (target ? HALF : 0);
        if (!flash || t <= 0 || t >= HALF) return 0;
        float s = (float) Math.sin(Math.PI * t / HALF);
        return s * s;                                    // swells in and out softly
    }

    void look(int style, boolean flash, int tone, int[] base) { this.style = style; this.flash = flash; this.tone = tone; if (base != null) this.base = base; invalidate(); }
    void peek(boolean on) { peek = on; invalidate(); }

    /**
     * Marks a square in its own colour, only a little lighter or darker, always in the same corner. Close up the eye
     * finds it at once because it knows where to look. From further away it is too small and too soft to separate
     * from the board.
     */
    private void whisper(Canvas cv, float c, int cell, boolean target, boolean threat) {
        int b = base[cell], r = (b >> 16) & 255, g = (b >> 8) & 255, l = b & 255;
        int luma = (r * 77 + g * 150 + l * 29) >> 8, d = flash && !threat ? REST[tone] : SHIFT[tone];
        float beat = threat ? 0 : beat(target);
        d += Math.round((PEAK - d) * beat);
        if (luma > 165) d = -d;                          // light squares get a shade, dark squares a glint
        int warm = threat ? Math.abs(d) * 2 / 3 : 0;     // a threat leans slightly to red
        fill.setColor(0xFF000000 | clamp(r + d + warm) << 16 | clamp(g + d - warm / 2) << 8 | clamp(l + d - warm / 2));
        float x = (cell % 8 + (threat ? 0 : 1)) * c, y = (cell / 8 + (threat ? 1 : 0)) * c, s = threat ? 1 : -1;
        float in = c * .035f, len = c * (flash && !threat ? .145f + .035f * beat : .20f), th = c * .035f;
        x += s * in; y -= s * in;
        Path p = new Path();
        p.moveTo(x, y);
        p.lineTo(x + s * len, y);
        if (target || (flash && !threat)) p.lineTo(x, y - s * len);            // folded corner
        else {                                           // thin bracket
            p.lineTo(x + s * len, y - s * th);
            p.lineTo(x + s * th, y - s * th);
            p.lineTo(x + s * th, y - s * len);
            p.lineTo(x, y - s * len);
        }
        p.close();
        cv.drawPath(p, fill);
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
        if (style == WHISPER && !peek) {
            if (flash && !marks.isEmpty()) {
                long t = (SystemClock.uptimeMillis() - since) % CYCLE;
                if (t < 2 * HALF) postInvalidateOnAnimation(); else postInvalidateDelayed(CYCLE - t);
            }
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
