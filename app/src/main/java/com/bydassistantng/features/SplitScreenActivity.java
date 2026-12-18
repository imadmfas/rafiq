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
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * الشاشة المقسّمة — SmartBYD-style split view: two live panes side by side, each
 * cyclable (tap to change) among compact widgets: clock, date, speed, qibla,
 * tasbih and a welcome face. Choices persist. Landscape-friendly for the car.
 */
public class SplitScreenActivity extends Activity implements LocationListener {

    private static final String[] KINDS = {"الساعة", "التاريخ", "السرعة", "القبلة", "المسبحة", "ترحيب"};
    private SharedPreferences prefs;
    private final TextView[] paneTitle = new TextView[2];
    private final TextView[] paneBig = new TextView[2];
    private final TextView[] paneSub = new TextView[2];
    private final int[] kind = new int[2];
    private final Handler h = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private double kmh;
    private final String[] HIJRI = {"محرّم","صفر","ربيع الأول","ربيع الآخر","جمادى الأولى","جمادى الآخرة","رجب","شعبان","رمضان","شوّال","ذو القعدة","ذو الحجة"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("split", MODE_PRIVATE);
        kind[0] = prefs.getInt("left", 0);
        kind[1] = prefs.getInt("right", 2);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.windowBg(this));
        int pad = UiTheme.dp(this, 10);
        root.setPadding(pad, pad, pad, pad);

        for (int i = 0; i < 2; i++) root.addView(buildPane(i), new LinearLayout.LayoutParams(0, -1, 1f));
        setContentView(root);

        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
    }

    private View buildPane(final int i) {
        FrameLayout pane = new FrameLayout(this);
        pane.setBackground(UiTheme.tileBg(this, i == 0 ? 0xFF1E4E5A : 0xFF2E5A3A));
        int m = UiTheme.dp(this, 8);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(-1, -1);
        flp.setMargins(m, m, m, m);
        pane.setLayoutParams(flp);

        // ambient effect behind each pane
        pane.addView(new AmbientEffectView(this), new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        paneTitle[i] = new TextView(this);
        paneTitle[i].setTextColor(Color.rgb(180,200,220)); paneTitle[i].setTextSize(18); paneTitle[i].setGravity(Gravity.CENTER);
        paneBig[i] = new TextView(this);
        paneBig[i].setTextColor(Color.WHITE); paneBig[i].setTextSize(56); paneBig[i].setTypeface(Typeface.DEFAULT_BOLD); paneBig[i].setGravity(Gravity.CENTER);
        paneSub[i] = new TextView(this);
        paneSub[i].setTextColor(Color.rgb(120,220,170)); paneSub[i].setTextSize(18); paneSub[i].setGravity(Gravity.CENTER);
        col.addView(paneTitle[i]); col.addView(paneBig[i]); col.addView(paneSub[i]);

        TextView tapHint = new TextView(this);
        tapHint.setText("انقر للتبديل"); tapHint.setTextColor(Color.rgb(150,170,190)); tapHint.setTextSize(12);
        tapHint.setPadding(UiTheme.dp(this,8), UiTheme.dp(this,6), 0, 0);
        pane.addView(tapHint, new FrameLayout.LayoutParams(-2,-2, Gravity.TOP | Gravity.START));

        pane.addView(col, new FrameLayout.LayoutParams(-1,-1));
        pane.setOnClickListener(v -> {
            kind[i] = (kind[i] + 1) % KINDS.length;
            prefs.edit().putInt(i == 0 ? "left" : "right", kind[i]).apply();
            if (kind[i] == 2) ensureGps();
            update();
        });
        return pane;
    }

    private void ensureGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 41); return;
        }
        try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this); } catch (SecurityException ignored) { }
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 41 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) ensureGps();
    }

    @Override protected void onResume() { super.onResume(); if (kind[0]==2||kind[1]==2) ensureGps(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); try { lm.removeUpdates(this); } catch (Exception ignored) { } }

    private final Runnable tick = new Runnable() { public void run() { update(); h.postDelayed(this, 1000); } };

    private void update() {
        for (int i = 0; i < 2; i++) renderPane(i);
    }

    private void renderPane(int i) {
        Calendar c = Calendar.getInstance();
        switch (kind[i]) {
            case 0:
                paneTitle[i].setText("الساعة");
                paneBig[i].setText(new SimpleDateFormat("hh:mm", Locale.US).format(new Date()));
                paneSub[i].setText(new SimpleDateFormat("ss a", new Locale("ar")).format(new Date()));
                break;
            case 1: {
                int[] hj = HijriActivity.toHijri(c.get(Calendar.YEAR), c.get(Calendar.MONTH)+1, c.get(Calendar.DAY_OF_MONTH));
                paneTitle[i].setText("التاريخ");
                paneBig[i].setTextSize(30);
                paneBig[i].setText(new SimpleDateFormat("EEEE", new Locale("ar")).format(new Date()));
                paneSub[i].setText(hj[2]+" "+HIJRI[hj[1]-1]+" "+hj[0]+" هـ");
                break; }
            case 2:
                paneTitle[i].setText("السرعة");
                paneBig[i].setTextSize(64);
                paneBig[i].setText(String.valueOf((int) Math.round(kmh)));
                paneSub[i].setText("كم/س");
                break;
            case 3: {
                int city = getSharedPreferences("prayer", MODE_PRIVATE).getInt("city", 0);
                double q = Cities.qibla(Cities.COORDS[city][0], Cities.COORDS[city][1]);
                paneTitle[i].setText("القبلة من "+Cities.NAMES[city]);
                paneBig[i].setTextSize(56);
                paneBig[i].setText((int)Math.round(q)+"°");
                paneSub[i].setText("من الشمال");
                break; }
            case 4: {
                SharedPreferences t = getSharedPreferences("tasbih", MODE_PRIVATE);
                paneTitle[i].setText("المسبحة");
                paneBig[i].setTextSize(64);
                paneBig[i].setText(String.valueOf(t.getInt("count", 0)));
                paneSub[i].setText("الدورات: "+t.getInt("cycles",0));
                break; }
            default:
                int hour = c.get(Calendar.HOUR_OF_DAY);
                paneTitle[i].setText(hour<12?"صباح الخير":hour<18?"طاب يومك":"مساء الخير");
                paneBig[i].setTextSize(30);
                paneBig[i].setText("بي واي دي الموصل");
                paneSub[i].setText(new SimpleDateFormat("hh:mm a", new Locale("ar")).format(new Date()));
        }
    }

    @Override public void onLocationChanged(Location loc) { kmh = loc.hasSpeed() ? loc.getSpeed()*3.6 : 0; }
    @Override public void onProviderDisabled(String p) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
}
