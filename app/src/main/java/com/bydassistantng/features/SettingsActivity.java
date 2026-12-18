package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * الإعدادات — one tabbed settings screen (SmartBYD-style) gathering every option:
 * المظهر (themes), التأثيرات (ambient effects + speed), الأصوات والعامة (UI sound,
 * auto day/night, about). Changes apply live.
 */
public class SettingsActivity extends Activity {

    private final String[] tabs = {"المظهر", "التأثيرات", "الأصوات والعامة"};
    private int tab;
    private LinearLayout tabBar, content;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); render(); }

    private void render() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("الإعدادات");
        title.setTextColor(white()); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        tabBar.setPadding(0, UiTheme.dp(this,10), 0, UiTheme.dp(this,10));
        root.addView(tabBar);
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(tabs[i]); t.setGravity(Gravity.CENTER); t.setTextSize(16);
            t.setTextColor(i == tab ? Color.rgb(120,220,170) : white());
            t.setTypeface(Typeface.DEFAULT_BOLD);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(UiTheme.dp(this,10));
            bg.setColor(i == tab ? 0xFF1E5A46 : 0x33FFFFFF);
            t.setBackground(bg);
            int m = UiTheme.dp(this,10); t.setPadding(m, m, m, m);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(UiTheme.dp(this,3),0,UiTheme.dp(this,3),0); t.setLayoutParams(lp);
            t.setOnClickListener(v -> { tab = idx; render(); });
            tabBar.addView(t);
        }

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        if (tab == 0) buildThemes();
        else if (tab == 1) buildEffects();
        else buildGeneral();

        setContentView(root);
    }

    private int white() { return UiTheme.isLight(this) ? Color.rgb(21,32,43) : Color.WHITE; }

    private void buildThemes() {
        for (int i = 0; i < UiTheme.THEMES.length; i++) {
            final int idx = i;
            UiTheme.T t = UiTheme.THEMES[i];
            boolean sel = !UiTheme.autoTheme(this) && i == UiTheme.currentIndex(this);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{t.bgTop, t.bgBottom});
            bg.setCornerRadius(UiTheme.dp(this,14));
            bg.setStroke(UiTheme.dp(this, sel ? 3 : 1), sel ? t.accent : t.stroke);
            row.setBackground(bg);
            int m = UiTheme.dp(this,12); row.setPadding(m,m,m,m);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1,-2); rlp.setMargins(0,0,0,UiTheme.dp(this,10)); row.setLayoutParams(rlp);
            View sw = new View(this); sw.setBackground(UiTheme.tileBg(this, 0xFF1E5A46));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(UiTheme.dp(this,44),UiTheme.dp(this,44)); slp.setMargins(0,0,UiTheme.dp(this,10),0); sw.setLayoutParams(slp);
            row.addView(sw);
            TextView name = new TextView(this); name.setText(t.name + (sel ? "  ✓" : "")); name.setTextColor(i==5?Color.rgb(21,32,43):Color.WHITE); name.setTextSize(18); name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name, new LinearLayout.LayoutParams(0,-2,1f));
            row.setOnClickListener(v -> { UiTheme.setAutoTheme(this,false); UiTheme.setIndex(this, idx); UiSound.confirm(this); render(); });
            content.addView(row);
        }
    }

    private void buildEffects() {
        int cur = UiTheme.effect(this);
        for (int i = 0; i < UiTheme.EFFECTS.length; i++) {
            final int idx = i;
            TextView row = new TextView(this);
            row.setText(UiTheme.EFFECTS[i] + (i==cur?"   ✓":""));
            row.setTextColor(i==cur?Color.rgb(120,220,170):white()); row.setTextSize(18);
            row.setBackground(UiTheme.tileBg(this, i==cur?0xFF1E5A46:0xFF2E3A4A));
            int m = UiTheme.dp(this,14); row.setPadding(m,m,m,m);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,0,0,UiTheme.dp(this,8)); row.setLayoutParams(lp);
            row.setOnClickListener(v -> { UiTheme.setEffect(this, idx); UiSound.click(this); render(); });
            content.addView(row);
        }
    }

    private void buildGeneral() {
        content.addView(switchRow("أصوات الواجهة", UiTheme.soundOn(this), (v, on) -> { UiTheme.setSoundOn(this, on); if (on) UiSound.click(this); }));
        content.addView(switchRow("تبديل تلقائي ليلي/نهاري", UiTheme.autoTheme(this), (v, on) -> { UiTheme.setAutoTheme(this, on); render(); }));

        TextView about = new TextView(this);
        about.setText("بي واي دي الموصل بلس\nلانشر ومزايا لشاشة سيارة BYD DiLink.\nتطوير: البروفيسور عماد محمد.");
        about.setTextColor(white()); about.setTextSize(15);
        about.setBackground(UiTheme.tileBg(this, 0xFF2E3A4A));
        int m = UiTheme.dp(this,14); about.setPadding(m,m,m,m);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,UiTheme.dp(this,10),0,0); about.setLayoutParams(lp);
        content.addView(about);
    }

    private View switchRow(String label, boolean checked, android.widget.CompoundButton.OnCheckedChangeListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(UiTheme.tileBg(this, 0xFF2E3A4A));
        int m = UiTheme.dp(this,12); row.setPadding(m,m,m,m);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1,-2); rlp.setMargins(0,0,0,UiTheme.dp(this,8)); row.setLayoutParams(rlp);
        TextView t = new TextView(this); t.setText(label); t.setTextColor(white()); t.setTextSize(18);
        row.addView(t, new LinearLayout.LayoutParams(0,-2,1f));
        Switch s = new Switch(this); s.setChecked(checked); s.setOnCheckedChangeListener(l);
        row.addView(s);
        return row;
    }
}
