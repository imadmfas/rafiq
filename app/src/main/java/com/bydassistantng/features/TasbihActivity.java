package com.bydassistantng.features;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

/** مسبحة إلكترونية — big tap counter with 33/99 presets, cycle counting, haptics. */
public class TasbihActivity extends Activity {

    private int count, target = 33, cycles;
    private TextView counter, cyclesView, dhikr;
    private SharedPreferences prefs;
    private Vibrator vib;
    private final String[] adhkar = {"سبحان الله", "الحمد لله", "الله أكبر", "لا إله إلا الله",
            "أستغفر الله", "لا حول ولا قوة إلا بالله", "اللهم صلِّ على محمد"};
    private int dhikrIdx;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("tasbih", MODE_PRIVATE);
        count = prefs.getInt("count", 0);
        cycles = prefs.getInt("cycles", 0);
        target = prefs.getInt("target", 33);
        dhikrIdx = prefs.getInt("dhikr", 0);
        vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("المسبحة");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        Spinner dhikrSpin = new Spinner(this);
        dhikrSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, adhkar));
        dhikrSpin.setSelection(dhikrIdx);
        root.addView(dhikrSpin);

        dhikr = new TextView(this);
        dhikr.setTextSize(30);
        dhikr.setTextColor(Color.rgb(120, 220, 170));
        dhikr.setTypeface(Typeface.DEFAULT_BOLD);
        dhikr.setGravity(Gravity.CENTER);
        dhikr.setPadding(0, dp(8), 0, dp(8));
        root.addView(dhikr);

        counter = new TextView(this);
        counter.setTextSize(96);
        counter.setTextColor(Color.WHITE);
        counter.setTypeface(Typeface.DEFAULT_BOLD);
        counter.setGravity(Gravity.CENTER);
        root.addView(counter);

        cyclesView = new TextView(this);
        cyclesView.setTextSize(18);
        cyclesView.setTextColor(Color.rgb(170, 190, 210));
        cyclesView.setGravity(Gravity.CENTER);
        root.addView(cyclesView);

        Button tap = new Button(this);
        tap.setText("سبّح");
        tap.setTextSize(28);
        tap.setBackgroundColor(Color.rgb(30, 90, 70));
        tap.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, 0, 3f);
        tp.setMargins(0, dp(12), 0, dp(12));
        root.addView(tap, tp);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(controls, new LinearLayout.LayoutParams(-1, -2));

        Spinner targetSpin = new Spinner(this);
        final Integer[] targets = {33, 99, 100, 500, 1000};
        targetSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, targets));
        for (int i = 0; i < targets.length; i++) if (targets[i] == target) targetSpin.setSelection(i);
        controls.addView(targetSpin, new LinearLayout.LayoutParams(0, -2, 1f));

        Button reset = new Button(this);
        reset.setText("تصفير");
        controls.addView(reset, new LinearLayout.LayoutParams(0, -2, 1f));

        setContentView(root);
        render();

        tap.setOnClickListener(v -> {
            count++;
            if (count >= target) { cycles++; count = 0; buzz(200); } else buzz(40);
            persist(); render();
        });
        reset.setOnClickListener(v -> { count = 0; cycles = 0; persist(); render(); });
        dhikrSpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                dhikrIdx = pos; prefs.edit().putInt("dhikr", pos).apply(); render();
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        targetSpin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                target = targets[pos]; prefs.edit().putInt("target", target).apply(); render();
            }
            public void onNothingSelected(AdapterView<?> p) { }
        });
    }

    private void buzz(int ms) {
        if (vib == null || !vib.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        else vib.vibrate(ms);
    }

    private void persist() {
        prefs.edit().putInt("count", count).putInt("cycles", cycles).apply();
    }

    private void render() {
        dhikr.setText(adhkar[dhikrIdx]);
        counter.setText(String.valueOf(count));
        cyclesView.setText("الهدف: " + target + "    الدورات المكتملة: " + cycles
                + "    الإجمالي: " + (cycles * target + count));
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
