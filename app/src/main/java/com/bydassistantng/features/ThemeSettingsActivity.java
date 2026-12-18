package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** إعدادات المظهر — pick a theme (with live preview swatches) and toggle UI sounds. */
public class ThemeSettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        render();
    }

    private void render() {
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.windowBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        UiTheme.T cur = UiTheme.theme(this);
        boolean light = UiTheme.isLight(this);
        int textColor = light ? Color.rgb(21, 32, 43) : Color.WHITE;

        TextView title = new TextView(this);
        title.setText("المظهر والأصوات");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(textColor);
        root.addView(title);

        TextView lbl = new TextView(this);
        lbl.setText("اختر ثيمًا:");
        lbl.setTextColor(textColor);
        lbl.setTextSize(17);
        lbl.setPadding(0, UiTheme.dp(this, 12), 0, UiTheme.dp(this, 6));
        root.addView(lbl);

        int selected = UiTheme.currentIndex(this);
        for (int i = 0; i < UiTheme.THEMES.length; i++) {
            final int idx = i;
            UiTheme.T t = UiTheme.THEMES[i];

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable rowBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{t.bgTop, t.bgBottom});
            rowBg.setCornerRadius(UiTheme.dp(this, 14));
            rowBg.setStroke(UiTheme.dp(this, idx == selected ? 3 : 1), idx == selected ? t.accent : t.stroke);
            row.setBackground(rowBg);
            int m = UiTheme.dp(this, 12);
            row.setPadding(m, m, m, m);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.setMargins(0, 0, 0, UiTheme.dp(this, 10));
            row.setLayoutParams(rlp);

            // two sample tiles showing the tile style
            for (int s = 0; s < 2; s++) {
                View sw = new View(this);
                int hue = s == 0 ? 0xFF1E5A46 : 0xFF3A2E5A;
                sw.setBackground(UiTheme.tileBg(this, hue));
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(UiTheme.dp(this, 46), UiTheme.dp(this, 46));
                slp.setMargins(0, 0, UiTheme.dp(this, 8), 0);
                sw.setLayoutParams(slp);
                // approximate: use theme card gradient regardless so preview matches
                row.addView(sw);
            }

            TextView name = new TextView(this);
            name.setText(t.name + (idx == selected ? "  ✓" : ""));
            name.setTextColor(idx == 5 ? Color.rgb(21, 32, 43) : Color.WHITE);
            name.setTextSize(18);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

            row.setOnClickListener(v -> {
                UiTheme.setIndex(this, idx);
                UiSound.confirm(this);
                render();
            });
            root.addView(row);
        }

        LinearLayout soundRow = new LinearLayout(this);
        soundRow.setOrientation(LinearLayout.HORIZONTAL);
        soundRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        soundRow.setGravity(Gravity.CENTER_VERTICAL);
        soundRow.setPadding(0, UiTheme.dp(this, 16), 0, 0);
        TextView sLbl = new TextView(this);
        sLbl.setText("أصوات الواجهة");
        sLbl.setTextColor(textColor);
        sLbl.setTextSize(18);
        soundRow.addView(sLbl, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(UiTheme.soundOn(this));
        sw.setOnCheckedChangeListener((v, on) -> { UiTheme.setSoundOn(this, on); if (on) UiSound.click(this); });
        soundRow.addView(sw);
        root.addView(soundRow);

        setContentView(sv);
    }
}
