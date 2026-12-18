package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * الطقس — current conditions and a short forecast from the free Open-Meteo API
 * (no key), using the device GPS location. Needs internet and location.
 */
public class WeatherActivity extends Activity {

    private LinearLayout content;
    private TextView status;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("الطقس");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextColor(Color.rgb(180,200,220)); status.setGravity(Gravity.CENTER);
        status.setPadding(0, UiTheme.dp(this,12), 0, UiTheme.dp(this,12));
        status.setText("جارٍ تحديد الموقع…");
        root.addView(status);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(content);

        setContentView(sv);

        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}, 27);
        else locate();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        boolean ok = false; for (int x : r) if (x == PackageManager.PERMISSION_GRANTED) ok = true;
        if (rc == 27 && ok) locate(); else status.setText("يلزم إذن الموقع لعرض الطقس");
    }

    private void locate() {
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        Location loc = null;
        try {
            loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (loc == null) loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
        } catch (SecurityException ignored) { }
        if (loc != null) fetch(loc.getLatitude(), loc.getLongitude());
        else {
            // fall back to Baghdad if no fix yet
            status.setText("تعذّر تحديد الموقع — عرض طقس بغداد");
            fetch(33.3152, 44.3661);
        }
    }

    private void fetch(double lat, double lon) {
        status.setText("جارٍ جلب الطقس…");
        new Thread(() -> {
            try {
                String u = "https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                        + "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=5";
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setConnectTimeout(12000); c.setReadTimeout(12000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                    String line; while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONObject o = new JSONObject(sb.toString());
                ui.post(() -> render(o));
            } catch (Exception e) {
                ui.post(() -> status.setText("تعذّر جلب الطقس — تأكّد من الإنترنت"));
            }
        }).start();
    }

    private void render(JSONObject o) {
        content.removeAllViews();
        try {
            JSONObject cur = o.getJSONObject("current");
            double t = cur.getDouble("temperature_2m");
            int code = cur.getInt("weather_code");
            double wind = cur.getDouble("wind_speed_10m");
            int hum = cur.getInt("relative_humidity_2m");
            status.setText("");

            TextView big = new TextView(this);
            big.setText(desc(code) + "  " + emoji(code) + "\n" + Math.round(t) + "°");
            big.setTextColor(Color.WHITE); big.setTextSize(40); big.setTypeface(Typeface.DEFAULT_BOLD);
            big.setGravity(Gravity.CENTER);
            content.addView(big);

            TextView sub = new TextView(this);
            sub.setText("الرطوبة " + hum + "٪ — الرياح " + Math.round(wind) + " كم/س");
            sub.setTextColor(Color.rgb(180,200,220)); sub.setGravity(Gravity.CENTER);
            sub.setPadding(0, UiTheme.dp(this,6), 0, UiTheme.dp(this,16));
            content.addView(sub);

            JSONObject daily = o.getJSONObject("daily");
            JSONArray days = daily.getJSONArray("time");
            JSONArray mx = daily.getJSONArray("temperature_2m_max");
            JSONArray mn = daily.getJSONArray("temperature_2m_min");
            JSONArray dc = daily.getJSONArray("weather_code");
            String[] names = {"اليوم", "غدًا", "بعد غد"};
            for (int i = 0; i < days.length(); i++) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                row.setBackground(UiTheme.tileBg(this, 0xFF2E3A5A));
                int m = UiTheme.dp(this, 12); row.setPadding(m, m, m, m);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.setMargins(0, 0, 0, UiTheme.dp(this,8)); row.setLayoutParams(rlp);

                TextView name = new TextView(this);
                name.setText(i < names.length ? names[i] : days.getString(i));
                name.setTextColor(Color.WHITE); name.setTextSize(17);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

                TextView val = new TextView(this);
                val.setText(emoji(dc.getInt(i)) + "  " + Math.round(mx.getDouble(i)) + "° / " + Math.round(mn.getDouble(i)) + "°");
                val.setTextColor(Color.rgb(200,220,235)); val.setTextSize(17);
                row.addView(val);
                content.addView(row);
            }
        } catch (Exception e) {
            status.setText("تعذّر قراءة بيانات الطقس");
        }
    }

    private String desc(int c) {
        if (c == 0) return "صحو";
        if (c <= 2) return "غائم جزئيًّا";
        if (c == 3) return "غائم";
        if (c <= 48) return "ضباب";
        if (c <= 57) return "رذاذ";
        if (c <= 67) return "مطر";
        if (c <= 77) return "ثلج";
        if (c <= 82) return "زخّات مطر";
        if (c <= 86) return "زخّات ثلج";
        return "عواصف رعدية";
    }
    private String emoji(int c) {
        if (c == 0) return "☀️";
        if (c <= 2) return "🌤️";
        if (c == 3) return "☁️";
        if (c <= 48) return "🌫️";
        if (c <= 67) return "🌧️";
        if (c <= 77) return "❄️";
        if (c <= 86) return "🌦️";
        return "⛈️";
    }
}
