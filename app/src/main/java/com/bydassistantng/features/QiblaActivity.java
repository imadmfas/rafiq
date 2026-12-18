package com.bydassistantng.features;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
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
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

/**
 * محدِّد القبلة — compass dial with a Qibla marker, using the magnetometer.
 * No permission needed. If the device has no compass sensor it shows the
 * Qibla bearing as a number so the user can use a separate compass.
 */
public class QiblaActivity extends Activity implements SensorEventListener {

    private SensorManager sm;
    private Sensor rotation, accel, mag;
    private final float[] accelV = new float[3];
    private final float[] magV = new float[3];
    private boolean haveAccel, haveMag, haveRotation;
    private float heading;      // device azimuth from north
    private double qiblaBearing;
    private int city;
    private SharedPreferences prefs;
    private Dial dial;
    private TextView info;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("prayer", MODE_PRIVATE);
        city = prefs.getInt("city", 0);
        qiblaBearing = Cities.qibla(Cities.COORDS[city][0], Cities.COORDS[city][1]);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("محدِّد القبلة");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        Spinner citySpin = new Spinner(this);
        citySpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, Cities.NAMES));
        citySpin.setSelection(city);
        root.addView(citySpin);

        dial = new Dial(this);
        root.addView(dial, new LinearLayout.LayoutParams(-1, 0, 1f));

        info = new TextView(this);
        info.setTextSize(16);
        info.setTextColor(Color.rgb(180, 200, 220));
        info.setGravity(Gravity.CENTER);
        root.addView(info);

        setContentView(root);

        citySpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                city = pos;
                prefs.edit().putInt("city", pos).apply();
                qiblaBearing = Cities.qibla(Cities.COORDS[pos][0], Cities.COORDS[pos][1]);
                refresh();
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });

        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sm != null) {
            rotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        }
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sm == null) return;
        if (rotation != null) sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI);
        else {
            if (accel != null) sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI);
            if (mag != null) sm.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] r = new float[9];
            SensorManager.getRotationMatrixFromVector(r, e.values);
            float[] o = new float[3];
            SensorManager.getOrientation(r, o);
            heading = (float) ((Math.toDegrees(o[0]) + 360) % 360);
            haveRotation = true;
        } else if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(e.values, 0, accelV, 0, 3);
            haveAccel = true;
        } else if (e.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(e.values, 0, magV, 0, 3);
            haveMag = true;
        }
        if (!haveRotation && haveAccel && haveMag) {
            float[] r = new float[9], inc = new float[9];
            if (SensorManager.getRotationMatrix(r, inc, accelV, magV)) {
                float[] o = new float[3];
                SensorManager.getOrientation(r, o);
                heading = (float) ((Math.toDegrees(o[0]) + 360) % 360);
            }
        }
        refresh();
    }

    private void refresh() {
        boolean hasCompass = sm != null && (rotation != null || (accel != null && mag != null));
        if (hasCompass) {
            double diff = (qiblaBearing - heading + 360) % 360;
            String dir = diff < 3 || diff > 357 ? "أنت متّجه إلى القبلة ✓" :
                    (diff <= 180 ? "استدر يمينًا " + (int) diff + "°" : "استدر يسارًا " + (int) (360 - diff) + "°");
            info.setText("اتجاه القبلة من " + Cities.NAMES[city] + ": " + (int) Math.round(qiblaBearing)
                    + "°  —  " + dir + "\nضع الجهاز مستويًا بعيدًا عن المعادن.");
        } else {
            info.setText("لا يوجد حسّاس بوصلة في الشاشة.\nاتجاه القبلة من " + Cities.NAMES[city]
                    + " هو " + (int) Math.round(qiblaBearing) + "° من الشمال — استعن ببوصلة.");
        }
        if (dial != null) dial.invalidate();
    }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    /** A simple compass dial with N/E/S/W and a green Qibla needle. */
    private class Dial extends View {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint needle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

        Dial(Context c) {
            super(c);
            ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(dp(3)); ring.setColor(Color.rgb(70, 90, 110));
            tick.setColor(Color.rgb(150, 170, 190)); tick.setStrokeWidth(dp(2));
            needle.setColor(Color.rgb(90, 220, 150)); needle.setStrokeWidth(dp(6));
            needle.setStyle(Paint.Style.FILL);
            text.setColor(Color.WHITE); text.setTextAlign(Paint.Align.CENTER); text.setTextSize(dp(18));
        }

        @Override
        protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float rad = Math.min(w, h) / 2f - dp(24);
            cv.drawCircle(cx, cy, rad, ring);
            // rotate dial so north points up relative to device heading
            for (int d = 0; d < 360; d += 30) {
                double ang = Math.toRadians(d - heading - 90);
                float x1 = cx + (float) Math.cos(ang) * (rad - dp(14));
                float y1 = cy + (float) Math.sin(ang) * (rad - dp(14));
                float x2 = cx + (float) Math.cos(ang) * rad;
                float y2 = cy + (float) Math.sin(ang) * rad;
                cv.drawLine(x1, y1, x2, y2, tick);
            }
            String[] card = {"ش", "ق", "ج", "غ"};
            for (int i = 0; i < 4; i++) {
                double ang = Math.toRadians(i * 90 - heading - 90);
                float x = cx + (float) Math.cos(ang) * (rad - dp(36));
                float y = cy + (float) Math.sin(ang) * (rad - dp(36)) + dp(6);
                cv.drawText(card[i], x, y, text);
            }
            // qibla needle
            double qang = Math.toRadians(qiblaBearing - heading - 90);
            float qx = cx + (float) Math.cos(qang) * (rad - dp(20));
            float qy = cy + (float) Math.sin(qang) * (rad - dp(20));
            needle.setStrokeWidth(dp(6));
            cv.drawLine(cx, cy, qx, qy, needle);
            cv.drawCircle(qx, qy, dp(10), needle);
            cv.drawCircle(cx, cy, dp(6), needle);
        }
    }
}
