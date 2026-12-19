package com.bydassistantng.features;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bydassistantng.cartools.CarToolsActivity;
import com.bydassistantng.ui.MainActivity;

/**
 * المزايا — the themed launcher home: a car-friendly grid of large, rounded,
 * gradient tiles (icon + label) reaching every feature. A gear tile opens the
 * theme/sound settings. Appearance follows the selected {@link UiTheme}.
 */
public class FeaturesHubActivity extends Activity {

    // label, glyph, per-feature hue (used by the per-hue theme), target class
    private final Object[][] tiles = {
            {"المساعد الصوتي", "🎙️", 0xFF245A4A, MainActivity.class},
            {"أوقات الصلاة", "🕌", 0xFF1E5A46, PrayerTimesActivity.class},
            {"القبلة", "🧭", 0xFF1E4E5A, QiblaActivity.class},
            {"التقويم الهجري", "📅", 0xFF3A2E5A, HijriActivity.class},
            {"المسبحة", "📿", 0xFF2E5A3A, TasbihActivity.class},
            {"الراديو", "📻", 0xFF5A3A2E, RadioActivity.class},
            {"مشغّل الموسيقى", "🎵", 0xFF2E3A5A, MusicPlayerActivity.class},
            {"أصوات المحرك", "🔊", 0xFF5A2E3A, EngineSoundActivity.class},
            {"المترجم", "🌐", 0xFF2E5A5A, TranslatorActivity.class},
            {"محوّل الوحدات", "📐", 0xFF4A4A2E, UnitConverterActivity.class},
            {"الحاسبة", "🔢", 0xFF3A3A4A, CalculatorActivity.class},
            {"المفكّرة", "📝", 0xFF4A3A2E, NotesActivity.class},
            {"ميزان الاستواء", "📏", 0xFF2E4A3A, CarLevelActivity.class},
            {"مذكّر الصيانة", "🔧", 0xFF4A2E3A, MaintenanceActivity.class},
            {"التلفاز والبثّ", "📺", 0xFF2E3A5A, TvActivity.class},
            {"المتصفّح", "🌍", 0xFF2E4A5A, WebBrowserActivity.class},
            {"الملاحة", "🗺️", 0xFF2E5A4A, NavActivity.class},
            {"عدّاد التسارع", "🏁", 0xFF5A2E2E, RaceActivity.class},
            {"لوحة الأصوات", "🔉", 0xFF5A4A2E, SoundsActivity.class},
            {"عدّاد الأجرة", "🚕", 0xFF5A5A2E, TaxiActivity.class},
            {"سجلّ الرحلات", "🧳", 0xFF2E5A5A, TripsActivity.class},
            {"تذكير المقعد الخلفي", "👶", 0xFF5A3A4A, BackSeatActivity.class},
            {"مؤثّر الموجات", "📊", 0xFF2E5A3A, MusicFramesActivity.class},
            {"عرض الإضاءة", "✨", 0xFF4A2E5A, LightShowActivity.class},
            {"شاشة الترحيب", "👋", 0xFF2E4A5A, WelcomeActivity.class},
            {"لعبة اللهجة", "🗣️", 0xFF5A4A3A, DialectGameActivity.class},
            {"سباق الطريق", "🏎️", 0xFF5A2E3A, RoadRushActivity.class},
            {"الكاميرا", "📷", 0xFF2E4A4A, CameraViewActivity.class},
            {"مسجّل الطريق", "🎥", 0xFF4A2E2E, DvrActivity.class},
            {"السرعة الرقمية", "⏱️", 0xFF2E5A4A, SpeedometerActivity.class},
            {"الطقس", "🌤️", 0xFF2E4A5A, WeatherActivity.class},
            {"المؤقّت", "⏲️", 0xFF4A4A2E, TimerActivity.class},
            {"الكشّاف", "🔦", 0xFF4A4A3A, FlashlightActivity.class},
            {"حالة الجهاز", "📱", 0xFF3A3A4A, SystemInfoActivity.class},
            {"المسجّل الصوتي", "🎙️", 0xFF4A2E4A, VoiceRecorderActivity.class},
            {"محوّل العملات", "💱", 0xFF2E5A3A, CurrencyActivity.class},
            {"تكلفة الوقود", "⛽", 0xFF5A4A2E, FuelCostActivity.class},
            {"لوحة القيادة", "📍", 0xFF2E5A5A, DashboardActivity.class},
            {"مقياس الضجيج", "🔈", 0xFF4A3A5A, SoundMeterActivity.class},
            {"الساعة العالمية", "🕐", 0xFF3A4A5A, WorldClockActivity.class},
            {"قارئ QR", "🔳", 0xFF3A3A3A, QrScannerActivity.class},
            {"أدوات السيارة", "🚗", 0xFF3A2E2E, CarToolsActivity.class},
            {"التحكّم بالمكيف", "❄️", 0xFF2E4A5A, CarControlSetupActivity.class},
            {"تدريب الأوامر الصوتية", "🎤", 0xFF3A2E5A, VoiceTrainActivity.class},
            {"الشاشة المقسّمة", "▣", 0xFF2E4A4A, SplitScreenActivity.class},
            {"أستوديو الواجهة", "✨", 0xFF3A2E5A, InterfaceStudioActivity.class},
            {"الإعدادات", "⚙️", 0xFF2E3A4A, SettingsActivity.class},
    };

    @Override protected void onResume() { super.onResume(); build(); }

    private void build() {
        UiTheme.T t = UiTheme.theme(this);
        boolean light = UiTheme.isLight(this);
        int titleColor = light ? Color.rgb(21, 32, 43) : Color.WHITE;

        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(UiTheme.windowBg(this));
        frame.addView(new AmbientEffectView(this), new FrameLayout.LayoutParams(-1, -1));

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("بي واي دي الموصل بلس");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(titleColor);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, UiTheme.dp(this, 12));
        root.addView(title);

        GridLayout grid = new GridLayout(this);
        int cols = getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2;
        grid.setColumnCount(cols);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(grid);

        int gw = (getResources().getDisplayMetrics().widthPixels - pad * 2 - UiTheme.dp(this, 10) * cols) / cols;
        for (Object[] tile : tiles) {
            int hue = (int) (Integer) tile[2];
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(UiTheme.tileBg(this, hue));

            TextView glyph = new TextView(this);
            glyph.setText((String) tile[1]);
            glyph.setTextSize(30);
            glyph.setGravity(Gravity.CENTER);
            cell.addView(glyph);

            TextView label = new TextView(this);
            label.setText((String) tile[0]);
            label.setTextColor(t.text);
            label.setTextSize(15);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setGravity(Gravity.CENTER);
            label.setPadding(UiTheme.dp(this, 4), UiTheme.dp(this, 6), UiTheme.dp(this, 4), 0);
            cell.addView(label);

            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = gw; lp.height = UiTheme.dp(this, 104);
            lp.setMargins(UiTheme.dp(this, 5), UiTheme.dp(this, 5), UiTheme.dp(this, 5), UiTheme.dp(this, 5));
            cell.setLayoutParams(lp);

            final Class<?> cls = (Class<?>) tile[3];
            cell.setOnClickListener(v -> {
                UiSound.click(this);
                startActivity(new Intent(this, cls));
            });
            grid.addView(cell);
        }
        frame.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
    }
}
