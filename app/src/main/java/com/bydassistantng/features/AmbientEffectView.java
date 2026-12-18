package com.bydassistantng.features;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/**
 * الواجهة المتحركة — the animated ambient layer behind the launcher, inspired by
 * the "interface studio" effects: flowing chevrons, arrow columns, moving dashes,
 * drifting dots, a pulsing halo, or a single sweeping arrow. Pure drawing; the
 * effect and speed come from {@link UiTheme}. Pass forcedEffect to preview one.
 */
public class AmbientEffectView extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float t;
    private int accent;
    private int forcedEffect = -1;
    private final Random rnd = new Random(7);
    private float[] dotX, dotY, dotS;

    public AmbientEffectView(Context c) { super(c); init(); }
    public AmbientEffectView(Context c, AttributeSet a) { super(c, a); init(); }
    private void init() { accent = UiTheme.theme(getContext()).accent; }

    public void setForcedEffect(int e) { forcedEffect = e; invalidate(); }

    private int effect() { return forcedEffect >= 0 ? forcedEffect : UiTheme.effect(getContext()); }

    @Override
    protected void onDraw(Canvas cv) {
        int e = effect();
        if (e == 0) return;                 // بدون
        float sp = UiTheme.effectSpeed(getContext());
        t += 0.016f * sp;
        int w = getWidth(), h = getHeight();
        switch (e) {
            case 1: chevrons(cv, w, h, false); break;   // أسهم متتابعة
            case 2: chevrons(cv, w, h, true); break;    // عمود أسهم
            case 3: dashes(cv, w, h); break;            // شرطات
            case 4: dots(cv, w, h); break;              // نقاط
            case 5: halo(cv, w, h); break;              // هالة
            case 6: arrow(cv, w, h); break;             // سهم واحد
            case 7: waves(cv, w, h); break;             // موجات
            case 8: rain(cv, w, h); break;              // مطر
            case 9: bubbles(cv, w, h); break;           // فقاعات
            default: grid(cv, w, h); break;             // شبكة
        }
        postInvalidateOnAnimation();
    }

    private void chevrons(Canvas cv, int w, int h, boolean columns) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(6));
        int lanes = columns ? 6 : 4;
        float laneW = w / (float) lanes;
        for (int lane = 0; lane < lanes; lane++) {
            float cx = laneW * lane + laneW / 2f;
            for (int i = 0; i < 8; i++) {
                float prog = (t * 120 + i * h / 8f + lane * 40) % (h + 120);
                float y = h - prog;
                float a = 1f - Math.abs(y - h * 0.5f) / (h * 0.6f);
                if (a <= 0) continue;
                p.setColor(withA(accent, (int) (a * 150)));
                float s = dp(24);
                cv.drawLine(cx - s, y + s * 0.7f, cx, y, p);
                cv.drawLine(cx + s, y + s * 0.7f, cx, y, p);
            }
        }
    }

    private void dashes(Canvas cv, int w, int h) {
        p.setStyle(Paint.Style.FILL);
        int cols = 10;
        float cw = w / (float) cols;
        for (int c = 0; c < cols; c++) {
            float x = cw * c + cw / 2f;
            for (int i = 0; i < 12; i++) {
                float prog = (t * 160 + i * h / 12f + c * 25) % (h + 80);
                float y = h - prog;
                float a = 0.5f + 0.5f * (float) Math.sin((y / h) * Math.PI);
                p.setColor(withA(accent, (int) (a * 110)));
                cv.drawRoundRect(x - dp(2), y, x + dp(2), y + dp(16), 6, 6, p);
            }
        }
    }

    private void dots(Canvas cv, int w, int h) {
        if (dotX == null || dotX.length == 0) {
            int n = 60; dotX = new float[n]; dotY = new float[n]; dotS = new float[n];
            for (int i = 0; i < n; i++) { dotX[i] = rnd.nextFloat(); dotY[i] = rnd.nextFloat(); dotS[i] = 0.3f + rnd.nextFloat(); }
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < dotX.length; i++) {
            float y = (dotY[i] - (t * 0.03f * dotS[i])) % 1f; if (y < 0) y += 1f;
            float a = 0.4f + 0.4f * (float) Math.sin(t * 2 + i);
            p.setColor(withA(accent, (int) (a * 120)));
            cv.drawCircle(dotX[i] * w, y * h, dp(3) * dotS[i], p);
        }
    }

    private void halo(Canvas cv, int w, int h) {
        float cx = w / 2f, cy = h * 0.42f;
        for (int i = 4; i >= 0; i--) {
            float phase = (t * 0.6f + i * 0.4f) % 2f;
            float rad = phase / 2f * Math.max(w, h) * 0.7f;
            int a = (int) ((1f - phase / 2f) * 90);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(10));
            p.setColor(withA(accent, a));
            cv.drawCircle(cx, cy, rad, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx, cy, dp(120), withA(accent, 70), withA(accent, 0), Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, dp(120), p);
        p.setShader(null);
    }

    private void arrow(Canvas cv, int w, int h) {
        float prog = (t * 0.25f) % 1f;
        float y = h - prog * (h + dp(120));
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(10));
        float a = (float) Math.sin(prog * Math.PI);
        p.setColor(withA(accent, (int) (a * 140)));
        float cx = w / 2f, s = dp(60);
        cv.drawLine(cx - s, y + s, cx, y, p);
        cv.drawLine(cx + s, y + s, cx, y, p);
        cv.drawLine(cx, y, cx, y + s * 1.6f, p);
    }

    private void waves(Canvas cv, int w, int h) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(4));
        for (int k = 0; k < 4; k++) {
            float baseY = h * (0.3f + k * 0.18f);
            int a = 120 - k * 20;
            p.setColor(withA(accent, Math.max(30, a)));
            android.graphics.Path path = new android.graphics.Path();
            for (int x = 0; x <= w; x += 20) {
                float y = baseY + (float) Math.sin((x / (double) w) * 6.28 * 2 + t * 2 + k) * dp(18);
                if (x == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            cv.drawPath(path, p);
        }
    }

    private void rain(Canvas cv, int w, int h) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2));
        if (dotX == null || dotX.length == 0) {
            int n = 70; dotX = new float[n]; dotY = new float[n]; dotS = new float[n];
            for (int i = 0; i < n; i++) { dotX[i] = rnd.nextFloat(); dotY[i] = rnd.nextFloat(); dotS[i] = 0.5f + rnd.nextFloat(); }
        }
        for (int i = 0; i < dotX.length; i++) {
            float y = (dotY[i] + t * 0.08f * dotS[i]) % 1f;
            float x = dotX[i] * w;
            p.setColor(withA(accent, (int) (80 * dotS[i])));
            cv.drawLine(x, y * h, x + dp(3), y * h + dp(18) * dotS[i], p);
        }
    }

    private void bubbles(Canvas cv, int w, int h) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2));
        if (dotX == null || dotX.length == 0) {
            int n = 40; dotX = new float[n]; dotY = new float[n]; dotS = new float[n];
            for (int i = 0; i < n; i++) { dotX[i] = rnd.nextFloat(); dotY[i] = rnd.nextFloat(); dotS[i] = 0.4f + rnd.nextFloat(); }
        }
        for (int i = 0; i < dotX.length; i++) {
            float y = (dotY[i] - t * 0.04f * dotS[i]) % 1f; if (y < 0) y += 1f;
            float wob = (float) Math.sin(t * 2 + i) * dp(8);
            p.setColor(withA(accent, (int) (90 * dotS[i])));
            cv.drawCircle(dotX[i] * w + wob, y * h, dp(10) * dotS[i], p);
        }
    }

    private void grid(Canvas cv, int w, int h) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(2));
        float step = dp(48);
        for (float x = 0; x < w; x += step) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(t * 2 + x / step);
            p.setColor(withA(accent, (int) (pulse * 70)));
            cv.drawLine(x, 0, x, h, p);
        }
        for (float y = 0; y < h; y += step) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(t * 2 + y / step + 1);
            p.setColor(withA(accent, (int) (pulse * 70)));
            cv.drawLine(0, y, w, y, p);
        }
    }

    private int withA(int col, int a) { return Color.argb(Math.max(0, Math.min(255, a)), Color.red(col), Color.green(col), Color.blue(col)); }
    private float dp(int v) { return v * getResources().getDisplayMetrics().density; }
}
