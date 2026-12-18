package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * شاشة الترحيب — an ambient home face: a time-of-day greeting, the clock, and the
 * Gregorian + Hijri date, refreshing each second. Suited to an idle head unit.
 */
public class WelcomeActivity extends Activity {

    private TextView clock, greeting, dates;
    private final Handler h = new Handler(Looper.getMainLooper());
    private static final String[] HIJRI_MONTHS = {
            "محرّم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوّال", "ذو القعدة", "ذو الحجة"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(null);

        greeting = new TextView(this);
        greeting.setTextColor(Color.rgb(120, 220, 170)); greeting.setTextSize(28);
        greeting.setTypeface(Typeface.DEFAULT_BOLD); greeting.setGravity(Gravity.CENTER);
        root.addView(greeting);

        clock = new TextView(this);
        clock.setTextColor(Color.WHITE); clock.setTextSize(80);
        clock.setTypeface(Typeface.DEFAULT_BOLD); clock.setGravity(Gravity.CENTER);
        root.addView(clock);

        dates = new TextView(this);
        dates.setTextColor(Color.rgb(190, 205, 220)); dates.setTextSize(18);
        dates.setGravity(Gravity.CENTER); dates.setPadding(0, UiTheme.dp(this,8), 0, 0);
        root.addView(dates);

        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.setBackground(UiTheme.windowBg(this));
        frame.addView(new AmbientEffectView(this), new android.widget.FrameLayout.LayoutParams(-1, -1));
        frame.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
    }

    @Override protected void onResume() { super.onResume(); tick.run(); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    private final Runnable tick = new Runnable() {
        public void run() {
            Calendar c = Calendar.getInstance();
            int hour = c.get(Calendar.HOUR_OF_DAY);
            String g = hour < 12 ? "صباح الخير" : hour < 17 ? "طاب يومك" : hour < 20 ? "مساء الخير" : "مساء الخير";
            greeting.setText(g);
            clock.setText(new SimpleDateFormat("hh:mm:ss", Locale.US).format(new Date()));
            int[] hj = HijriActivity.toHijri(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
            String greg = new SimpleDateFormat("EEEE d/M/yyyy", new Locale("ar")).format(new Date());
            dates.setText(greg + "\n" + hj[2] + " " + HIJRI_MONTHS[hj[1] - 1] + " " + hj[0] + " هـ");
            h.postDelayed(this, 1000);
        }
    };
}
