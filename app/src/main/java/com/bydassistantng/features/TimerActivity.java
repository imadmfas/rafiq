package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;

/**
 * المؤقّت وساعة الإيقاف — a stopwatch and a countdown timer with a chime at zero.
 * Self-contained.
 */
public class TimerActivity extends Activity {

    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView display;
    private boolean stopwatch = true, running;
    private long baseMs, countdownTargetMs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button swTab = tab("ساعة الإيقاف"), tmTab = tab("مؤقّت تنازلي");
        tabs.addView(swTab, new LinearLayout.LayoutParams(0,-2,1f));
        tabs.addView(tmTab, new LinearLayout.LayoutParams(0,-2,1f));
        root.addView(tabs);

        display = new TextView(this);
        display.setTextColor(Color.WHITE); display.setTextSize(64); display.setTypeface(Typeface.MONOSPACE);
        display.setGravity(Gravity.CENTER); display.setText("00:00.0");
        display.setPadding(0, UiTheme.dp(this,24), 0, UiTheme.dp(this,24));
        root.addView(display);

        NumberPicker minP = new NumberPicker(this); minP.setMinValue(0); minP.setMaxValue(180);
        NumberPicker secP = new NumberPicker(this); secP.setMinValue(0); secP.setMaxValue(59);
        LinearLayout pick = new LinearLayout(this);
        pick.setOrientation(LinearLayout.HORIZONTAL); pick.setGravity(Gravity.CENTER);
        TextView c1 = lbl("دقيقة"), c2 = lbl("ثانية");
        pick.addView(minP); pick.addView(c1); pick.addView(secP); pick.addView(c2);
        root.addView(pick);

        LinearLayout ctrl = new LinearLayout(this);
        ctrl.setOrientation(LinearLayout.HORIZONTAL);
        ctrl.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button startBtn = big("ابدأ"), resetBtn = big("تصفير");
        ctrl.addView(startBtn, new LinearLayout.LayoutParams(0,-2,1f));
        ctrl.addView(resetBtn, new LinearLayout.LayoutParams(0,-2,1f));
        root.addView(ctrl);

        setContentView(root);

        Runnable applyMode = () -> {
            pick.setVisibility(stopwatch ? View.GONE : View.VISIBLE);
            swTab.setAlpha(stopwatch ? 1f : 0.5f);
            tmTab.setAlpha(stopwatch ? 0.5f : 1f);
            stop(); baseMs = 0; display.setText(stopwatch ? "00:00.0" : "00:00");
        };
        swTab.setOnClickListener(v -> { stopwatch = true; applyMode.run(); });
        tmTab.setOnClickListener(v -> { stopwatch = false; applyMode.run(); });
        applyMode.run();

        startBtn.setOnClickListener(v -> {
            if (running) { stop(); startBtn.setText("ابدأ"); return; }
            startBtn.setText("إيقاف");
            if (stopwatch) { baseMs = SystemClock.elapsedRealtime() - baseMs; running = true; h.post(swTick); }
            else {
                long dur = (minP.getValue() * 60L + secP.getValue()) * 1000L;
                if (dur <= 0) { startBtn.setText("ابدأ"); return; }
                countdownTargetMs = SystemClock.elapsedRealtime() + dur; running = true; h.post(cdTick);
            }
        });
        resetBtn.setOnClickListener(v -> { stop(); baseMs = 0; startBtn.setText("ابدأ"); display.setText(stopwatch ? "00:00.0" : "00:00"); });
    }

    private final Runnable swTick = new Runnable() {
        public void run() {
            if (!running) return;
            long t = SystemClock.elapsedRealtime() - baseMs;
            long m = t / 60000, s = (t / 1000) % 60, d = (t / 100) % 10;
            display.setText(String.format("%02d:%02d.%d", m, s, d));
            h.postDelayed(this, 80);
        }
    };
    private final Runnable cdTick = new Runnable() {
        public void run() {
            if (!running) return;
            long left = countdownTargetMs - SystemClock.elapsedRealtime();
            if (left <= 0) { display.setText("00:00"); running = false; UiSound.confirm(TimerActivity.this); display.setTextColor(Color.rgb(235,120,90)); return; }
            long m = left / 60000, s = (left / 1000) % 60;
            display.setText(String.format("%02d:%02d", m, s));
            h.postDelayed(this, 200);
        }
    };

    private void stop() { running = false; h.removeCallbacks(swTick); h.removeCallbacks(cdTick); display.setTextColor(Color.WHITE); }

    private Button tab(String s) { Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setBackgroundColor(Color.rgb(28,42,58)); return b; }
    private Button big(String s) { Button b = new Button(this); b.setText(s); b.setTextSize(18); b.setTextColor(Color.WHITE); b.setBackgroundColor(Color.rgb(30,90,70));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-2,1f); lp.setMargins(UiTheme.dp(this,4),UiTheme.dp(this,12),UiTheme.dp(this,4),0); b.setLayoutParams(lp); return b; }
    private TextView lbl(String s) { TextView t = new TextView(this); t.setText(s); t.setTextColor(Color.rgb(170,190,210)); t.setPadding(UiTheme.dp(this,4),0,UiTheme.dp(this,8),0); t.setGravity(Gravity.CENTER); return t; }

    @Override protected void onPause() { super.onPause(); stop(); }
}
