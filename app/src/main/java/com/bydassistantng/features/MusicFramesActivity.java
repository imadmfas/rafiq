package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.audiofx.Visualizer;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * مؤثّر الموجات — a live audio visualizer driven by the output mix (FFT bars).
 * Needs microphone permission (required by the Android Visualizer API). Shows
 * whatever audio is playing on the head unit. No car access.
 */
public class MusicFramesActivity extends Activity {

    private Visualizer vis;
    private Bars bars;
    private TextView hint;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackground(UiTheme.contentBg(this));
        bars = new Bars(this);
        root.addView(bars);
        hint = new TextView(this);
        hint.setTextColor(Color.rgb(200, 215, 230));
        hint.setText("شغّل صوتًا لرؤية المؤثّر");
        hint.setPadding(UiTheme.dp(this,16), UiTheme.dp(this,16), 0, 0);
        root.addView(hint);
        setContentView(root);

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 17);
        else startVisualizer();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 17 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) startVisualizer();
        else hint.setText("يلزم إذن الميكروفون لتشغيل المؤثّر (شرط من نظام أندرويد)");
    }

    private void startVisualizer() {
        try {
            vis = new Visualizer(0);
            vis.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            vis.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                public void onWaveFormDataCapture(Visualizer v, byte[] w, int sr) { }
                public void onFftDataCapture(Visualizer v, byte[] fft, int sr) { bars.update(fft); }
            }, Visualizer.getMaxCaptureRate() / 2, false, true);
            vis.setEnabled(true);
            hint.setText("");
        } catch (Exception e) {
            hint.setText("تعذّر تشغيل المؤثّر على هذا الجهاز");
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (vis != null) { try { vis.setEnabled(false); vis.release(); } catch (Exception ignored) { } }
    }

    private class Bars extends View {
        private byte[] fft;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Bars(android.content.Context c) { super(c); }
        void update(byte[] f) { fft = f; postInvalidate(); }
        @Override protected void onDraw(Canvas cv) {
            if (fft == null) return;
            int w = getWidth(), h = getHeight();
            int n = 48;
            float bw = (float) w / n;
            int accent = UiTheme.theme(getContext()).accent;
            for (int i = 0; i < n; i++) {
                int idx = 2 + i * 2;
                if (idx + 1 >= fft.length) break;
                float mag = (float) Math.hypot(fft[idx], fft[idx + 1]);
                float bh = Math.min(h, mag / 140f * h);
                float hue = 200 + (i / (float) n) * 140;
                p.setColor(blend(accent, Color.HSVToColor(new float[]{hue % 360, 0.7f, 1f}), i / (float) n));
                float x = i * bw;
                cv.drawRoundRect(x + 2, h - bh, x + bw - 2, h, 6, 6, p);
            }
        }
        private int blend(int a, int b, float t) {
            return Color.rgb(
                    (int) (Color.red(a) * (1 - t) + Color.red(b) * t),
                    (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
                    (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
        }
    }
}
