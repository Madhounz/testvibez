package com.madhoun.chesscoach;

import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Handler;
import android.os.HandlerThread;
import com.madhoun.chesscoach.core.BoardFinder;
import com.madhoun.chesscoach.core.BoardReader;
import com.madhoun.chesscoach.core.Frame;
import com.madhoun.chesscoach.core.Luma;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Keeps the newest screen image. Android only sends a new one when something on screen changes. */
final class Capture {
    final int w, h;
    private final HandlerThread thread = new HandlerThread("capture");
    private final ImageReader reader;
    private final VirtualDisplay display;
    private Image latest;
    private boolean closed;

    Capture(MediaProjection mp, int w, int h, int dpi) {
        this.w = w; this.h = h;
        thread.start();
        Handler hd = new Handler(thread.getLooper());
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3);
        reader.setOnImageAvailableListener(r -> {
            synchronized (this) {
                if (closed) return;
                Image i = r.acquireLatestImage();
                if (i == null) return;
                if (latest != null) latest.close();
                latest = i;
            }
        }, hd);
        display = mp.createVirtualDisplay("coach", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, hd);
    }

    synchronized Frame grab() {
        if (latest == null) return null;
        Image.Plane p = latest.getPlanes()[0];
        int stride = p.getRowStride() / 4;
        ByteBuffer b = p.getBuffer().order(ByteOrder.LITTLE_ENDIAN);
        b.rewind();
        java.nio.IntBuffer ib = b.asIntBuffer();
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) { ib.position(y * stride); ib.get(px, y * w, w); }
        return new Frame(px, w, h);
    }

    /** Fingerprint straight from the buffer, no copy. */
    synchronized byte[] print(BoardFinder.Box box) {
        if (latest == null) return null;
        Image.Plane p = latest.getPlanes()[0];
        final int stride = p.getRowStride();
        final ByteBuffer b = p.getBuffer().order(ByteOrder.LITTLE_ENDIAN);
        return BoardReader.print(new Luma() {
            @Override public int lumaAt(int x, int y) {
                x = Math.max(0, Math.min(w - 1, x)); y = Math.max(0, Math.min(h - 1, y));
                return Frame.luma(b.getInt(y * stride + x * 4));
            }
        }, box);
    }

    synchronized void close() {
        closed = true;
        display.release();
        if (latest != null) latest.close();
        latest = null;
        reader.close();
        thread.quitSafely();
    }
}
