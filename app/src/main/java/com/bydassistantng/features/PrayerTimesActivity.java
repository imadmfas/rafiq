package com.bydassistantng.features;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * أوقات الصلاة — self-contained, offline, no permissions. Standard astronomical
 * calculation (PrayTimes method), verified against Baghdad reference values.
 * Cities carry preset coordinates so no location permission is needed.
 */
public class PrayerTimesActivity extends Activity {

    // name, latitude, longitude  (Iraq timezone is UTC+3, no DST)
    private static final double[][] CITY_COORDS = {
            {33.3152, 44.3661}, // بغداد
            {36.3400, 43.1300}, // الموصل
            {30.5085, 47.7835}, // البصرة
            {36.1900, 44.0090}, // أربيل
            {33.3500, 43.7860}, // الفلوجة
            {33.4200, 43.3100}, // الرمادي
            {32.0000, 44.3300}, // النجف
            {32.6160, 44.0240}, // كربلاء
            {35.4680, 44.3920}, // كركوك
            {35.5610, 45.4350}, // السليمانية
            {34.5100, 43.7800}, // سامراء
            {31.9960, 44.9240}, // الديوانية
            {32.0470, 45.1500}, // الحلة
            {31.8400, 45.6350}, // العمارة
            {30.9630, 46.1010}, // الناصرية
            {34.1830, 44.0100}, // بعقوبة
            {31.3110, 45.2730}, // السماوة
            {33.2630, 44.9210}, // الكوت
            {34.4680, 45.6260}, // كلار
            {36.8690, 42.9880}, // دهوك
            {36.7730, 42.3450}, // سنجار
    };
    private static final String[] CITY_NAMES = {
            "بغداد", "الموصل", "البصرة", "أربيل", "الفلوجة", "الرمادي", "النجف", "كربلاء",
            "كركوك", "السليمانية", "سامراء", "الديوانية", "الحلة", "العمارة", "الناصرية",
            "بعقوبة", "السماوة", "الكوت", "كلار", "دهوك", "سنجار"
    };

    // method: fajr angle, isha angle (or minutes-after-maghrib when ishaIsMinutes)
    private static final String[] METHOD_NAMES = {
            "رابطة العالم الإسلامي", "أم القرى", "الهيئة المصرية", "جامعة كراتشي"
    };
    private static final double[][] METHODS = {
            {18.0, 17.0, 0},   // MWL
            {18.5, 90.0, 1},   // Umm al-Qura: Isha = 90 min after Maghrib
            {19.5, 17.5, 0},   // Egyptian
            {18.0, 18.0, 0},   // Karachi
    };

    private static final String[] PRAYER_NAMES = {"الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private TextView[] rows;
    private TextView header, nextLine;
    private int city, method;
    private final Runnable ticker = new Runnable() {
        public void run() {
            update();
            ui.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("prayer", MODE_PRIVATE);
        city = prefs.getInt("city", 0);
        method = prefs.getInt("method", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UiTheme.contentBg(this));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(18);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("أوقات الصلاة");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        LinearLayout pickers = new LinearLayout(this);
        pickers.setOrientation(LinearLayout.HORIZONTAL);
        Spinner citySpin = new Spinner(this);
        citySpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, CITY_NAMES));
        citySpin.setSelection(city);
        Spinner methodSpin = new Spinner(this);
        methodSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, METHOD_NAMES));
        methodSpin.setSelection(method);
        pickers.addView(citySpin, lp1());
        pickers.addView(methodSpin, lp1());
        root.addView(pickers);

        nextLine = new TextView(this);
        nextLine.setTextSize(18);
        nextLine.setTextColor(Color.rgb(140, 230, 180));
        nextLine.setPadding(0, dp(10), 0, dp(10));
        root.addView(nextLine);

        rows = new TextView[PRAYER_NAMES.length];
        for (int i = 0; i < PRAYER_NAMES.length; i++) {
            TextView t = new TextView(this);
            t.setTextSize(22);
            t.setTextColor(Color.rgb(225, 235, 230));
            t.setPadding(dp(6), dp(10), dp(6), dp(10));
            rows[i] = t;
            root.addView(t);
        }

        header = new TextView(this);
        header.setTextSize(14);
        header.setTextColor(Color.rgb(150, 170, 160));
        header.setPadding(0, dp(14), 0, 0);
        root.addView(header);

        setContentView(root);

        citySpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                city = pos; prefs.edit().putInt("city", pos).apply(); update();
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        methodSpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                method = pos; prefs.edit().putInt("method", pos).apply(); update();
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });
    }

    @Override protected void onResume() { super.onResume(); ui.post(ticker); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(ticker); }

    private void update() {
        Calendar now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Baghdad"));
        double[] t = compute(now, CITY_COORDS[city][0], CITY_COORDS[city][1], 3.0, METHODS[method]);
        // per-prayer adjustment in minutes, set in Settings → Prayer
        for (int i = 0; i < t.length; i++) t[i] += prefs.getInt("off_" + i, 0) / 60.0;
        double nowH = now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60.0 + now.get(Calendar.SECOND) / 3600.0;

        int next = -1;
        for (int i = 0; i < t.length; i++) {
            if (i == 1) continue; // skip sunrise as a "prayer"
            if (t[i] > nowH) { next = i; break; }
        }
        for (int i = 0; i < t.length; i++) {
            boolean hi = i == next;
            rows[i].setText((hi ? "◀  " : "") + PRAYER_NAMES[i] + "   " + hm(t[i]));
            rows[i].setTextColor(hi ? Color.rgb(140, 230, 180) : Color.rgb(225, 235, 230));
            rows[i].setTypeface(hi ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        if (next >= 0) {
            double rem = t[next] - nowH;
            int h = (int) rem, m = (int) ((rem - h) * 60), s = (int) (((rem - h) * 60 - m) * 60);
            nextLine.setText("الصلاة القادمة: " + PRAYER_NAMES[next] + "  بعد "
                    + String.format(Locale.US, "%02d:%02d:%02d", h, m, s));
        } else {
            nextLine.setText("انقضت صلوات اليوم — الفجر غدًا " + hm(t[0]));
        }
        header.setText(CITY_NAMES[city] + " — " + METHOD_NAMES[method] + " — العصر على المذهب الشافعي");
    }

    // ---- astronomical core (verified against Baghdad reference) ----

    /** Today's six times (hours, with each prayer's adjustment), for the shell's prayer settings. */
    public static double[] todayTimes(android.content.Context c) {
        SharedPreferences p = c.getSharedPreferences("prayer", android.content.Context.MODE_PRIVATE);
        int ci = Math.max(0, Math.min(CITY_COORDS.length - 1, p.getInt("city", 0)));
        int me = Math.max(0, Math.min(METHODS.length - 1, p.getInt("method", 0)));
        double[] t = compute(Calendar.getInstance(TimeZone.getTimeZone("Asia/Baghdad")), CITY_COORDS[ci][0], CITY_COORDS[ci][1], 3.0, METHODS[me]);
        for (int i = 0; i < t.length; i++) t[i] += p.getInt("off_" + i, 0) / 60.0;
        return t;
    }

    public static final String[] NAMES = {"الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"};

    static double[] compute(Calendar cal, double lat, double lng, double tz, double[] m) {
        int y = cal.get(Calendar.YEAR), mo = cal.get(Calendar.MONTH) + 1, d = cal.get(Calendar.DAY_OF_MONTH);
        double jd = julian(y, mo, d) + (12 - lng / 15) / 24;
        double[] sp = sunPos(jd);
        double dec = sp[0], eqt = sp[1];
        double dhuhr = 12 + tz - lng / 15 - eqt;
        double fajr = dhuhr - acot(m[0], lat, dec);
        double sunrise = dhuhr - acot(0.833, lat, dec);
        double maghrib = dhuhr + acot(0.833, lat, dec);
        double asrFactor = 1;
        double asrAngle = -deg(Math.atan(1 / (asrFactor + Math.tan(Math.abs(rad(lat) - rad(dec))))));
        double asr = dhuhr + acot(asrAngle, lat, dec);
        double isha;
        if (m[2] == 1) isha = maghrib + m[1] / 60.0; // minutes after maghrib
        else isha = dhuhr + acot(m[1], lat, dec);
        return new double[]{fajr, sunrise, dhuhr, asr, maghrib, isha};
    }

    private static double julian(int y, int m, int d) {
        if (m <= 2) { y -= 1; m += 12; }
        int a = y / 100, b = 2 - a + a / 4;
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
    }

    private static double[] sunPos(double jd) {
        double D = jd - 2451545.0;
        double g = rad(fix(357.529 + 0.98560028 * D, 360));
        double q = fix(280.459 + 0.98564736 * D, 360);
        double L = rad(fix(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g), 360));
        double e = rad(23.439 - 0.00000036 * D);
        double dec = deg(Math.asin(Math.sin(e) * Math.sin(L)));
        double ra = fix(deg(Math.atan2(Math.cos(e) * Math.sin(L), Math.cos(L))) / 15, 24);
        double eqt = q / 15 - ra;
        return new double[]{dec, eqt};
    }

    private static double acot(double alpha, double lat, double dec) {
        double a = rad(alpha), la = rad(lat), de = rad(dec);
        double x = (-Math.sin(a) - Math.sin(la) * Math.sin(de)) / (Math.cos(la) * Math.cos(de));
        if (x > 1) x = 1; if (x < -1) x = -1;
        return deg(Math.acos(x)) / 15;
    }

    private static double rad(double x) { return x * Math.PI / 180; }
    private static double deg(double x) { return x * 180 / Math.PI; }
    private static double fix(double a, double b) { a = a - b * Math.floor(a / b); return a < 0 ? a + b : a; }

    private static String hm(double t) {
        t = fix(t, 24);
        int h = (int) t;
        int mi = (int) Math.round((t - h) * 60);
        if (mi == 60) { h = (h + 1) % 24; mi = 0; }
        return String.format(Locale.US, "%02d:%02d", h, mi);
    }

    private LinearLayout.LayoutParams lp1() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        return lp;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
