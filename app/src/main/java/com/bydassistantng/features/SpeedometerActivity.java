package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * السرعة الرقمية (HUD) — a large GPS speed readout with a mirror (HUD) mode that
 * flips the digits horizontally so they read correctly when reflected on the
 * windshield. Measurement only; it does not touch the car.
 */
public class SpeedometerActivity extends Activity implements LocationListener {

    private LocationManager lm;
    private TextView speed, info;
    private boolean hud;
    private double maxKmh;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.BLACK);
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        speed = new TextView(this);
        speed.setTextColor(Color.rgb(120, 230, 160));
        speed.setTextSize(140);
        speed.setTypeface(Typeface.DEFAULT_BOLD);
        speed.setGravity(Gravity.CENTER);
        speed.setText("0");
        root.addView(speed);

        TextView unit = new TextView(this);
        unit.setText("كم/س"); unit.setTextColor(Color.rgb(140,160,180)); unit.setTextSize(22);
        unit.setGravity(Gravity.CENTER);
        root.addView(unit);

        info = new TextView(this);
        info.setTextColor(Color.rgb(170,190,210)); info.setGravity(Gravity.CENTER);
        info.setPadding(0, UiTheme.dp(this,12), 0, UiTheme.dp(this,12));
        root.addView(info);

        Button hudBtn = new Button(this);
        hudBtn.setText("وضع الزجاج الأمامي (HUD)");
        hudBtn.setTextColor(Color.WHITE); hudBtn.setBackgroundColor(Color.rgb(30, 60, 50));
        root.addView(hudBtn);

        setContentView(root);
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        hudBtn.setOnClickListener(v -> {
            hud = !hud;
            speed.setScaleX(hud ? -1f : 1f);  // mirror horizontally for windshield reflection
            unit.setScaleX(hud ? -1f : 1f);
        });

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 25);
        else startGps();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 25 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) startGps();
        else info.setText("يلزم إذن الموقع لقياس السرعة");
    }

    private void startGps() {
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this); info.setText("جارٍ تحديد الموقع…"); }
        catch (SecurityException e) { info.setText("تعذّر تشغيل GPS"); }
    }

    @Override public void onLocationChanged(Location loc) {
        double kmh = loc.hasSpeed() ? loc.getSpeed() * 3.6 : 0;
        if (kmh > maxKmh) maxKmh = kmh;
        speed.setText(String.valueOf((int) Math.round(kmh)));
        info.setText(String.format("أقصى سرعة: %.0f كم/س", maxKmh));
    }

    @Override protected void onPause() {
        super.onPause();
        try { if (lm != null) lm.removeUpdates(this); } catch (Exception ignored) { }
    }
    @Override public void onProviderDisabled(String p) { info.setText("GPS متوقّف — فعّله من الإعدادات"); }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
}
