package com.madhoun.chesscoach;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.widget.ImageView;

/** Shows a rendered board where a chess app would be. Debug builds only. */
public class TestBoard extends Activity {
    private ImageView v;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        v = new ImageView(this);
        v.setBackgroundColor(0xFF302E2B);
        v.setOnTouchListener((x, e) -> { if (e.getAction() == MotionEvent.ACTION_DOWN) Log.i("ChessCoach", "TOUCH reached app " + (int) e.getRawX() + "," + (int) e.getRawY()); return true; });
        setContentView(v);
        onNewIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent i) {
        try { v.setImageBitmap(BitmapFactory.decodeStream(getAssets().open(i.getStringExtra("img")))); } catch (Exception e) { throw new RuntimeException(e); }
    }
}
