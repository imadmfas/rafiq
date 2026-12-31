package com.bydassistantng.shell;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bydassistantng.cartools.CarToolsActivity;
import com.bydassistantng.features.*;
import com.bydassistantng.ui.MainActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** التطبيقات — the app's own mini-apps, then every app installed on the screen. */
public class AppsPage implements Page {

    /** One tile: a label, a glyph, and what opening it does. */
    public static class Entry {
        public final String label, glyph;
        final Class<?> cls;
        final String url, pkg;
        final Runnable action;

        Entry(String label, String glyph, Class<?> cls) { this(label, glyph, cls, null, null, null); }

        Entry(String label, String glyph, Class<?> cls, String url, String pkg, Runnable action) {
            this.label = label; this.glyph = glyph; this.cls = cls; this.url = url; this.pkg = pkg; this.action = action;
        }

        public void open(Context c) {
            if (c instanceof android.app.Activity && Pin.isSet(c) && Pin.lockedApps(c).contains(label)) {
                Pin.ask((android.app.Activity) c, "«" + label + "» مقفل بالرمز", () -> doOpen(c), null);
                return;
            }
            doOpen(c);
        }

        private void doOpen(Context c) {
            try {
                if (action != null) { action.run(); return; }
                if (pkg != null) {
                    Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
                    if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); }
                    return;
                }
                if (url != null) {
                    Intent i = new Intent(c, WebBrowserActivity.class).putExtra("url", url);
                    c.startActivity(i);
                    return;
                }
                if (cls != null) c.startActivity(new Intent(c, cls));
            } catch (Exception e) {
                android.widget.Toast.makeText(c, "تعذّر فتح " + label, android.widget.Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** The mini-apps shown first, in the order of the car screen's own app page. */
    static List<Entry> mainApps(Context c) {
        List<Entry> l = new ArrayList<>();
        l.add(new Entry("التلفزيون المباشر", "📺", TvActivity.class));
        l.add(new Entry("الراديو", "📻", RadioActivity.class));
        l.add(new Entry("مكبّر الصوت الخارجي", "📢", ExteriorSpeakerActivity.class));
        l.add(new Entry("الصوت الرياضي", "🔊", EngineSoundActivity.class));
        l.add(new Entry("وضع السباق", "🏁", RaceActivity.class));
        l.add(new Entry("لعبة السباق", "🎮", RoadRushActivity.class));
        l.add(new Entry("إيقاع الإضاءة", "🎶", MusicFramesActivity.class));
        l.add(new Entry("عرض الإضاءة", "✨", LightShowActivity.class));
        l.add(new Entry("شاشة الترحيب", "👋", WelcomeActivity.class));
        l.add(new Entry("تحدّي اللهجات", "🗣️", DialectGameActivity.class));
        l.add(new Entry("المترجم", "🌐", TranslatorActivity.class));
        l.add(new Entry("موسيقى الهاتف", "🎵", MusicPlayerActivity.class));
        l.add(new Entry("الخرائط", "🗺️", NavActivity.class));
        l.add(new Entry("في الطريق", "🛣️", DashboardActivity.class));
        l.add(new Entry("مباريات اليوم", "⚽", null, "https://www.yallakora.com/match-center", null, null));
        l.add(new Entry("بثّ المباريات", "📡", null, "https://www.yallakora.com/match-center", null, null));
        l.add(new Entry("الرحلات", "🧳", TripsActivity.class));
        l.add(new Entry("مشاركة التطبيق", "🔗", ShareAppActivity.class));
        l.add(new Entry("الصيانة", "🔧", MaintenanceActivity.class));
        l.add(new Entry("تذكيرات الوصول", "🔔", ArrivalRemindersActivity.class));
        l.add(new Entry("تقسيم الشاشة", "▣", SplitScreenActivity.class));
        l.add(new Entry("أضواء لوحة العدادات", "⚠️", WarningLightsActivity.class));
        l.add(new Entry("قفل الأطفال", "🔒", ChildLockActivity.class));
        l.add(new Entry("التحديثات", "⬇️", null, "https://github.com/imadmfas/rafiq/releases", null, null));
        return l;
    }

    static List<Entry> moreApps() {
        List<Entry> l = new ArrayList<>();
        l.add(new Entry("المساعد الصوتي", "🎙️", MainActivity.class));
        l.add(new Entry("أوقات الصلاة", "🕌", PrayerTimesActivity.class));
        l.add(new Entry("القبلة", "🧭", QiblaActivity.class));
        l.add(new Entry("التقويم الهجري", "📅", HijriActivity.class));
        l.add(new Entry("المسبحة", "📿", TasbihActivity.class));
        l.add(new Entry("لوحة الأصوات", "🔉", SoundsActivity.class));
        l.add(new Entry("عدّاد الأجرة", "🚕", TaxiActivity.class));
        l.add(new Entry("تذكير المقعد الخلفي", "👶", BackSeatActivity.class));
        l.add(new Entry("الكاميرا", "📷", CameraViewActivity.class));
        l.add(new Entry("مسجّل الطريق", "🎥", DvrActivity.class));
        l.add(new Entry("السرعة الرقمية", "⏱️", SpeedometerActivity.class));
        l.add(new Entry("الطقس", "🌤️", WeatherActivity.class));
        l.add(new Entry("ميزان الاستواء", "📏", CarLevelActivity.class));
        l.add(new Entry("محوّل الوحدات", "📐", UnitConverterActivity.class));
        l.add(new Entry("الحاسبة", "🔢", CalculatorActivity.class));
        l.add(new Entry("المفكّرة", "📝", NotesActivity.class));
        l.add(new Entry("المتصفّح", "🌍", WebBrowserActivity.class));
        l.add(new Entry("المؤقّت", "⏲️", TimerActivity.class));
        l.add(new Entry("الكشّاف", "🔦", FlashlightActivity.class));
        l.add(new Entry("حالة الجهاز", "📱", SystemInfoActivity.class));
        l.add(new Entry("المسجّل الصوتي", "🎙️", VoiceRecorderActivity.class));
        l.add(new Entry("محوّل العملات", "💱", CurrencyActivity.class));
        l.add(new Entry("تكلفة الوقود", "⛽", FuelCostActivity.class));
        l.add(new Entry("مقياس الضجيج", "🔈", SoundMeterActivity.class));
        l.add(new Entry("الساعة العالمية", "🕐", WorldClockActivity.class));
        l.add(new Entry("قارئ QR", "🔳", QrScannerActivity.class));
        l.add(new Entry("أدوات السيارة", "🚗", CarToolsActivity.class));
        l.add(new Entry("التحكّم بالمكيف", "❄️", CarControlSetupActivity.class));
        l.add(new Entry("تدريب الأوامر الصوتية", "🎤", com.bydassistantng.features.VoiceTrainActivity.class));
        l.add(new Entry("أستوديو الواجهة", "🎨", InterfaceStudioActivity.class));
        l.add(new Entry("الواجهة القديمة", "▤", FeaturesHubActivity.class));
        return l;
    }

    /** Every searchable entry: mini-apps and installed apps. */
    static List<Entry> searchable(Context c) {
        List<Entry> all = new ArrayList<>(mainApps(c));
        all.addAll(moreApps());
        for (ResolveInfo ri : installed(c)) {
            all.add(new Entry(String.valueOf(ri.loadLabel(c.getPackageManager())), "▢", null, null,
                    ri.activityInfo.packageName, null));
        }
        return all;
    }

    static List<ResolveInfo> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = new ArrayList<>(pm.queryIntentActivities(i, 0));
        List<ResolveInfo> out = new ArrayList<>();
        for (ResolveInfo ri : list) if (!c.getPackageName().equals(ri.activityInfo.packageName)) out.add(ri);
        Collections.sort(out, (x, y) -> String.valueOf(x.loadLabel(pm)).compareToIgnoreCase(String.valueOf(y.loadLabel(pm))));
        return out;
    }

    private final ShellActivity a;
    private final ScrollView scroll;
    private final LinearLayout body;
    private boolean built;

    AppsPage(ShellActivity a) {
        this.a = a;
        scroll = new ScrollView(a);
        body = Ui.col(a);
        int p = Ui.dp(a, 14);
        body.setPadding(Ui.dp(a, 64), p, Ui.dp(a, 64), p);
        scroll.addView(body);
    }

    private void build() {
        body.removeAllViews();
        body.addView(Ui.text(a, "التطبيقات", 22, Ui.TEXT, true));
        body.addView(Ui.section(a, "عماد بي واي دي"));
        body.addView(grid(mainApps(a)));

        // quick cards: Waze and the warning-lights guide
        LinearLayout quick = Ui.card(a);
        if (a.getPackageManager().getLaunchIntentForPackage("com.waze") != null) {
            quick.addView(Ui.navRow(a, "🧭", "Waze", "اضغط لفتح الملاحة", () -> new Entry("Waze", "", null, null, "com.waze", null).open(a)));
            quick.addView(Ui.divider(a));
        }
        quick.addView(Ui.navRow(a, "📱", "ربط هاتف", "رمز QR يضيف سيارتك إلى تطبيق الهاتف",
                () -> a.startActivity(new Intent(a, PhoneLinkActivity.class))));
        quick.addView(Ui.divider(a));
        quick.addView(Ui.navRow(a, "⚠️", "أضواء لوحة العدادات", "معنى كل ضوء تحذير وماذا تفعل",
                () -> a.startActivity(new Intent(a, WarningLightsActivity.class))));
        Ui.addCard(body, quick);

        body.addView(Ui.section(a, "المزيد"));
        body.addView(grid(moreApps()));

        body.addView(Ui.section(a, "كل التطبيقات"));
        List<Entry> inst = new ArrayList<>();
        for (ResolveInfo ri : installed(a)) {
            inst.add(new Entry(String.valueOf(ri.loadLabel(a.getPackageManager())), null, null, null, ri.activityInfo.packageName, null));
        }
        body.addView(grid(inst));
        built = true;
    }

    private GridLayout grid(List<Entry> entries) {
        GridLayout g = new GridLayout(a);
        int width = a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 128);
        int cell = Ui.dp(a, 104);
        int cols = Math.max(3, width / cell);
        g.setColumnCount(cols);
        g.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int w = width / cols;
        for (Entry e : entries) {
            LinearLayout t = Ui.col(a);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.round(a, Ui.CARD, 14));
            if (e.pkg != null && e.glyph == null) {
                ImageView iv = new ImageView(a);
                try {
                    Drawable d = a.getPackageManager().getApplicationIcon(e.pkg);
                    iv.setImageDrawable(d);
                } catch (Exception ignored) { }
                t.addView(iv, Ui.lp(Ui.dp(a, 40), Ui.dp(a, 40)));
            } else {
                TextView ic = Ui.text(a, e.glyph, 24, Ui.ACCENT, false);
                ic.setGravity(Gravity.CENTER);
                t.addView(ic);
            }
            TextView lb = Ui.text(a, e.label, 12, Ui.TEXT, true);
            lb.setGravity(Gravity.CENTER);
            lb.setMaxLines(2);
            lb.setPadding(Ui.dp(a, 4), Ui.dp(a, 6), Ui.dp(a, 4), 0);
            t.addView(lb);
            t.setOnClickListener(v -> e.open(a));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w - Ui.dp(a, 10);
            lp.height = Ui.dp(a, 96);
            lp.setMargins(Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5));
            g.addView(t, lp);
            Ui.springy(t);
            // Tiles arrive one after another; those far down are there at once, so that scrolling meets no empty places.
            int n = g.getChildCount();
            if (n <= 24 && !Ui.prefs(a).getBoolean("lite_mode", false)) {
                t.setAlpha(0f);
                t.setTranslationY(Ui.dp(a, 26));
                t.animate().alpha(1f).translationY(0f).setStartDelay(n * 22L).setDuration(300)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(2f))
                        .withEndAction(() -> t.animate().setStartDelay(0)).start();
            }
        }
        return g;
    }

    @Override public View view() { return scroll; }

    @Override public void onShow() { if (!built) build(); }
}
