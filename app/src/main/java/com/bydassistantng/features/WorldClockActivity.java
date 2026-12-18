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
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** الساعة العالمية — current time in a set of cities, refreshing each second. */
public class WorldClockActivity extends Activity {

    private final String[][] cities = {
            {"بغداد", "Asia/Baghdad"}, {"مكة المكرّمة", "Asia/Riyadh"}, {"دبي", "Asia/Dubai"},
            {"القاهرة", "Africa/Cairo"}, {"إسطنبول", "Europe/Istanbul"}, {"طهران", "Asia/Tehran"},
            {"لندن", "Europe/London"}, {"باريس", "Europe/Paris"}, {"نيويورك", "America/New_York"},
            {"كوالالمبور", "Asia/Kuala_Lumpur"}, {"إسلام آباد", "Asia/Karachi"}, {"جاكرتا", "Asia/Jakarta"}
    };
    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout rows;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("الساعة العالمية");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        rows.setPadding(0, UiTheme.dp(this,12), 0, 0);
        root.addView(rows);
        for (String[] c : cities) rows.addView(makeRow(c[0]));
        setContentView(sv);
    }

    private final java.util.List<TextView> timeViews = new java.util.ArrayList<>();

    private View makeRow(String name) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setBackground(UiTheme.tileBg(this, 0xFF2E3A4A));
        int m = UiTheme.dp(this, 12); row.setPadding(m, m, m, m);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, UiTheme.dp(this,8)); row.setLayoutParams(lp);

        TextView n = new TextView(this);
        n.setText(name); n.setTextColor(Color.WHITE); n.setTextSize(18);
        row.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView t = new TextView(this);
        t.setTextColor(Color.rgb(120,220,170)); t.setTextSize(20); t.setTypeface(Typeface.MONOSPACE);
        t.setGravity(Gravity.END);
        row.addView(t);
        timeViews.add(t);
        return row;
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    private final Runnable tick = new Runnable() {
        public void run() {
            Date now = new Date();
            for (int i = 0; i < cities.length; i++) {
                SimpleDateFormat f = new SimpleDateFormat("EEE hh:mm:ss a", new Locale("ar"));
                f.setTimeZone(TimeZone.getTimeZone(cities[i][1]));
                timeViews.get(i).setText(f.format(now));
            }
            h.postDelayed(this, 1000);
        }
    };
}
