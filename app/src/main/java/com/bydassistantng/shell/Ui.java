package com.bydassistantng.shell;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared look of the new shell: a navy car-screen palette, cards, section titles,
 * segmented choices, switch rows and list rows. Everything is drawn in code and
 * laid out right-to-left. Settings are kept in the "shell" preferences.
 */
public final class Ui {
    private Ui() {}

    // ---- palette (dark) ----
    public static int BG = 0xFF0B1222;
    public static int BG2 = 0xFF0F1830;
    public static int CARD = 0xFF16213A;
    public static int CARD2 = 0xFF1C2946;
    public static int LINE = 0x22FFFFFF;
    public static int TEXT = 0xFFF1F5F9;
    public static int MUTED = 0xFF94A3B8;
    public static int ACCENT = 0xFF3B7BFF;
    public static int PINK = 0xFFFF2E88;
    public static int GREEN = 0xFF22C55E;
    public static int RED = 0xFFEF4444;
    public static int AMBER = 0xFFF59E0B;

    /** Applies the light or dark palette from the appearance setting before a screen is built. */
    public static void applyPalette(Context c) {
        String mode = prefs(c).getString("theme_mode", "system");
        boolean light;
        if ("light".equals(mode)) light = true;
        else if ("dark".equals(mode)) light = false;
        else if ("lights".equals(mode)) {
            int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            light = h >= 6 && h < 18;
        } else {
            int ui = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            light = ui == android.content.res.Configuration.UI_MODE_NIGHT_NO
                    && prefs(c).getBoolean("system_follows_light", false);
        }
        if (light) {
            BG = 0xFFF2F5FA; BG2 = 0xFFE6ECF5; CARD = 0xFFFFFFFF; CARD2 = 0xFFF1F4F9;
            LINE = 0x1A0F172A; TEXT = 0xFF0F172A; MUTED = 0xFF5B6B80;
        } else {
            BG = 0xFF0B1222; BG2 = 0xFF0F1830; CARD = 0xFF16213A; CARD2 = 0xFF1C2946;
            LINE = 0x22FFFFFF; TEXT = 0xFFF1F5F9; MUTED = 0xFF94A3B8;
        }
        PINK = ClusterView.tunnelColor(c);
        ACCENT = accentFor(c);
        int living = livingTheme(c);
        if (living >= 0) {
            BG = AiThemes.color(living, 0); BG2 = AiThemes.color(living, 1); CARD = AiThemes.color(living, 2); CARD2 = AiThemes.color(living, 3);
            LINE = 0x22FFFFFF; TEXT = 0xFFF6F4FA; MUTED = AiThemes.color(living, 4);
            // A colour that follows the drive mode still does.
            if ("custom".equals(prefs(c).getString("accent_by", "custom"))) ACCENT = AiThemes.color(living, 5);
            PINK = ACCENT;
        }
    }

    /** The living theme in use, or -1 where the home screen has one of the other designs. */
    public static int livingTheme(Context c) {
        int i = ClusterView.styleOf(c) - ClusterView.LIVING;
        return i >= 0 && i < AiThemes.COUNT ? i : -1;
    }

    /** Dark or white, whichever reads better on this colour. */
    public static int on(int color) {
        double l = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return l > 150 ? 0xFF0B0F18 : Color.WHITE;
    }

    /** Pressing answers under the finger. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    public static void springy(View v) {
        if (prefs(v.getContext()).getBoolean("lite_mode", false)) return;
        v.setOnTouchListener((x, e) -> {
            int act = e.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) x.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
            else if (act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start();
            return false;
        });
    }

    /** Interface colour: follows the drive mode, or the colour the user picked. */
    public static int accentFor(Context c) {
        SharedPreferences p = prefs(c);
        String by = p.getString("accent_by", "custom");
        if ("eco".equals(by)) return 0xFF22C55E;
        if ("sport".equals(by)) return 0xFFEF4444;
        if ("normal".equals(by)) return 0xFF3B7BFF;
        return p.getInt("accent_color", 0xFF3B7BFF);
    }

    public static final int[] PALETTE = {
            0xFF14B8A6, 0xFF06B6D4, 0xFF3B7BFF, 0xFF6366F1, 0xFF8B5CF6, 0xFFD946EF, 0xFFFF2E88, 0xFFF97316,
            0xFFF59E0B, 0xFFEAB308, 0xFF84CC16, 0xFF94A3B8, 0xFFE5E7EB
    };

    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences("shell", Context.MODE_PRIVATE); }

    public static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable stroke(Context c, int fill, int line, float radiusDp) {
        GradientDrawable g = round(c, fill, radiusDp);
        g.setStroke(dp(c, 1.5f), line);
        return g;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    /** A rounded card that groups rows. */
    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(round(c, CARD, 16));
        int p = dp(c, 6);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static void addCard(LinearLayout parent, View card) {
        LinearLayout.LayoutParams lp = lp(-1, -2);
        lp.bottomMargin = dp(parent.getContext(), 12);
        parent.addView(card, lp);
    }

    public static TextView section(Context c, String s) {
        TextView t = text(c, s, 14, MUTED, true);
        t.setPadding(dp(c, 6), dp(c, 10), dp(c, 6), dp(c, 6));
        return t;
    }

    /** A settings row: icon glyph, title, subtitle and an optional trailing view. */
    public static LinearLayout listRow(Context c, String glyph, String title, String sub, View trailing) {
        LinearLayout r = row(c);
        int p = dp(c, 10);
        r.setPadding(p, p, p, p);
        r.setMinimumHeight(dp(c, 56));

        TextView ic = text(c, glyph == null ? "" : glyph, 18, ACCENT, false);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(round(c, (ACCENT & 0x00FFFFFF) | 0x22000000, 10));
        LinearLayout.LayoutParams il = lp(dp(c, 38), dp(c, 38));
        il.setMarginEnd(dp(c, 10));
        r.addView(ic, il);

        LinearLayout texts = col(c);
        TextView t = text(c, title, 15, TEXT, true);
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = text(c, sub, 12, MUTED, false);
            s.setMaxLines(3);
            s.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(s);
        }
        r.addView(texts, weight(1));
        if (trailing != null) r.addView(trailing);
        return r;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(lp(-1, dp(c, 1)));
        return v;
    }

    /** A switch row bound to a boolean preference. */
    public static LinearLayout switchRow(Context c, String glyph, String title, String sub, String key, boolean def,
                                         Runnable onChange) {
        Switch sw = new Switch(c);
        sw.setChecked(prefs(c).getBoolean(key, def));
        tint(sw);
        sw.setOnCheckedChangeListener((b, on) -> {
            prefs(c).edit().putBoolean(key, on).apply();
            if (onChange != null) onChange.run();
        });
        LinearLayout r = listRow(c, glyph, title, sub, sw);
        r.setOnClickListener(v -> sw.toggle());
        return r;
    }

    public static void tint(Switch sw) {
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{Color.WHITE, 0xFFCBD5E1}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{ACCENT, 0x5594A3B8}));
    }

    /** A chevron row that runs an action. */
    public static LinearLayout navRow(Context c, String glyph, String title, String sub, Runnable action) {
        TextView chev = text(c, "‹", 22, MUTED, false);
        LinearLayout r = listRow(c, glyph, title, sub, chev);
        r.setOnClickListener(v -> { if (action != null) action.run(); });
        return r;
    }

    /** Segmented choice bound to a string preference. */
    public static LinearLayout segmented(Context c, String key, String def, String[] values, String[] labels,
                                         Runnable onChange) {
        LinearLayout seg = row(c);
        seg.setBackground(round(c, CARD2, 12));
        int p = dp(c, 4);
        seg.setPadding(p, p, p, p);
        List<TextView> items = new ArrayList<>();
        String cur = prefs(c).getString(key, def);
        for (int i = 0; i < values.length; i++) {
            final String v = values[i];
            TextView t = text(c, labels[i], 13, TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(c, 6), dp(c, 10), dp(c, 6), dp(c, 10));
            items.add(t);
            seg.addView(t, weight(1));
            t.setOnClickListener(x -> {
                prefs(c).edit().putString(key, v).apply();
                for (int j = 0; j < items.size(); j++) paintSeg(c, items.get(j), values[j].equals(v));
                if (onChange != null) onChange.run();
            });
            paintSeg(c, t, v.equals(cur));
        }
        return seg;
    }

    private static void paintSeg(Context c, TextView t, boolean on) {
        t.setBackground(on ? round(c, ACCENT, 10) : null);
        t.setTextColor(on ? on(ACCENT) : TEXT);
    }

    public interface IntPick { void pick(int index); }

    /** Segmented choice that is not stored: the caller keeps the state. */
    public static LinearLayout segmentedLocal(Context c, String[] labels, int selected, IntPick onPick) {
        LinearLayout seg = row(c);
        seg.setBackground(round(c, CARD2, 12));
        int p = dp(c, 4);
        seg.setPadding(p, p, p, p);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = text(c, labels[i], 13, TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(c, 6), dp(c, 10), dp(c, 6), dp(c, 10));
            paintSeg(c, t, i == selected);
            t.setOnClickListener(x -> onPick.pick(idx));
            seg.addView(t, weight(1));
        }
        return seg;
    }

    /** A titled block: title + subtitle over a full-width control. */
    public static LinearLayout block(Context c, String glyph, String title, String sub, View control) {
        LinearLayout b = col(c);
        b.addView(listRow(c, glyph, title, sub, null));
        LinearLayout.LayoutParams l = lp(-1, -2);
        int m = dp(c, 8);
        l.setMargins(m, 0, m, m);
        b.addView(control, l);
        return b;
    }

    /** A +/- stepper bound to an int preference. */
    public static LinearLayout stepper(Context c, String key, int def, int min, int max, int step, String unit) {
        LinearLayout r = row(c);
        TextView minus = text(c, "−", 18, ACCENT, true);
        TextView plus = text(c, "+", 18, ACCENT, true);
        TextView val = text(c, "", 14, TEXT, true);
        val.setGravity(Gravity.CENTER);
        for (TextView b : new TextView[]{minus, plus}) {
            b.setGravity(Gravity.CENTER);
            b.setBackground(round(c, CARD2, 20));
        }
        Runnable show = () -> val.setText(prefs(c).getInt(key, def) + (unit == null ? "" : " " + unit));
        show.run();
        plus.setOnClickListener(v -> { int x = Math.min(max, prefs(c).getInt(key, def) + step); prefs(c).edit().putInt(key, x).apply(); show.run(); });
        minus.setOnClickListener(v -> { int x = Math.max(min, prefs(c).getInt(key, def) - step); prefs(c).edit().putInt(key, x).apply(); show.run(); });
        int s = dp(c, 34);
        r.addView(plus, lp(s, s));
        r.addView(val, lp(dp(c, 84), -2));
        r.addView(minus, lp(s, s));
        return r;
    }

    /** A slider bound to an int preference (0..max). */
    public static SeekBar slider(Context c, String key, int def, int max, Runnable onChange) {
        SeekBar sb = new SeekBar(c);
        sb.setMax(max);
        sb.setProgress(prefs(c).getInt(key, def));
        sb.setProgressTintList(ColorStateList.valueOf(ACCENT));
        sb.setThumbTintList(ColorStateList.valueOf(ACCENT));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { if (u) prefs(c).edit().putInt(key, p).apply(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { if (onChange != null) onChange.run(); }
        });
        return sb;
    }

    /** A pill-shaped small button. */
    public static TextView pill(Context c, String s, int color, Runnable action) {
        TextView t = text(c, s, 13, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        t.setBackground(round(c, color, 18));
        t.setOnClickListener(v -> { if (action != null) action.run(); });
        return t;
    }

    public static FrameLayout.LayoutParams frame(int w, int h, int gravity) {
        FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(w, h);
        l.gravity = gravity;
        return l;
    }
}
