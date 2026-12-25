package com.madhoun.chesscoach;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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

    void set(List<Mark> m) { marks = m; invalidate(); }

    @Override protected void onDraw(Canvas cv) {
        float c = getWidth() / 8f;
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
