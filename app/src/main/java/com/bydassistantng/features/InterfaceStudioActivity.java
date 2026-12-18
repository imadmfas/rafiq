package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * أستوديو الواجهة — customize the launcher's animated ambient layer: choose an
 * effect (sequential chevrons, arrow column, dashes, dots, halo, single arrow),
 * set its speed, and see it live in the preview. Saved via {@link UiTheme}.
 */
public class InterfaceStudioActivity extends Activity {

    private AmbientEffectView preview;
    private LinearLayout list;
    private int selected;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        selected = UiTheme.effect(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.windowBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("أستوديو الواجهة");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("اختر شكل التأثير المتحرك لواجهة التطبيق، وعدّل سرعته.");
        hint.setTextColor(Color.rgb(170,190,210)); hint.setTextSize(14);
        hint.setPadding(0, UiTheme.dp(this,4), 0, UiTheme.dp(this,10));
        root.addView(hint);

        // live preview
        FrameLayout prev = new FrameLayout(this);
        prev.setBackground(UiTheme.windowBg(this));
        preview = new AmbientEffectView(this);
        preview.setForcedEffect(selected);
        prev.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        TextView tag = new TextView(this);
        tag.setText("معاينة حيّة"); tag.setTextColor(Color.rgb(120,220,170)); tag.setPadding(UiTheme.dp(this,10),UiTheme.dp(this,8),0,0);
        prev.addView(tag);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, UiTheme.dp(this, 200));
        root.addView(prev, plp);

        // speed
        LinearLayout spRow = new LinearLayout(this);
        spRow.setOrientation(LinearLayout.HORIZONTAL);
        spRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        spRow.setGravity(Gravity.CENTER_VERTICAL);
        spRow.setPadding(0, UiTheme.dp(this,10), 0, UiTheme.dp(this,4));
        TextView sl = new TextView(this); sl.setText("السرعة"); sl.setTextColor(Color.WHITE); sl.setTextSize(16);
        spRow.addView(sl);
        SeekBar speed = new SeekBar(this);
        speed.setMax(300); speed.setProgress((int) (UiTheme.effectSpeed(this) * 100));
        spRow.addView(speed, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(spRow);

        // effect list
        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        renderList();

        Button apply = new Button(this);
        apply.setText("تطبيق على الواجهة");
        apply.setTextSize(18); apply.setBackgroundColor(Color.rgb(30, 90, 70)); apply.setTextColor(Color.WHITE);
        root.addView(apply);

        setContentView(root);

        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int pr, boolean u) { UiTheme.setEffectSpeed(InterfaceStudioActivity.this, Math.max(0.2f, pr / 100f)); }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        apply.setOnClickListener(v -> {
            UiTheme.setEffect(this, selected);
            UiSound.confirm(this);
            finish();
        });
    }

    private void renderList() {
        list.removeAllViews();
        for (int i = 0; i < UiTheme.EFFECTS.length; i++) {
            final int idx = i;
            TextView row = new TextView(this);
            row.setText(UiTheme.EFFECTS[i] + (i == selected ? "   ✓" : ""));
            row.setTextColor(i == selected ? Color.rgb(120,220,170) : Color.WHITE);
            row.setTextSize(19);
            row.setBackground(UiTheme.tileBg(this, i == selected ? 0xFF1E5A46 : 0xFF2E3A4A));
            int m = UiTheme.dp(this, 14); row.setPadding(m, m, m, m);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, 0, 0, UiTheme.dp(this,8)); row.setLayoutParams(lp);
            row.setOnClickListener(v -> { selected = idx; preview.setForcedEffect(idx); renderList(); });
            list.addView(row);
        }
    }
}
