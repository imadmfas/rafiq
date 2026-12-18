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
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * عدّاد التسارع — a 0→100 km/h acceleration timer using GPS speed. Arm it, start
 * from standstill, and it records the time to reach the target speed. Measurement
 * only; it does not touch the car.
 */
public class RaceActivity extends Activity implements LocationListener {

    private LocationManager lm;
    private TextView speedView, resultView, statusView;
    private boolean armed, timing;
    private long startNs;
    private int target = 100;
    private double best = Double.MAX_VALUE;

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
        title.setText("عدّاد التسارع 0 ← 100");
        title.setTextColor(Color.WHITE); title.setTextSize(22); title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        speedView = new TextView(this);
        speedView.setTextColor(Color.WHITE); speedView.setTextSize(72); speedView.setTypeface(Typeface.DEFAULT_BOLD);
        speedView.setGravity(Gravity.CENTER); speedView.setText("0");
        root.addView(speedView);

        TextView unit = new TextView(this);
        unit.setText("كم/س"); unit.setTextColor(Color.rgb(170,190,210)); unit.setGravity(Gravity.CENTER);
        root.addView(unit);

        resultView = new TextView(this);
        resultView.setTextColor(Color.rgb(120, 220, 170)); resultView.setTextSize(26);
        resultView.setGravity(Gravity.CENTER); resultView.setPadding(0, UiTheme.dp(this,16), 0, UiTheme.dp(this,16));
        root.addView(resultView);

        statusView = new TextView(this);
        statusView.setTextColor(Color.rgb(180,200,220)); statusView.setGravity(Gravity.CENTER);
        root.addView(statusView);

        Button arm = new Button(this);
        arm.setText("تجهيز القياس");
        arm.setTextSize(20); arm.setBackgroundColor(Color.rgb(30, 90, 70)); arm.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, UiTheme.dp(this,16), 0, 0); arm.setLayoutParams(lp);
        root.addView(arm);

        setContentView(root);
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        arm.setOnClickListener(v -> {
            armed = true; timing = false; resultView.setText("");
            statusView.setText("انطلق من التوقّف التام…");
            ensureGps();
        });
    }

    private void ensureGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 9);
            return;
        }
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 200, 0, this); }
        catch (SecurityException e) { statusView.setText("تعذّر تشغيل GPS"); }
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 9 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) ensureGps();
        else statusView.setText("يلزم إذن الموقع لقياس السرعة");
    }

    @Override public void onLocationChanged(Location loc) {
        double kmh = loc.hasSpeed() ? loc.getSpeed() * 3.6 : 0;
        speedView.setText(String.valueOf((int) Math.round(kmh)));
        if (!armed) return;
        if (!timing && kmh < 3) { statusView.setText("جاهز — انطلق الآن"); }
        if (!timing && kmh >= 5) { timing = true; startNs = SystemClock.elapsedRealtimeNanos(); statusView.setText("جارٍ القياس…"); }
        if (timing && kmh >= target) {
            double sec = (SystemClock.elapsedRealtimeNanos() - startNs) / 1e9;
            armed = false; timing = false;
            if (sec < best) best = sec;
            resultView.setText(String.format("الزمن إلى %d: %.2f ث\nأفضل زمن: %.2f ث", target, sec, best));
            statusView.setText("اضغط «تجهيز القياس» لإعادة المحاولة");
            try { lm.removeUpdates(this); } catch (Exception ignored) { }
        }
    }

    @Override protected void onPause() {
        super.onPause();
        try { if (lm != null) lm.removeUpdates(this); } catch (Exception ignored) { }
    }

    @Override public void onProviderDisabled(String p) { statusView.setText("GPS متوقّف — فعّله من الإعدادات"); }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
}
