package com.bydassistantng.features;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * حالة الجهاز — battery, charging, storage, memory and device/Android info for the
 * head unit. Refreshes live. Read-only; no car access.
 */
public class SystemInfoActivity extends Activity {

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
        title.setText("حالة الجهاز");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        rows.setPadding(0, UiTheme.dp(this,12), 0, 0);
        root.addView(rows);
        setContentView(sv);
    }

    @Override protected void onResume() { super.onResume(); refresh.run(); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(refresh); }

    private final Runnable refresh = new Runnable() {
        public void run() {
            rows.removeAllViews();
            // battery
            IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent batt = registerReceiver(null, f);
            int pct = 0; boolean charging = false; int tempC = 0;
            if (batt != null) {
                int level = batt.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = batt.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0) pct = (int) (level * 100f / scale);
                int st = batt.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
                tempC = batt.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10;
            }
            card("البطارية", pct + "٪ " + (charging ? "(قيد الشحن ⚡)" : "") + "  —  حرارة " + tempC + "°");

            // storage
            StatFs st = new StatFs(Environment.getDataDirectory().getPath());
            long total = st.getTotalBytes(), free = st.getAvailableBytes();
            card("التخزين", gb(free) + " متاح من " + gb(total));

            // RAM
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            card("الذاكرة (RAM)", gb(mi.availMem) + " متاح من " + gb(mi.totalMem) + (mi.lowMemory ? " (منخفضة)" : ""));

            // device / android
            card("الجهاز", Build.MANUFACTURER + " " + Build.MODEL);
            card("أندرويد", "الإصدار " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");

            h.postDelayed(this, 2000);
        }
    };

    private String gb(long bytes) { return String.format("%.1f غ.ب", bytes / 1073741824.0); }

    private void card(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setBackground(UiTheme.tileBg(this, 0xFF2E3A4A));
        int m = UiTheme.dp(this, 12); row.setPadding(m, m, m, m);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, UiTheme.dp(this,8)); row.setLayoutParams(lp);

        TextView l = new TextView(this);
        l.setText(label); l.setTextColor(Color.rgb(180,200,220)); l.setTextSize(16);
        row.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView v = new TextView(this);
        v.setText(value); v.setTextColor(Color.WHITE); v.setTextSize(16); v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.END);
        row.addView(v);
        rows.addView(row);
    }
}
