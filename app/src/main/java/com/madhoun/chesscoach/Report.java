package com.madhoun.chesscoach;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.provider.MediaStore;
import com.madhoun.chesscoach.core.Frame;
import java.io.IOException;
import java.io.OutputStream;

/** The captured screen with the coach's own notes printed underneath. */
final class Report {
    static void save(Context c, Frame f, String text) throws IOException {
        if (f == null) throw new IOException("no screen picture yet");
        int[] px = new int[f.px.length];
        for (int i = 0; i < px.length; i++) { int p = f.px[i]; px[i] = 0xFF000000 | (p & 255) << 16 | (p & 0xFF00) | (p >> 16) & 255; }
        String[] lines = text.split("\n");
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTextSize(f.w / 42f);
        t.setColor(Ui.IVORY);
        float lh = t.getTextSize() * 1.5f;
        Bitmap b = Bitmap.createBitmap(f.w, f.h + Math.round(lh * (lines.length + 1)), Bitmap.Config.ARGB_8888);
        b.eraseColor(Ui.INK);
        b.setPixels(px, 0, f.w, 0, 0, f.w, f.h);
        Canvas cv = new Canvas(b);
        for (int i = 0; i < lines.length; i++) cv.drawText(lines[i], 12, f.h + lh * (i + 1), t);
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, "coach-report-" + System.currentTimeMillis() + ".png");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ChessCoach");
        Uri u = c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (u == null) throw new IOException("gallery refused");
        try (OutputStream o = c.getContentResolver().openOutputStream(u)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
