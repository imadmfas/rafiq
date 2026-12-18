package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * عدّاد الأجرة — a taxi fare meter: base fare + per-km + per-minute, with live
 * distance and time from GPS. Tariffs are editable and saved. Measurement only.
 */
public class TaxiActivity extends Activity implements LocationListener {

    private LocationManager lm;
    private SharedPreferences prefs;
    private boolean running;
    private double meters;
    private long startMs;
    private Location last;
    private TextView fareView, infoView;
    private EditText baseIn, perKmIn, perMinIn;
    private final Handler ticker = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("taxi", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("عدّاد الأجرة");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        fareView = new TextView(this);
        fareView.setTextColor(Color.rgb(120, 220, 170)); fareView.setTextSize(56); fareView.setTypeface(Typeface.DEFAULT_BOLD);
        fareView.setGravity(Gravity.CENTER); fareView.setText("0 د.ع");
        root.addView(fareView);

        infoView = new TextView(this);
        infoView.setTextColor(Color.rgb(180,200,220)); infoView.setGravity(Gravity.CENTER);
        infoView.setText("المسافة 0 كم — الزمن 0:00");
        root.addView(infoView);

        baseIn = field("الأجرة الأساسية (د.ع)", "base", "2000");
        perKmIn = field("لكل كيلومتر (د.ع)", "perkm", "500");
        perMinIn = field("لكل دقيقة (د.ع)", "permin", "50");
        root.addView(baseIn); root.addView(perKmIn); root.addView(perMinIn);

        Button go = new Button(this);
        go.setText("بدء العدّاد"); go.setTextSize(20);
        go.setBackgroundColor(Color.rgb(30, 90, 70)); go.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, UiTheme.dp(this,12), 0, 0); go.setLayoutParams(lp);
        root.addView(go);

        setContentView(root);
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        go.setOnClickListener(v -> {
            if (!running) start(go); else stop(go);
        });
    }

    private EditText field(String hint, String key, String def) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTextColor(Color.WHITE); e.setHintTextColor(Color.rgb(120,140,160));
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(prefs.getString(key, def));
        return e;
    }

    private void start(Button go) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 13);
            return;
        }
        prefs.edit().putString("base", baseIn.getText().toString())
                .putString("perkm", perKmIn.getText().toString())
                .putString("permin", perMinIn.getText().toString()).apply();
        meters = 0; last = null; startMs = SystemClock.elapsedRealtime(); running = true;
        go.setText("إيقاف");
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this); } catch (SecurityException ignored) { }
        ticker.post(tick);
    }

    private void stop(Button go) {
        running = false; go.setText("بدء العدّاد");
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        ticker.removeCallbacks(tick);
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 13 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED)
            infoView.setText("اضغط «بدء العدّاد» مرة أخرى");
        else infoView.setText("يلزم إذن الموقع لقياس المسافة");
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            if (!running) return;
            update();
            ticker.postDelayed(this, 1000);
        }
    };

    @Override public void onLocationChanged(Location loc) {
        if (last != null) meters += last.distanceTo(loc);
        last = loc;
        update();
    }

    private void update() {
        double km = meters / 1000.0;
        long sec = (SystemClock.elapsedRealtime() - startMs) / 1000;
        double base = parse(baseIn), perKm = parse(perKmIn), perMin = parse(perMinIn);
        double fare = base + km * perKm + (sec / 60.0) * perMin;
        fareView.setText(String.format("%,d د.ع", Math.round(fare)));
        infoView.setText(String.format("المسافة %.2f كم — الزمن %d:%02d", km, sec / 60, sec % 60));
    }

    private double parse(EditText e) {
        try { return Double.parseDouble(e.getText().toString().trim()); } catch (Exception x) { return 0; }
    }

    @Override protected void onPause() {
        super.onPause();
        try { if (lm != null) lm.removeUpdates(this); } catch (Exception ignored) { }
        ticker.removeCallbacks(tick);
    }
    @Override public void onProviderDisabled(String p) { infoView.setText("GPS متوقّف — فعّله من الإعدادات"); }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
}
