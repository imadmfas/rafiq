package com.bydassistantng.features;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * ميزان استواء السيارة — an off-road inclinometer / bubble level from the
 * accelerometer: shows pitch (صعود/نزول) and roll (ميلان جانبي) in degrees.
 * Self-contained, no permission.
 */
public class CarLevelActivity extends Activity implements SensorEventListener {

    private SensorManager sm;
    private Sensor accel;
    private final float[] g = new float[3];
    private float pitch, roll;
    private Bubble bubble;
    private TextView readout;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("ميزان استواء السيارة");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        bubble = new Bubble(this);
        root.addView(bubble, new LinearLayout.LayoutParams(-1, 0, 1f));

        readout = new TextView(this);
        readout.setTextSize(20);
        readout.setTextColor(Color.rgb(120, 220, 170));
        readout.setGravity(Gravity.CENTER);
        root.addView(readout);

        TextView hint = new TextView(this);
        hint.setText("ثبّت الجهاز مستويًا في السيارة على سطح أفقي لأفضل قراءة.");
        hint.setTextColor(Color.rgb(160, 180, 200));
        hint.setTextSize(13);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint);

        setContentView(root);
        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sm != null) accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    }

    @Override protected void onResume() {
        super.onResume();
        if (sm != null && accel != null) sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI);
    }

    @Override protected void onPause() { super.onPause(); if (sm != null) sm.unregisterListener(this); }

    @Override public void onSensorChanged(SensorEvent e) {
        for (int i = 0; i < 3; i++) g[i] = 0.85f * g[i] + 0.15f * e.values[i];
        pitch = (float) Math.toDegrees(Math.atan2(-g[1], Math.sqrt(g[0] * g[0] + g[2] * g[2])));
        roll = (float) Math.toDegrees(Math.atan2(g[0], g[2]));
        float rollShown = roll; // normalize to around 0 when flat screen-up
        if (rollShown > 90) rollShown = 180 - rollShown;
        else if (rollShown < -90) rollShown = -180 - rollShown;
        readout.setText(String.format("الميل الأمامي: %+.1f°    الميل الجانبي: %+.1f°", pitch, rollShown));
        bubble.set(pitch, rollShown);
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private class Bubble extends View {
        private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ok = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint off = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float p, r;

        Bubble(Context c) {
            super(c);
            grid.setStyle(Paint.Style.STROKE); grid.setStrokeWidth(dp(2)); grid.setColor(Color.rgb(70, 90, 110));
            ok.setColor(Color.rgb(90, 220, 150));
            off.setColor(Color.rgb(230, 150, 90));
        }

        void set(float pitch, float roll) { p = pitch; r = roll; invalidate(); }

        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float rad = Math.min(w, h) / 2f - dp(16);
            cv.drawCircle(cx, cy, rad, grid);
            cv.drawCircle(cx, cy, rad * 0.5f, grid);
            cv.drawCircle(cx, cy, dp(24), grid);
            cv.drawLine(cx - rad, cy, cx + rad, cy, grid);
            cv.drawLine(cx, cy - rad, cx, cy + rad, grid);
            float dx = Math.max(-1, Math.min(1, r / 30f)) * rad;
            float dy = Math.max(-1, Math.min(1, p / 30f)) * rad;
            boolean level = Math.abs(p) < 2 && Math.abs(r) < 2;
            cv.drawCircle(cx + dx, cy - dy, dp(18), level ? ok : off);
        }
    }
}
