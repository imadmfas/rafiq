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
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * سجلّ الرحلات — logs trips: distance, time, average and top speed from GPS, and
 * saves each finished trip locally. Measurement only; no car access.
 */
public class TripsActivity extends Activity implements LocationListener {

    private LocationManager lm;
    private SharedPreferences prefs;
    private boolean running;
    private double meters, topKmh;
    private long startMs;
    private Location last;
    private TextView live;
    private ListView list;
    private final List<String> rows = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private final Handler ticker = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("trips", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("سجلّ الرحلات");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        live = new TextView(this);
        live.setTextColor(Color.rgb(120, 220, 170)); live.setTextSize(18); live.setGravity(Gravity.CENTER);
        live.setPadding(0, UiTheme.dp(this,8), 0, UiTheme.dp(this,8));
        live.setText("لا توجد رحلة جارية");
        root.addView(live);

        Button go = new Button(this);
        go.setText("بدء رحلة"); go.setTextSize(20);
        go.setBackgroundColor(Color.rgb(30, 90, 70)); go.setTextColor(Color.WHITE);
        root.addView(go);

        TextView h = new TextView(this);
        h.setText("الرحلات المحفوظة:");
        h.setTextColor(Color.rgb(180,200,220)); h.setPadding(0, UiTheme.dp(this,12), 0, UiTheme.dp(this,4));
        root.addView(h);

        list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        loadSaved();
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, rows) {
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(Color.WHITE); tv.setTextDirection(View.TEXT_DIRECTION_RTL);
                return tv;
            }
        };
        list.setAdapter(adapter);

        go.setOnClickListener(v -> { if (!running) start(go); else stop(go); });
    }

    private void start(Button go) {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 15);
            return;
        }
        meters = 0; topKmh = 0; last = null; startMs = SystemClock.elapsedRealtime(); running = true;
        go.setText("إنهاء الرحلة");
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this); } catch (SecurityException ignored) { }
        ticker.post(tick);
    }

    private void stop(Button go) {
        running = false; go.setText("بدء رحلة");
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        ticker.removeCallbacks(tick);
        long sec = (SystemClock.elapsedRealtime() - startMs) / 1000;
        double km = meters / 1000.0;
        double avg = sec > 0 ? km / (sec / 3600.0) : 0;
        String when = new SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(new Date());
        String rec = String.format("%s — %.1f كم، %d:%02d، متوسط %.0f، أقصى %.0f كم/س",
                when, km, sec / 60, sec % 60, avg, topKmh);
        save(rec);
        rows.add(0, rec); adapter.notifyDataSetChanged();
        live.setText("انتهت الرحلة");
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 15 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) live.setText("اضغط «بدء رحلة» مرة أخرى");
        else live.setText("يلزم إذن الموقع لتسجيل الرحلة");
    }

    private final Runnable tick = new Runnable() {
        public void run() { if (!running) return; updateLive(); ticker.postDelayed(this, 1000); }
    };

    @Override public void onLocationChanged(Location loc) {
        if (last != null) meters += last.distanceTo(loc);
        last = loc;
        if (loc.hasSpeed()) topKmh = Math.max(topKmh, loc.getSpeed() * 3.6);
        updateLive();
    }

    private void updateLive() {
        long sec = (SystemClock.elapsedRealtime() - startMs) / 1000;
        live.setText(String.format("%.2f كم — %d:%02d — أقصى %.0f كم/س", meters / 1000.0, sec / 60, sec % 60, topKmh));
    }

    private void loadSaved() {
        rows.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString("list", "[]"));
            for (int i = arr.length() - 1; i >= 0; i--) rows.add(arr.getString(i));
        } catch (Exception ignored) { }
    }

    private void save(String rec) {
        try {
            JSONArray arr = new JSONArray(prefs.getString("list", "[]"));
            arr.put(rec);
            prefs.edit().putString("list", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    @Override protected void onPause() {
        super.onPause();
        try { if (lm != null && !running) lm.removeUpdates(this); } catch (Exception ignored) { }
    }
    @Override public void onProviderDisabled(String p) { live.setText("GPS متوقّف — فعّله من الإعدادات"); }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
}
