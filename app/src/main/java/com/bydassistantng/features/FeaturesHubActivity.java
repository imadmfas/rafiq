package com.bydassistantng.features;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bydassistantng.cartools.CarToolsActivity;

/**
 * المزايا — one car-friendly home screen with large buttons to every feature,
 * so the whole app is reachable without hunting through launcher icons.
 */
public class FeaturesHubActivity extends Activity {

    private final Object[][] tiles = {
            {"أوقات الصلاة", 0xFF1E5A46, PrayerTimesActivity.class},
            {"القبلة", 0xFF1E4E5A, QiblaActivity.class},
            {"التقويم الهجري", 0xFF3A2E5A, HijriActivity.class},
            {"المسبحة", 0xFF2E5A3A, TasbihActivity.class},
            {"الراديو", 0xFF5A3A2E, RadioActivity.class},
            {"مشغّل الموسيقى", 0xFF2E3A5A, MusicPlayerActivity.class},
            {"أصوات المحرك", 0xFF5A2E3A, EngineSoundActivity.class},
            {"المترجم", 0xFF2E5A5A, TranslatorActivity.class},
            {"محوّل الوحدات", 0xFF4A4A2E, UnitConverterActivity.class},
            {"الحاسبة", 0xFF3A3A4A, CalculatorActivity.class},
            {"المفكّرة", 0xFF4A3A2E, NotesActivity.class},
            {"ميزان الاستواء", 0xFF2E4A3A, CarLevelActivity.class},
            {"مذكّر الصيانة", 0xFF4A2E3A, MaintenanceActivity.class},
            {"أدوات السيارة", 0xFF3A2E2E, CarToolsActivity.class},
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.rgb(10, 15, 24));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(14);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("بي واي دي الموصل بلس");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(12));
        root.addView(title);

        GridLayout grid = new GridLayout(this);
        int cols = getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2;
        grid.setColumnCount(cols);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(grid);

        int gw = (getResources().getDisplayMetrics().widthPixels - dp(14) * 2 - dp(10) * cols) / cols;
        for (Object[] t : tiles) {
            TextView tile = new TextView(this);
            tile.setText((String) t[0]);
            tile.setTextColor(Color.WHITE);
            tile.setTextSize(18);
            tile.setTypeface(Typeface.DEFAULT_BOLD);
            tile.setGravity(Gravity.CENTER);
            tile.setBackgroundColor((int) (Integer) t[1]);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = gw; lp.height = dp(96);
            lp.setMargins(dp(5), dp(5), dp(5), dp(5));
            tile.setLayoutParams(lp);
            final Class<?> cls = (Class<?>) t[2];
            tile.setOnClickListener(v -> startActivity(new Intent(this, cls)));
            grid.addView(tile);
        }
        setContentView(sv);
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
