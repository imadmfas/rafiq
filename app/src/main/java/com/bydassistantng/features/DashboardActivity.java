package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * لوحة القيادة — a live driving dashboard combining GPS speed, max speed, heading
 * (compass), longitudinal/lateral G-force and the clock in one screen. Read-only.
 */
public class DashboardActivity extends Activity implements SensorEventListener, LocationListener {

    private LocationManager lm;
    private SensorManager sm;
    private Sensor rot, accel;
    private TextView speedV, maxV, headV, gV, clockV;
    private double kmh, maxKmh, heading;
    private final float[] g = new float[3];
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("لوحة القيادة");
        title.setTextColor(Color.WHITE); title.setTextSize(22); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));

        speedV = cell(grid, "السرعة", "0", "كم/س");
        maxV = cell(grid, "أقصى سرعة", "0", "كم/س");
        headV = cell(grid, "الاتجاه", "—", "");
        gV = cell(grid, "قوى G", "0.0", "ط/ع");
        clockV = cell(grid, "الساعة", "--:--", "");
        cellStatic(grid, "ثبّت الجهاز", "أفقيًّا", "");

        setContentView(root);
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sm != null) { rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR); accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); }

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 31);
    }

    @Override protected void onResume() {
        super.onResume();
        if (sm != null) {
            if (rot != null) sm.registerListener(this, rot, SensorManager.SENSOR_DELAY_UI);
            if (accel != null) sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI);
        }
        try { if (lm != null && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this); } catch (SecurityException ignored) { }
        h.post(clock);
    }

    @Override protected void onPause() {
        super.onPause();
        if (sm != null) sm.unregisterListener(this);
        try { if (lm != null) lm.removeUpdates(this); } catch (Exception ignored) { }
        h.removeCallbacks(clock);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 31 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) onResume();
    }

    private final Runnable clock = new Runnable() {
        public void run() {
            clockV.setText(new SimpleDateFormat("hh:mm:ss", Locale.US).format(new Date()));
            h.postDelayed(this, 1000);
        }
    };

    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] m = new float[9]; SensorManager.getRotationMatrixFromVector(m, e.values);
            float[] o = new float[3]; SensorManager.getOrientation(m, o);
            heading = (Math.toDegrees(o[0]) + 360) % 360;
            headV.setText((int) Math.round(heading) + "° " + dir(heading));
        } else if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            for (int i = 0; i < 3; i++) g[i] = 0.8f * g[i] + 0.2f * e.values[i];
            double lat = Math.hypot(g[0], g[1]) / 9.81;
            gV.setText(String.format(Locale.US, "%.1f", lat));
        }
    }

    @Override public void onLocationChanged(Location loc) {
        kmh = loc.hasSpeed() ? loc.getSpeed() * 3.6 : 0;
        if (kmh > maxKmh) maxKmh = kmh;
        speedV.setText(String.valueOf((int) Math.round(kmh)));
        maxV.setText(String.valueOf((int) Math.round(maxKmh)));
    }

    private String dir(double deg) {
        String[] d = {"شمال", "شمال شرق", "شرق", "جنوب شرق", "جنوب", "جنوب غرب", "غرب", "شمال غرب"};
        return d[(int) Math.round(deg / 45) % 8];
    }

    private TextView cell(GridLayout grid, String label, String val, String unit) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL); c.setGravity(Gravity.CENTER);
        c.setBackground(UiTheme.tileBg(this, 0xFF2E3A4A));
        TextView l = new TextView(this); l.setText(label); l.setTextColor(Color.rgb(170,190,210)); l.setTextSize(14); l.setGravity(Gravity.CENTER);
        TextView v = new TextView(this); v.setText(val); v.setTextColor(Color.rgb(120,220,170)); v.setTextSize(40); v.setTypeface(Typeface.DEFAULT_BOLD); v.setGravity(Gravity.CENTER);
        TextView u = new TextView(this); u.setText(unit); u.setTextColor(Color.rgb(150,170,190)); u.setTextSize(12); u.setGravity(Gravity.CENTER);
        c.addView(l); c.addView(v); c.addView(u);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = (getResources().getDisplayMetrics().widthPixels - UiTheme.dp(this,14)*2 - UiTheme.dp(this,16)) / 2;
        lp.height = UiTheme.dp(this, 120);
        lp.setMargins(UiTheme.dp(this,4),UiTheme.dp(this,4),UiTheme.dp(this,4),UiTheme.dp(this,4));
        c.setLayoutParams(lp);
        grid.addView(c);
        return v;
    }
    private void cellStatic(GridLayout grid, String a, String b2, String c) { cell(grid, a, b2, c).setTextSize(24); }

    @Override public void onAccuracyChanged(Sensor s, int a) { }
    @Override public void onProviderDisabled(String p) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
}
