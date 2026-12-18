package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * مقياس الضجيج — an approximate sound-level meter (dB) from the microphone. Values
 * are relative, not calibrated. Needs the microphone permission.
 */
public class SoundMeterActivity extends Activity {

    private AudioRecord recorder;
    private volatile boolean running;
    private TextView dbView;
    private Meter meter;
    private double peak;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("مقياس الضجيج");
        title.setTextColor(Color.WHITE); title.setTextSize(22); title.setTypeface(Typeface_DEFAULT_BOLD());
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        dbView = new TextView(this);
        dbView.setTextColor(Color.rgb(120, 220, 170)); dbView.setTextSize(80);
        dbView.setGravity(Gravity.CENTER); dbView.setText("—");
        root.addView(dbView);

        TextView unit = new TextView(this);
        unit.setText("ديسيبل (تقريبي)"); unit.setTextColor(Color.rgb(160,180,200)); unit.setGravity(Gravity.CENTER);
        root.addView(unit);

        meter = new Meter(this);
        root.addView(meter, new LinearLayout.LayoutParams(-1, UiTheme.dp(this, 40)));

        setContentView(root);

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 33);
        else start();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 33 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) start();
        else dbView.setText("؟");
    }

    private double level;

    private void start() {
        int min = AudioRecord.getMinBufferSize(44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        try {
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, 44100,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 4096));
            recorder.startRecording();
            running = true;
            new Thread(this::loop, "sound-meter").start();
        } catch (Exception e) { dbView.setText("خطأ"); }
    }

    private void loop() {
        short[] buf = new short[2048];
        while (running) {
            int n = recorder.read(buf, 0, buf.length);
            if (n > 0) {
                double sum = 0;
                for (int i = 0; i < n; i++) sum += (double) buf[i] * buf[i];
                double rms = Math.sqrt(sum / n);
                double db = rms > 0 ? 20 * Math.log10(rms) + 10 : 0;   // relative dB offset
                if (db < 0) db = 0;
                level = db;
                if (db > peak) peak = db;
                ui.post(() -> {
                    dbView.setText(String.valueOf((int) Math.round(level)));
                    meter.setLevel((float) (level / 100.0));
                });
            }
        }
    }

    private void stop() {
        running = false;
        if (recorder != null) { try { recorder.stop(); recorder.release(); } catch (Exception ignored) { } recorder = null; }
    }

    @Override protected void onPause() { super.onPause(); stop(); }

    private android.graphics.Typeface Typeface_DEFAULT_BOLD() { return android.graphics.Typeface.DEFAULT_BOLD; }

    private class Meter extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float lv;
        Meter(android.content.Context c) { super(c); }
        void setLevel(float l) { lv = Math.max(0, Math.min(1, l)); postInvalidate(); }
        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            p.setColor(Color.rgb(40, 50, 64)); cv.drawRoundRect(0, 0, w, h, 16, 16, p);
            int col = lv < 0.6 ? Color.rgb(90, 220, 150) : lv < 0.8 ? Color.rgb(235, 200, 90) : Color.rgb(235, 100, 80);
            p.setColor(col); cv.drawRoundRect(0, 0, w * lv, h, 16, 16, p);
        }
    }
}
