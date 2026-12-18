package com.bydassistantng.features;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

/**
 * Theming engine for the launcher and feature screens: several visual themes
 * (colors, gradients, tile shapes) the user can switch between, plus the
 * UI-sound on/off flag. Everything is drawn in code — no image assets.
 */
public final class UiTheme {
    private UiTheme() {}

    public static final class T {
        public final String name;
        public final int bgTop, bgBottom, cardTop, cardBottom, accent, text, stroke;
        public final int cornerDp;
        public final boolean perTileHue;
        T(String n, int bt, int bb, int ct, int cb, int ac, int tx, int st, int corner, boolean hue) {
            name = n; bgTop = bt; bgBottom = bb; cardTop = ct; cardBottom = cb;
            accent = ac; text = tx; stroke = st; cornerDp = corner; perTileHue = hue;
        }
    }

    public static final T[] THEMES = {
            // داكن كلاسيكي — the original dark look, square-ish tiles with per-feature hue
            new T("داكن كلاسيكي", 0xFF0A0F18, 0xFF0F1826, 0, 0, 0xFF5ADC96, 0xFFFFFFFF, 0x33FFFFFF, 10, true),
            // ذهبي فاخر — black to deep brown, gold gradient tiles, strong rounding
            new T("ذهبي فاخر", 0xFF14100A, 0xFF241A0A, 0xFFB8862E, 0xFF6E5214, 0xFFE7C66B, 0xFFFFFFFF, 0x55E7C66B, 26, false),
            // كهربائي أزرق — EV neon blue
            new T("كهربائي أزرق", 0xFF04101C, 0xFF07243A, 0xFF0E6FA8, 0xFF073A5C, 0xFF59C3FF, 0xFFFFFFFF, 0x5559C3FF, 20, false),
            // رياضي أحمر — sport red on charcoal, sharp corners
            new T("رياضي أحمر", 0xFF130A0C, 0xFF240E12, 0xFFB83A2E, 0xFF5C1714, 0xFFFF6B5A, 0xFFFFFFFF, 0x55FF6B5A, 6, false),
            // أخضر زمردي — emerald
            new T("أخضر زمردي", 0xFF04140E, 0xFF07301F, 0xFF0E7A52, 0xFF063A28, 0xFF5ADC96, 0xFFFFFFFF, 0x555ADC96, 22, false),
            // فاتح أنيق — light theme
            new T("فاتح أنيق", 0xFFF2F4F8, 0xFFE2E8F0, 0xFFFFFFFF, 0xFFE9EEF5, 0xFF1E7A52, 0xFF15202B, 0x22000000, 18, false),
    };

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("ui", Context.MODE_PRIVATE); }

    public static int currentIndex(Context c) {
        if (autoTheme(c)) {
            int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            return (hour >= 6 && hour < 18) ? 5 : 0;   // فاتح نهارًا، داكن ليلًا
        }
        int i = p(c).getInt("theme", 0);
        return (i < 0 || i >= THEMES.length) ? 0 : i;
    }
    public static void setIndex(Context c, int i) { p(c).edit().putInt("theme", i).apply(); }
    public static T theme(Context c) { return THEMES[currentIndex(c)]; }

    public static boolean soundOn(Context c) { return p(c).getBoolean("sound", true); }
    public static void setSoundOn(Context c, boolean on) { p(c).edit().putBoolean("sound", on).apply(); }

    // «أستوديو الواجهة» — animated ambient effect behind the launcher.
    public static final String[] EFFECTS = {"بدون", "أسهم متتابعة", "عمود أسهم", "شرطات", "نقاط", "هالة", "سهم واحد",
            "موجات", "مطر", "فقاعات", "شبكة"};

    // Auto day/night: when on, the theme follows the clock (light by day, dark by night).
    public static boolean autoTheme(Context c) { return p(c).getBoolean("auto_theme", false); }
    public static void setAutoTheme(Context c, boolean on) { p(c).edit().putBoolean("auto_theme", on).apply(); }
    public static int effect(Context c) {
        int i = p(c).getInt("effect", 1);
        return (i < 0 || i >= EFFECTS.length) ? 1 : i;
    }
    public static void setEffect(Context c, int i) { p(c).edit().putInt("effect", i).apply(); }
    public static float effectSpeed(Context c) { return p(c).getFloat("effect_speed", 1f); }
    public static void setEffectSpeed(Context c, float s) { p(c).edit().putFloat("effect_speed", s).apply(); }

    public static boolean isLight(Context c) { return currentIndex(c) == 5; }

    /** Window/background gradient for the current theme. */
    public static GradientDrawable windowBg(Context c) {
        T t = theme(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{t.bgTop, t.bgBottom});
        return g;
    }

    /** Background for inner feature screens: theme gradient for dark themes,
     *  a dark slate for the light theme so white text stays readable there. */
    public static GradientDrawable contentBg(Context c) {
        if (isLight(c)) {
            return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFF0F1826, 0xFF0A0F18});
        }
        return windowBg(c);
    }

    /** A rounded tile background. If the theme is per-hue, blend the supplied hue; else theme card gradient. */
    public static GradientDrawable tileBg(Context c, int hue) {
        T t = theme(c);
        int top, bottom;
        if (t.perTileHue) { top = lighten(hue, 0.12f); bottom = darken(hue, 0.18f); }
        else { top = t.cardTop; bottom = t.cardBottom; }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, bottom});
        g.setCornerRadius(dp(c, t.cornerDp));
        g.setStroke(dp(c, 1), t.stroke);
        return g;
    }

    public static int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density); }

    static int darken(int col, float f) {
        int r = (int) (Color.red(col) * (1 - f)), g = (int) (Color.green(col) * (1 - f)), b = (int) (Color.blue(col) * (1 - f));
        return Color.rgb(r, g, b);
    }
    static int lighten(int col, float f) {
        int r = (int) (Color.red(col) + (255 - Color.red(col)) * f);
        int g = (int) (Color.green(col) + (255 - Color.green(col)) * f);
        int b = (int) (Color.blue(col) + (255 - Color.blue(col)) * f);
        return Color.rgb(r, g, b);
    }
}
