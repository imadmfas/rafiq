package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/**
 * عرض الإضاءة — an on-screen light show on the head-unit display: animated color
 * waves, pulses and strobe-free gradients. Tap to change pattern. This lights the
 * screen only and does not control the car's lamps.
 */
public class LightShowActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getAttributes().screenBrightness = 1f;
        setContentView(new Show(this));
    }

    private static class Show extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float t;
        private int pattern;

        Show(android.content.Context c) { super(c); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) pattern = (pattern + 1) % 4;
            return true;
        }

        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            t += 0.02f;
            switch (pattern) {
                case 0: { // flowing gradient
                    float hue = (t * 40) % 360;
                    int c1 = Color.HSVToColor(new float[]{hue, 1f, 1f});
                    int c2 = Color.HSVToColor(new float[]{(hue + 90) % 360, 1f, 1f});
                    p.setShader(new LinearGradient(0, 0, w, h, c1, c2, Shader.TileMode.CLAMP));
                    cv.drawRect(0, 0, w, h, p);
                    p.setShader(null);
                    break;
                }
                case 1: { // pulsing color
                    float hue = (t * 60) % 360;
                    float v = 0.5f + 0.5f * (float) Math.sin(t * 3);
                    cv.drawColor(Color.HSVToColor(new float[]{hue, 1f, v}));
                    break;
                }
                case 2: { // moving bars
                    cv.drawColor(Color.BLACK);
                    int n = 7;
                    for (int i = 0; i < n; i++) {
                        float hue = (t * 50 + i * 360f / n) % 360;
                        p.setColor(Color.HSVToColor(new float[]{hue, 1f, 1f}));
                        float x = ((t * 200 + i * w / (float) n) % (w + 200)) - 100;
                        cv.drawRect(x, 0, x + w / (float) n * 0.6f, h, p);
                    }
                    break;
                }
                default: { // radial pulse rings
                    cv.drawColor(Color.rgb(8, 8, 16));
                    float cx = w / 2f, cy = h / 2f;
                    for (int i = 6; i >= 0; i--) {
                        float phase = (t * 1.5f + i * 0.5f);
                        float rad = (phase % 3) / 3f * Math.max(w, h);
                        float hue = (t * 40 + i * 40) % 360;
                        p.setColor(Color.HSVToColor(new float[]{hue, 1f, 1f}));
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(18);
                        cv.drawCircle(cx, cy, rad, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                }
            }
            postInvalidateOnAnimation();
        }
    }
}
