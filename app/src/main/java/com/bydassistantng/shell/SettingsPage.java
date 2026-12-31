package com.bydassistantng.shell;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bydassistantng.cartools.CarToolsActivity;
import com.bydassistantng.cartools.GrantActivity;
import com.bydassistantng.cartools.SetupActivity;
import com.bydassistantng.features.CarControlSetupActivity;
import com.bydassistantng.features.PrayerTimesActivity;
import com.bydassistantng.features.TaxiActivity;
import com.bydassistantng.features.UiTheme;
import com.bydassistantng.ui.MainActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** الإعدادات — six tabs: appearance, driving, floating, voice & automation, prayer, connection. */
public class SettingsPage implements Page {

    private final ShellActivity a;
    private final LinearLayout root, body;
    private ScrollView scroll;
    private final TextView[] tabs = new TextView[6];
    private int tab;
    private int galleryGroup = -1;
    private TextToSpeech tts;

    SettingsPage(ShellActivity a) {
        this.a = a;
        root = Ui.col(a);
        int p = Ui.dp(a, 12);
        root.setPadding(Ui.dp(a, 64), p, Ui.dp(a, 64), 0);
        root.addView(Ui.text(a, "الإعدادات", 22, Ui.TEXT, true));

        LinearLayout bar = Ui.row(a);
        bar.setBackground(Ui.round(a, Ui.CARD, 14));
        int q = Ui.dp(a, 4);
        bar.setPadding(q, q, q, q);
        String[] names = {"المظهر", "القيادة", "العائمة", "الصوت والأتمتة", "الصلاة", "الاتصال"};
        for (int i = 0; i < 6; i++) {
            final int idx = i;
            TextView t = Ui.text(a, names[i], 14, Ui.TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
            t.setOnClickListener(v -> { tab = idx; build(); scroll.scrollTo(0, 0); });
            tabs[i] = t;
            bar.addView(t, Ui.weight(1));
        }
        LinearLayout.LayoutParams bl = Ui.lp(-1, -2);
        bl.topMargin = Ui.dp(a, 8);
        bl.bottomMargin = Ui.dp(a, 8);
        root.addView(bar, bl);

        scroll = new ScrollView(a);
        body = Ui.col(a);
        body.setPadding(0, 0, 0, Ui.dp(a, 16));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    @Override public View view() { return root; }

    @Override public void onShow() { build(); }

    @Override public void onHide() { if (tts != null) { tts.shutdown(); tts = null; } }

    private void build() {
        for (int i = 0; i < 6; i++) {
            tabs[i].setBackground(i == tab ? Ui.round(a, Ui.ACCENT, 10) : null);
            tabs[i].setTextColor(i == tab ? 0xFFFFFFFF : Ui.TEXT);
        }
        body.removeAllViews();
        switch (tab) {
            case 1: driving(); break;
            case 2: floating(); break;
            case 3: voice(); break;
            case 4: prayer(); break;
            case 5: connection(); break;
            default: appearance();
        }
    }

    private void card(View... rows) {
        LinearLayout c = Ui.card(a);
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) c.addView(Ui.divider(a));
            c.addView(rows[i]);
        }
        Ui.addCard(body, c);
    }

    private void open(Class<?> cls) {
        try { a.startActivity(new Intent(a, cls)); } catch (Exception e) { a.say("تعذّر الفتح"); }
    }

    private void openIntent(Intent i) {
        try { a.startActivity(i); } catch (Exception e) { a.say("هذه الشاشة غير متاحة في سيارتك"); }
    }

    // =================== المظهر ===================

    private void appearance() {
        body.addView(Ui.section(a, "شكل الواجهة الرئيسية"));
        body.addView(Ui.segmentedLocal(a, new String[]{"الكل", "فاخر", "حيّة ✦", "كلاسيكي"}, galleryGroup == 3 ? 1 : galleryGroup == 4 ? 2 : galleryGroup == 0 ? 3 : 0, i -> {
            galleryGroup = new int[]{-1, 3, 4, 0}[i];
            build();
        }));
        GridLayout g = new GridLayout(a);
        g.setColumnCount(4);
        g.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int width = a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 128);
        int w = width / 4 - Ui.dp(a, 10);
        int chosen = ClusterView.styleOf(a);
        for (int s : ClusterView.GALLERY) {
            if (galleryGroup >= 0 && ClusterView.STYLE_GROUP[s] != galleryGroup) continue;
            final int style = s;
            LinearLayout cell = Ui.col(a);
            cell.setBackground(style == chosen ? Ui.stroke(a, Ui.CARD, Ui.ACCENT, 14) : Ui.round(a, Ui.CARD, 14));
            int p = Ui.dp(a, 6);
            cell.setPadding(p, p, p, p);
            ClusterView prev = new ClusterView(a);
            prev.setStyle(style);
            prev.setData(105.0, "D", 72.0, 340.0, 25.0, 131.0, 6.8);
            prev.setFuel(46.0);
            prev.setBackground(Ui.round(a, style >= ClusterView.LIVING ? AiThemes.color(style - ClusterView.LIVING, 0) : 0xFF0A0F1A, 10));
            prev.setClipToOutline(true);
            Ui.springy(cell);
            cell.addView(prev, Ui.lp(-1, Ui.dp(a, 92)));
            TextView name = Ui.text(a, ClusterView.STYLE_NAMES[s], 13, Ui.TEXT, true);
            name.setPadding(0, Ui.dp(a, 6), 0, 0);
            cell.addView(name);
            cell.setOnClickListener(v -> { Ui.prefs(a).edit().putInt("cluster_style", style).apply(); a.rebuild(); });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w;
            lp.setMargins(Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5));
            g.addView(cell, lp);
        }
        body.addView(g);
        if (chosen < ClusterView.LIVING) tunnelColour(chosen == 0);

        body.addView(Ui.section(a, "حجم العناصر العائمة"));
        String[][] sizes = {
                {"size_mic", "زر الميكروفون"}, {"size_speedlimit", "لوحة حد السرعة"}, {"size_speed", "السرعة الحالية"},
                {"size_island", "التنبيهات (الجزيرة الديناميكية)"}, {"size_warn", "شارة أضواء التحذير"}, {"size_bar", "شريط بيانات السيارة المباشرة"},
        };
        GridLayout sg = new GridLayout(a);
        sg.setColumnCount(3);
        sg.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int sw = width / 3 - Ui.dp(a, 10);
        for (String[] s : sizes) {
            LinearLayout c = Ui.col(a);
            c.setBackground(Ui.round(a, Ui.CARD, 12));
            int p = Ui.dp(a, 8);
            c.setPadding(p, p, p, p);
            c.addView(Ui.text(a, s[1], 12, Ui.TEXT, true));
            c.addView(Ui.stepper(a, s[0], 100, 50, 200, 10, "%"));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = sw;
            lp.setMargins(Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5));
            sg.addView(c, lp);
        }
        body.addView(sg);

        body.addView(Ui.section(a, "المظهر"));
        card(Ui.block(a, "🌓", "الوضع", "حسب النظام، فاتح، داكن، أو حسب أضواء السيارة (نهارًا فاتح وليلًا داكن)",
                Ui.segmented(a, "theme_mode", "dark", new String[]{"system", "light", "dark", "lights"},
                        new String[]{"حسب النظام", "فاتح", "داكن", "حسب الأضواء"}, a::rebuild)));

        LinearLayout accent = Ui.col(a);
        accent.addView(Ui.segmented(a, "accent_by", "custom", new String[]{"normal", "eco", "sport", "custom"},
                new String[]{"عادي", "اقتصادي", "رياضي", "مخصّص"}, a::rebuild));
        LinearLayout sw2 = Ui.row(a);
        sw2.setPadding(0, Ui.dp(a, 10), 0, 0);
        for (int col : Ui.PALETTE) {
            TextView dot = new TextView(a);
            boolean on = Ui.prefs(a).getInt("accent_color", 0xFF3B7BFF) == col && "custom".equals(Ui.prefs(a).getString("accent_by", "custom"));
            dot.setText(on ? "✓" : "");
            dot.setGravity(Gravity.CENTER);
            dot.setTextColor(0xFFFFFFFF);
            dot.setBackground(Ui.round(a, col, 16));
            dot.setOnClickListener(v -> {
                Ui.prefs(a).edit().putInt("accent_color", col).putString("accent_by", "custom").apply();
                a.rebuild();
            });
            LinearLayout.LayoutParams l = Ui.lp(Ui.dp(a, 32), Ui.dp(a, 32));
            l.setMarginEnd(Ui.dp(a, 8));
            sw2.addView(dot, l);
        }
        accent.addView(sw2);
        card(Ui.block(a, "🎨", "لون الواجهة", "اختر لونًا ثابتًا، أو اجعل اللون يتبع وضع القيادة", accent));

        card(Ui.block(a, "🛞", "وحدة ضغط الإطارات", null,
                Ui.segmented(a, "tyre_unit", "bar", new String[]{"bar", "psi", "kpa"}, new String[]{"bar", "psi", "kPa"}, null)));

        body.addView(Ui.section(a, "الحركة"));
        card(Ui.switchRow(a, "🗺️", "خريطة سلسة", "30 إطارًا في الثانية مع حركة السيارة. عند الإيقاف: 15 إطارًا", "anim_map", true, null),
                Ui.switchRow(a, "⏱️", "مقاييس سريعة", "تحديث القراءات 10 مرات في الثانية. عند الإيقاف: 4 مرات", "anim_fast_gauges", true, null),
                Ui.switchRow(a, "🌀", "حركة سلسة (60 إطارًا)", "تحريك العناصر 60 مرة في الثانية. عند الإيقاف: 30 مرة ويقل الجهد", "anim_60", false, null),
                Ui.switchRow(a, "⏩", "حركات أسرع للسيارة", "تقليل زمن الانتقال بين الصفحات", "anim_fast", false, null));

        body.addView(Ui.section(a, "الوضع الخفيف"));
        card(Ui.switchRow(a, "⚡", "الوضع الخفيف",
                        "للشاشات البطيئة: يبقى المساعد الصوتي والعدّادات، وتتوقف المؤثرات والرسوم المتحركة وتقلّ قراءات السيارة.",
                        "lite_mode", false, a::rebuild),
                Ui.navRow(a, "🔄", "إعادة تشغيل التطبيق", "يمسح الذاكرة المؤقتة ويعيد فتح التطبيق، مفيد عندما تبطؤ الشاشة", this::restart));

        body.addView(Ui.section(a, "اللغة"));
        card(Ui.navRow(a, "🌐", "لغة التطبيق والمساعد", "العربية، English، کوردی — من إعدادات المساعد", () -> open(MainActivity.class)));

        body.addView(Ui.section(a, "طريقة عرض التطبيق"));
        card(Ui.block(a, "🏠", "طريقة العرض", "واجهة التطبيق رئيسية، أو تفتح عند تشغيل السيارة، أو تبقى شاشة BYD ويعمل التطبيق في الخلفية",
                        Ui.segmented(a, "display_mode", "open_on_start", new String[]{"launcher", "open_on_start", "byd"},
                                new String[]{"الواجهة الرئيسية", "الفتح عند التشغيل", "شاشة BYD"}, this::applyDisplayMode)),
                Ui.navRow(a, "🏡", "المشغّل الافتراضي", "اختر «بي واي دي الموصل بلس» شاشةً رئيسية من إعدادات النظام", () -> {
                    applyDisplayMode();
                    openIntent(new Intent(Settings.ACTION_HOME_SETTINGS));
                }),
                Ui.navRow(a, "🚗", "افتح واجهة BYD", "العودة إلى شاشة السيارة الأصلية", this::openBydHome));

        body.addView(Ui.section(a, "القفل بالرمز السري"));
        card(Ui.navRow(a, "🔑", "الرمز السري", Pin.isSet(a) ? "محدّد. اضغط للتغيير أو الإلغاء" : "غير محدّد. اختر رمزًا من 4 أرقام",
                        () -> Pin.change(a, this::build)),
                Ui.switchRow(a, "🏠", "قفل الشاشة الرئيسية", "يطلب الرمز عند تشغيل السيارة وبعد انطفاء الشاشة", "lock_home", false, null),
                Ui.navRow(a, "▦", "التطبيقات المقفلة", lockedSummary(), this::pickLocked));
    }

    /** The colour of the classic design: one of the ready ones, or any at all from the slider. */
    private void tunnelColour(boolean digits) {
        body.addView(Ui.section(a, "لون الشكل"));
        LinearLayout box = Ui.col(a);
        LinearLayout dots = Ui.row(a);
        int now = ClusterView.tunnelColor(a);
        for (int col : Ui.PALETTE) {
            TextView dot = new TextView(a);
            dot.setText(col == now ? "✓" : "");
            dot.setGravity(Gravity.CENTER);
            dot.setTextColor(Ui.on(col));
            dot.setBackground(Ui.round(a, col, 18));
            dot.setOnClickListener(v -> saveTunnel(col));
            Ui.springy(dot);
            LinearLayout.LayoutParams l = Ui.lp(Ui.dp(a, 36), Ui.dp(a, 36));
            l.setMarginEnd(Ui.dp(a, 8));
            dots.addView(dot, l);
        }
        box.addView(dots);

        LinearLayout pick = Ui.row(a);
        pick.setPadding(0, Ui.dp(a, 14), 0, 0);
        View shown = new View(a);
        shown.setBackground(Ui.round(a, now, 10));
        LinearLayout.LayoutParams sl = Ui.lp(Ui.dp(a, 56), Ui.dp(a, 36));
        sl.setMarginEnd(Ui.dp(a, 12));
        pick.addView(shown, sl);
        android.widget.SeekBar hue = new android.widget.SeekBar(a);
        hue.setMax(359);
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(now, hsv);
        hue.setProgress(Math.round(hsv[0]));
        int[] rainbow = new int[7];
        for (int i = 0; i < 7; i++) rainbow[i] = android.graphics.Color.HSVToColor(new float[]{i * 60 % 360, 0.85f, 1f});
        android.graphics.drawable.GradientDrawable band = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, rainbow);
        band.setCornerRadius(Ui.dp(a, 8));
        hue.setProgressDrawable(band);
        hue.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        hue.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            private int col = now;
            @Override public void onProgressChanged(android.widget.SeekBar b, int v, boolean byHand) {
                if (!byHand) return;
                col = android.graphics.Color.HSVToColor(new float[]{v, 0.85f, 1f});
                shown.setBackground(Ui.round(a, col, 10));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) { saveTunnel(col); }
        });
        pick.addView(hue, Ui.weight(1));
        box.addView(pick);
        View block = Ui.block(a, "🎨", "اختر أي لون", "من الألوان الجاهزة، أو حرّك الشريط إلى اللون الذي تريده", box);
        if (digits) card(block, Ui.switchRow(a, "٣", "أرقام عربية", "السرعة والقراءات بالأرقام العربية والتسميات بالعربية", "tunnel_arabic", false, a::rebuild));
        else card(block);
    }

    private void saveTunnel(int color) {
        Ui.prefs(a).edit().putInt("tunnel_color", color).putInt("accent_color", color).putString("accent_by", "custom").apply();
        a.rebuild();
    }

    private String lockedSummary() {
        int n = Pin.lockedApps(a).size();
        return n == 0 ? "لا يوجد" : n + " تطبيق";
    }

    private void pickLocked() {
        List<AppsPage.Entry> all = AppsPage.searchable(a);
        String[] labels = new String[all.size()];
        boolean[] checked = new boolean[all.size()];
        Set<String> cur = Pin.lockedApps(a);
        for (int i = 0; i < all.size(); i++) { labels[i] = all.get(i).label; checked[i] = cur.contains(labels[i]); }
        new AlertDialog.Builder(a).setTitle("التطبيقات المقفلة بالرمز")
                .setMultiChoiceItems(labels, checked, (d, w, on) -> checked[w] = on)
                .setPositiveButton("حفظ", (d, w) -> {
                    Set<String> s = new java.util.HashSet<>();
                    for (int i = 0; i < labels.length; i++) if (checked[i]) s.add(labels[i]);
                    Pin.setLockedApps(a, s);
                    build();
                }).setNegativeButton("إلغاء", null).show();
    }

    private void applyDisplayMode() {
        boolean launcher = "launcher".equals(Ui.prefs(a).getString("display_mode", "open_on_start"));
        Ui.prefs(a).edit().putBoolean("as_launcher", launcher).apply();
        try {
            a.getPackageManager().setComponentEnabledSetting(new ComponentName(a, "com.bydassistantng.shell.ShellHome"),
                    launcher ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
        } catch (Exception ignored) { }
    }

    private void openBydHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : a.getPackageManager().queryIntentActivities(home, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(a.getPackageName()) || pkg.equals("android") || pkg.contains("settings")) continue;
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setClassName(pkg, ri.activityInfo.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            openIntent(i);
            return;
        }
        a.say("لم أجد واجهة BYD الأصلية");
    }

    private void restart() {
        Intent i = new Intent(a, ShellActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        a.startActivity(i);
        Runtime.getRuntime().exit(0);
    }

    // =================== القيادة ===================

    private void driving() {
        body.addView(Ui.section(a, "نوع السيارة"));
        String model = Build.MODEL == null ? "" : Build.MODEL;
        card(Ui.listRow(a, "🚘", "السيارة: " + Build.MANUFACTURER + " " + model, "يُحدَّد تلقائيًا من الشاشة", null),
                Ui.block(a, "⚡", "نظام الدفع", "يغيّر البطاقات بين السيارة الكهربائية والهجينة",
                        Ui.segmented(a, "drive_system", "auto", new String[]{"auto", "ev", "hybrid"}, new String[]{"تلقائي", "كهربائية", "هجينة"}, null)),
                Ui.block(a, "🎯", "مقود السيارة", "يبدّل جهتي الأبواب في المجسّم والتنبيهات",
                        Ui.segmented(a, "steering_side", "left", new String[]{"left", "right"}, new String[]{"يسار", "يمين"}, null)));

        body.addView(Ui.section(a, "السرعة"));
        card(Ui.block(a, "📡", "مصدر السرعة", "السيارة، أو GPS (أدق في بعض السيارات)",
                        Ui.segmented(a, "speed_source", "car", new String[]{"car", "gps"}, new String[]{"السيارة", "GPS (أدق)"}, null)),
                Ui.block(a, "📱", "قراءة السرعة", "تُعرض في الشاشة الرئيسية، أو على الهاتف المرتبط فقط",
                        Ui.segmented(a, "speed_reading", "car", new String[]{"car", "phone"}, new String[]{"في السيارة", "على هاتفي"}, null)));

        body.addView(Ui.section(a, "الخرائط"));
        card(Ui.navRow(a, "🗺️", "تطبيق الملاحة", navSummary(), this::pickNav),
                Ui.navRow(a, "☁️", "خرائط دون إنترنت", "ثبّت Organic Maps ونزّل خرائط العراق وسوريا ومصر ودول الخليج لتعمل دون إنترنت",
                        () -> openIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://organicmaps.app/")))));

        body.addView(Ui.section(a, "حد السرعة"));
        card(Ui.switchRow(a, "🚸", "علامة حد السرعة بجانب السرعة", "في الشاشة الرئيسية والشريط العائم", "speedlimit_home", true, null),
                Ui.switchRow(a, "🗺️", "علامة عائمة فوق الخرائط", "علامة صغيرة فوق Waze وتطبيقات الملاحة", "speedlimit_float", false, null),
                Ui.switchRow(a, "🙈", "أخفِها فوق Waze", "Waze يعرض حد السرعة بنفسه", "speedlimit_hide_waze", true, null));

        body.addView(Ui.section(a, "بيانات السيارة الإضافية"));
        card(Ui.switchRow(a, "🚪", "حركة الأبواب", "مجسّم السيارة عند فتح باب أو الصندوق أو غطاء المحرك", "door_anim", true, null),
                Ui.switchRow(a, "🔔", "صوت الأبواب وصندوق الأمتعة وغطاء المحرك", "تنبيه صوتي عند الفتح والإغلاق", "door_sound", false, null),
                Ui.switchRow(a, "📏", "قراءة رادار الرجوع", "يعرض أقرب مسافة فوق شاشة الكاميرا", "radar_reading", true, null),
                Ui.switchRow(a, "🔊", "صفير الرادار", "صفير أسرع كلما اقترب العائق", "radar_beep", false, null));

        body.addView(Ui.section(a, "تاكسي"));
        card(Ui.switchRow(a, "🚕", "أنا سائق تاكسي", "بطاقة العدّاد والأجرة في الشاشة الرئيسية", "taxi_mode", false, null),
                Ui.navRow(a, "🧾", "عدّاد الأجرة", null, () -> open(TaxiActivity.class)));

        body.addView(Ui.section(a, "إعدادات السيارة"));
        card(Ui.navRow(a, "⚙️", "إعدادات السيارة الأصلية", "تفتح صفحة إعدادات BYD", this::openCarSettings),
                Ui.navRow(a, "❄️", "التحكم بالمكيف والأزرار العائمة", null, () -> open(CarControlSetupActivity.class)),
                Ui.navRow(a, "🎛️", "أزرار المقود", "ربط زر المقود بالمساعد أو بتطبيق", () -> open(MainActivity.class)));
    }

    private String navSummary() {
        String pkg = Ui.prefs(a).getString("nav_app", "");
        if (pkg.isEmpty()) return "Waze إن وُجد، وإلا ملاحة التطبيق";
        try { return String.valueOf(a.getPackageManager().getApplicationLabel(a.getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Exception e) { return pkg; }
    }

    private void pickNav() {
        String[] pkgs = {"", "com.waze", "com.google.android.apps.maps", "app.organicmaps", "com.byd.naviauto", "ru.yandex.yandexnavi"};
        String[] names = {"تلقائي", "Waze", "Google Maps", "Organic Maps", "ملاحة BYD", "Yandex"};
        List<String> ns = new ArrayList<>();
        List<String> ps = new ArrayList<>();
        for (int i = 0; i < pkgs.length; i++) {
            if (i == 0 || a.getPackageManager().getLaunchIntentForPackage(pkgs[i]) != null) { ns.add(names[i]); ps.add(pkgs[i]); }
        }
        new AlertDialog.Builder(a).setTitle("تطبيق الملاحة").setItems(ns.toArray(new String[0]), (d, w) -> {
            Ui.prefs(a).edit().putString("nav_app", ps.get(w)).apply();
            build();
        }).show();
    }

    private void openCarSettings() {
        String[] pkgs = {"com.byd.carsetting", "com.byd.setting", "com.byd.vehiclesettings", "com.byd.mycar"};
        for (String p : pkgs) {
            Intent i = a.getPackageManager().getLaunchIntentForPackage(p);
            if (i != null) { openIntent(i); return; }
        }
        openIntent(new Intent(Settings.ACTION_SETTINGS));
    }

    // =================== العائمة ===================

    private void floating() {
        body.addView(Ui.section(a, "التاريخ والطقس"));
        card(Ui.switchRow(a, "📅", "عرض فوق التطبيقات", "بطاقة صغيرة للتاريخ والوقت والطقس، تقدر تسحبها لأي مكان", "float_date", false, () -> FloatingService.sync(a)),
                Ui.block(a, "🌙", "تصحيح التاريخ الهجري", "قدّم أو أخّر يومًا إذا اختلف عن الإعلان المحلي",
                        Ui.segmented(a, "hijri_adj", "0", new String[]{"2", "1", "0", "-1", "-2"}, new String[]{"+2", "+1", "0", "-1", "-2"}, null)));
        body.addView(Ui.section(a, "الأغنية الحالية"));
        card(Ui.switchRow(a, "🎵", "فقاعة الأغنية الحالية", "وقت تشتغل الموسيقى، يظهر مشغّل صغير فوق باقي التطبيقات، تقدر تسحبه لأي مكان",
                "float_song", false, () -> FloatingService.sync(a)));
        body.addView(Ui.section(a, "بيانات السيارة المباشرة"));
        card(Ui.switchRow(a, "📊", "بيانات السيارة المباشرة", "شريط عائم صغير يعرض البطارية والسرعة والمدى، اسحبه لتحريكه",
                        "float_bar", false, () -> FloatingService.sync(a)),
                Ui.switchRow(a, "🚸", "لوحة حد السرعة العائمة", "تظهر فوق التطبيقات أثناء القيادة", "float_speedlimit", false, () -> FloatingService.sync(a)),
                Ui.switchRow(a, "🎙️", "زر الميكروفون العائم", "زر يفتح المساعد من فوق أي تطبيق", "float_mic", false, () -> FloatingService.sync(a)));
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(a)) {
            card(Ui.navRow(a, "⚠️", "اسمح بالعرض فوق التطبيقات", "مطلوب لكل العناصر العائمة",
                    () -> openIntent(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())))));
        }
    }

    // =================== الصوت والأتمتة ===================

    private void voice() {
        body.addView(Ui.section(a, "المساعد الذكي"));
        card(Ui.navRow(a, "✨", "المساعد الصوتي",
                        "المساعد يعمل داخل السيارة بلا إنترنت ولا مفتاح. من إعداداته تقدر تنتقل إلى Gemini بمفتاحك إذا أردت",
                        () -> open(MainActivity.class)),
                Ui.block(a, "🎤", "زر الصوت الرئيسي", "محادثة Gemini تحتاج إنترنت، والأوامر الصوتية تعمل دونه",
                        Ui.segmented(a, "mic_first", "gemini", new String[]{"commands", "gemini"}, new String[]{"الأوامر الصوتية أولًا", "Gemini أولًا"}, null)));

        body.addView(Ui.section(a, "الردود الصوتية"));
        card(Ui.switchRow(a, "🗨️", "الردود الصوتية", "يعيد اسم الأمر بعد تنفيذه", "voice_replies", true, null),
                Ui.switchRow(a, "🔔", "الأصوات والتنبيهات", "أصوات الضغط والتأكيد في الواجهة", "ui_sounds", true,
                        () -> UiTheme.setSoundOn(a, Ui.prefs(a).getBoolean("ui_sounds", true))),
                Ui.navRow(a, "▶️", "تجربة الرد الصوتي", null, this::testVoice));

        body.addView(Ui.section(a, "زر الترجمة"));
        card(Ui.switchRow(a, "🌐", "زر الترجمة", "زر عائم فوق أي تطبيق: اضغطه لترى نص الشاشة بالعربية أو الكردية. يحتاج إنترنت أول مرة",
                "float_translate", false, () -> FloatingService.sync(a)));

        body.addView(Ui.section(a, "صوت الترحيب"));
        card(Ui.block(a, "👋", "صوت الترحيب", "لحن قصير عند فتح التطبيق",
                        Ui.segmented(a, "welcome_sound", "first_of_day", new String[]{"off", "every_start", "first_of_day"},
                                new String[]{"متوقف", "كل تشغيل للسيارة", "أول تشغيل في اليوم"}, null)),
                Ui.switchRow(a, "🖼️", "شاشة الترحيب", "شعار التطبيق لحظة عند الفتح", "welcome_screen", true, null));

        body.addView(Ui.section(a, "التدريب والأوامر"));
        card(Ui.navRow(a, "🎙️", "تدريب الصوت وكلمة التنبيه", "صفحة «الصوت» في الشريط السفلي", () -> a.show(1)));
    }

    private void testVoice() {
        if (tts != null) tts.shutdown();
        tts = new TextToSpeech(a, st -> {
            if (st == TextToSpeech.SUCCESS && tts != null) {
                tts.setLanguage(new Locale("ar"));
                tts.speak("تم تشغيل المكيف", TextToSpeech.QUEUE_FLUSH, null, "test");
            } else a.say("محرّك النطق غير متاح");
        });
    }

    // =================== الصلاة ===================

    private void prayer() {
        double[] t;
        try { t = PrayerTimesActivity.todayTimes(a); } catch (Exception e) { t = null; }
        body.addView(Ui.section(a, "مواقيت اليوم وتعديلها بالدقائق"));
        LinearLayout c = Ui.card(a);
        for (int i = 0; i < 6; i++) {
            if (i > 0) c.addView(Ui.divider(a));
            String time = t == null ? "" : hm(t[i]);
            c.addView(Ui.listRow(a, i == 1 ? "🌅" : "🕌", PrayerTimesActivity.NAMES[i], "اليوم " + time,
                    stepperPrayer(i)));
        }
        Ui.addCard(body, c);
        card(Ui.navRow(a, "📍", "المدينة وطريقة الحساب", "من صفحة أوقات الصلاة", () -> open(PrayerTimesActivity.class)));

        body.addView(Ui.section(a, "التنبيه"));
        card(Ui.switchRow(a, "🔔", "تنبيه قبل الصلاة", "إشعار قبل دخول الوقت", "prayer_alert", false, null),
                Ui.block(a, "⏳", "قبل الوقت بـ", null,
                        Ui.segmented(a, "prayer_alert_min", "10", new String[]{"0", "5", "10", "15"}, new String[]{"عند الأذان", "5 د", "10 د", "15 د"}, null)),
                Ui.switchRow(a, "🌙", "بطاقة رمضان", "في رمضان يظهر وقت السحور والإفطار في بطاقة الصلاة، وتنبيه قبل الإفطار", "ramadan_card", true, null));
        body.addView(Ui.section(a, "التصحيحات"));
        card(Ui.block(a, "📅", "تصحيح التاريخ الهجري", "قدّم أو أخّر يومًا إذا اختلف عن الإعلان المحلي",
                Ui.segmented(a, "hijri_adj", "0", new String[]{"2", "1", "0", "-1", "-2"}, new String[]{"+2", "+1", "0", "-1", "-2"}, null)));
    }

    private View stepperPrayer(int i) {
        android.content.SharedPreferences p = a.getSharedPreferences("prayer", Context.MODE_PRIVATE);
        LinearLayout r = Ui.row(a);
        TextView minus = Ui.text(a, "−", 18, Ui.ACCENT, true);
        TextView plus = Ui.text(a, "+", 18, Ui.ACCENT, true);
        TextView val = Ui.text(a, "", 13, Ui.TEXT, true);
        val.setGravity(Gravity.CENTER);
        for (TextView b : new TextView[]{minus, plus}) { b.setGravity(Gravity.CENTER); b.setBackground(Ui.round(a, Ui.CARD2, 18)); }
        Runnable show = () -> val.setText(p.getInt("off_" + i, 0) + " دقيقة");
        show.run();
        plus.setOnClickListener(v -> { p.edit().putInt("off_" + i, Math.min(30, p.getInt("off_" + i, 0) + 1)).apply(); show.run(); });
        minus.setOnClickListener(v -> { p.edit().putInt("off_" + i, Math.max(-30, p.getInt("off_" + i, 0) - 1)).apply(); show.run(); });
        int s = Ui.dp(a, 32);
        r.addView(plus, Ui.lp(s, s));
        r.addView(val, Ui.lp(Ui.dp(a, 74), -2));
        r.addView(minus, Ui.lp(s, s));
        return r;
    }

    private static String hm(double h) {
        h = (h % 24 + 24) % 24;
        int hh = (int) h, mm = (int) Math.round((h - hh) * 60);
        if (mm == 60) { hh = (hh + 1) % 24; mm = 0; }
        int h12 = hh % 12 == 0 ? 12 : hh % 12;
        return String.format(Locale.US, "%d:%02d %s", h12, mm, hh < 12 ? "ص" : "م");
    }

    // =================== الاتصال ===================

    private void connection() {
        body.addView(Ui.section(a, "الترخيص"));
        card(Ui.listRow(a, "🛡️", "مجاني ومفتوح المصدر", "مبني على BYD Assistant NG برخصة GPL-3.0. لا يحتاج مفتاح ترخيص", null));

        body.addView(Ui.section(a, "تحديث التطبيق"));
        String ver;
        try { ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception e) { ver = "?"; }
        card(Ui.navRow(a, "⬇️", "تحديث التطبيق", "الإصدار " + ver + " — افحص الإصدارات الجديدة",
                () -> openIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/imadmfas/rafiq/releases")))));

        body.addView(Ui.section(a, "التحكم من الهاتف"));
        card(Ui.switchRow(a, "📶", "السماح للهواتف بالتحكم بالسيارة عبر الواي فاي", "اجعل السيارة نقطة اتصال لهاتفك، فقط الهواتف المقترنة برمز يمكنها إرسال الأوامر",
                        "phone_control", false, () -> PhoneLink.sync(a)),
                Ui.navRow(a, "🔗", "ربط هاتف", "رمز QR يفتح لوحة التحكم في متصفح الهاتف", () -> open(PhoneLinkActivity.class)),
                Ui.switchRow(a, "📷", "كاميرا السيارة على الهاتف", "عند فتح شاشة الكاميرا يعرضها الهاتف المقترن مباشرة", "phone_camera", false, null),
                Ui.switchRow(a, "🎥", "تسجيلات السيارة على الهاتف", "يتصفح الهاتف المقترن تسجيلات مسجّل الطريق ويحفظها", "phone_recordings", false, null));

        body.addView(Ui.section(a, "الأذونات"));
        card(perm("❄️", "خدمة التحكم بالمكيف", accessibilityOn("ClimateAccessibilityService"),
                        () -> openIntent(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))),
                perm("♿", "خدمة زر المقود", accessibilityOn("WheelKeyService"),
                        () -> openIntent(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))),
                perm("🎤", "الميكروفون", a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
                        () -> a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION}, 9)),
                perm("🪟", "العرض فوق التطبيقات", Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(a),
                        () -> openIntent(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())))),
                perm("🚗", "الوصول إلى بيانات السيارة", carAccess(), () -> open(GrantActivity.class)),
                perm("🎵", "معرفة الأغنية الحالية", listenerOn(),
                        () -> openIntent(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))),
                perm("🔋", "التشغيل في الخلفية", batteryFree(), () -> openIntent(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))),
                Ui.navRow(a, "🧰", "أدوات السيارة", "فحص الصلاحيات، مستكشف الأجهزة، لقطة الشاشة", () -> open(CarToolsActivity.class)),
                Ui.navRow(a, "📖", "دليل الإعداد", "الأذونات، الصوت، الهاتف وبيانات السيارة خطوة بخطوة", () -> open(SetupActivity.class)));

        body.addView(Ui.section(a, "النسخ الاحتياطي والاستعادة"));
        card(Ui.navRow(a, "💾", "نسخ احتياطي إلى USB", "الإعدادات والصيانة والرحلات والتذكيرات، تُحفظ في ملف تختار مكانه", () -> open(BackupActivity.class)),
                Ui.navRow(a, "♻️", "الاستعادة من نسخة احتياطية", "من ذاكرة USB أو من ذاكرة السيارة، وتنقل الإعدادات إلى سيارة جديدة",
                        () -> a.startActivity(new Intent(a, BackupActivity.class).putExtra("restore", true))),
                Ui.switchRow(a, "🔁", "النسخ الاحتياطي التلقائي", "نسخة يومية في ذاكرة السيارة", "auto_backup", true, null));

        body.addView(Ui.section(a, "طلب المساعدة"));
        card(Ui.navRow(a, "🆘", "طلب المساعدة", "رمز QR فيه معلومات هذه السيارة لإرساله إلى من يساعدك", this::helpQr),
                Ui.navRow(a, "🩺", "تشغيل الفحص الذاتي", "يفحص الأذونات وبيانات السيارة والصوت ويقترح الإصلاح", this::selfCheck),
                Ui.switchRow(a, "🚀", "افتح التطبيق عند تشغيل الشاشة", "يفتح مباشرة بعد تشغيل السيارة", "open_on_boot", true, null));
    }

    private LinearLayout perm(String glyph, String title, boolean ok, Runnable fix) {
        TextView st = Ui.text(a, ok ? "● مفعّل" : "إصلاح", 12, ok ? Ui.GREEN : 0xFFFFFFFF, true);
        if (!ok) {
            st.setBackground(Ui.round(a, Ui.ACCENT, 14));
            st.setPadding(Ui.dp(a, 12), Ui.dp(a, 6), Ui.dp(a, 12), Ui.dp(a, 6));
        }
        LinearLayout r = Ui.listRow(a, glyph, title, null, st);
        r.setOnClickListener(v -> fix.run());
        return r;
    }

    private boolean accessibilityOn(String service) {
        String s = Settings.Secure.getString(a.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(a.getPackageName()) && s.contains(service);
    }

    private boolean listenerOn() {
        String s = Settings.Secure.getString(a.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(a.getPackageName());
    }

    private boolean carAccess() {
        return a.checkSelfPermission("android.permission.BYDAUTO_BODYWORK_GET") == PackageManager.PERMISSION_GRANTED
                || (ShellActivity.latest != null && CarData.anyLive(ShellActivity.latest));
    }

    private boolean batteryFree() {
        PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(a.getPackageName());
    }

    private void helpQr() {
        String ver;
        try { ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception e) { ver = "?"; }
        CarData.Snapshot s = ShellActivity.latest;
        String info = "BYD Mosul Plus " + ver + "\nModel: " + Build.MODEL + "\nAndroid: " + Build.VERSION.RELEASE
                + "\nDisplay: " + Build.DISPLAY + "\nCar data: " + (s != null && CarData.anyLive(s) ? "yes" : "no")
                + "\nMic: " + (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                + "\nOverlay: " + (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(a));
        android.widget.ImageView iv = new android.widget.ImageView(a);
        iv.setImageBitmap(Qr.make(info, 520));
        iv.setBackgroundColor(0xFFFFFFFF);
        new AlertDialog.Builder(a).setTitle("امسح الرمز بهاتفك وأرسله لمن يساعدك").setView(iv)
                .setPositiveButton("إغلاق", null).show();
    }

    private void selfCheck() {
        StringBuilder b = new StringBuilder();
        CarData.Snapshot s = CarData.read(a);
        b.append(CarData.anyLive(s) ? "✓ بيانات السيارة تصل\n" : "✗ بيانات السيارة لا تصل: افتح «الوصول إلى بيانات السيارة»\n");
        b.append(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ? "✓ الميكروفون\n" : "✗ الميكروفون غير مسموح\n");
        b.append(Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(a) ? "✓ العرض فوق التطبيقات\n" : "✗ العرض فوق التطبيقات غير مسموح\n");
        b.append(accessibilityOn("WheelKeyService") ? "✓ خدمة زر المقود\n" : "✗ خدمة زر المقود متوقفة\n");
        b.append(accessibilityOn("ClimateAccessibilityService") ? "✓ خدمة المكيف\n" : "• خدمة المكيف متوقفة (مطلوبة لـ DiLink 2)\n");
        b.append(listenerOn() ? "✓ معرفة الأغنية الحالية\n" : "• معرفة الأغنية الحالية متوقفة\n");
        b.append(batteryFree() ? "✓ التشغيل في الخلفية\n" : "• النظام قد يوقف التطبيق في الخلفية\n");
        b.append(s.speed != null ? "✓ السرعة: " + Math.round(s.speed) + " كم/س\n" : "• السرعة من GPS\n");
        if (s.lvVolt != null) b.append("✓ بطارية 12 فولت: ").append(String.format(Locale.US, "%.1f", s.lvVolt)).append(" V\n");
        new AlertDialog.Builder(a).setTitle("نتيجة الفحص الذاتي").setMessage(b.toString().trim())
                .setPositiveButton("حسنًا", null).show();
    }
}
