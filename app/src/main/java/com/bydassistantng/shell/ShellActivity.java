package com.bydassistantng.shell;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bydassistantng.ui.MainActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The app's main screen in the car: a page area and a bottom bar with Home, Voice,
 * Apps, Statistics and Settings, plus two floating bubbles (the assistant and search).
 * It reads the car about once a second and hands each reading to the visible page.
 */
public class ShellActivity extends Activity implements LocationListener {

    public static final String EXTRA_TAB = "tab";

    private FrameLayout pageArea;
    private final Page[] pages = new Page[5];
    private final TextView[] tabs = new TextView[5];
    private int current = -1;
    private TextView clock;

    private HandlerThread carThread;
    private Handler carHandler;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running;

    // derived driving values
    private double gpsSpeed = -1;
    private long lastTick;
    private double peakPower = Double.NaN;
    private long accelStart;
    private boolean armed0to100;
    private Double lastZeroTo100;
    private boolean startVoltLogged;
    public static CarData.Snapshot latest;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyPalette(this);
        if (Ui.prefs(this).getBoolean("keep_screen_on", true)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float last = StatsStore.last0to100(this);
        if (last > 0) lastZeroTo100 = (double) last;
        build();
        FloatingService.sync(this);
        PhoneLink.sync(this);
        new Thread(() -> BackupActivity.autoBackup(getApplicationContext())).start();
        int tab = getIntent().getIntExtra(EXTRA_TAB, 0);
        show(tab);
    }

    private void build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout column = Ui.col(this);
        pageArea = new FrameLayout(this);
        column.addView(pageArea, new LinearLayout.LayoutParams(-1, 0, 1f));
        column.addView(bottomBar(), Ui.lp(-1, Ui.dp(this, 58)));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        // floating bubbles: assistant (left) and search (right)
        int s = Ui.dp(this, 46);
        TextView assistant = bubble("🎙", Ui.livingTheme(this) >= 0 ? Ui.ACCENT : 0xFF2F6BFF);
        assistant.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
        FrameLayout.LayoutParams al = Ui.frame(s, s, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        al.leftMargin = Ui.dp(this, 8);
        root.addView(assistant, al);

        TextView search = bubble("🔍", Ui.livingTheme(this) >= 0 ? Ui.CARD2 : 0xFF2F6BFF);
        search.setOnClickListener(v -> openSearch());
        FrameLayout.LayoutParams sl = Ui.frame(s, s, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        sl.rightMargin = Ui.dp(this, 8);
        sl.topMargin = -Ui.dp(this, 40);
        root.addView(search, sl);

        if (Ui.prefs(this).getBoolean("float_bubbles", true)) {
            assistant.setVisibility(View.VISIBLE);
            search.setVisibility(View.VISIBLE);
        } else {
            assistant.setVisibility(View.GONE);
            search.setVisibility(View.GONE);
        }
        setContentView(root);
    }

    private TextView bubble(String glyph, int color) {
        TextView t = Ui.text(this, glyph, 20, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(this, color, 23));
        t.setElevation(Ui.dp(this, 6));
        Ui.springy(t);
        return t;
    }

    private View bottomBar() {
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.BG2);
        int p = Ui.dp(this, 10);
        bar.setPadding(p, 0, p, 0);

        clock = Ui.text(this, "", 16, Ui.TEXT, true);
        bar.addView(clock, Ui.weight(1));

        String[] glyphs = {"⌂", "◉", "▦", "▥", "⚙"};
        String[] names = {"الرئيسية", "الصوت", "التطبيقات", "الإحصائيات", "الإعدادات"};
        LinearLayout mid = Ui.row(this);
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            TextView t = Ui.text(this, glyphs[i], 20, Ui.TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setContentDescription(names[i]);
            t.setOnClickListener(v -> show(idx));
            Ui.springy(t);
            tabs[i] = t;
            LinearLayout.LayoutParams l = Ui.lp(Ui.dp(this, 64), Ui.dp(this, 40));
            l.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            mid.addView(t, l);
        }
        bar.addView(mid);

        LinearLayout end = Ui.row(this);
        end.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        TextView mic = Ui.text(this, "🎤", 18, Ui.TEXT, false);
        mic.setPadding(p, 0, p, 0);
        mic.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)));
        end.addView(mic);
        bar.addView(end, Ui.weight(1));
        return bar;
    }

    public void show(int idx) {
        if (idx < 0 || idx > 4) idx = 0;
        if (current == idx) return;
        int from = current;
        if (current >= 0 && pages[current] != null) pages[current].onHide();
        if (pages[idx] == null) pages[idx] = makePage(idx);
        pageArea.removeAllViews();
        View v = pages[idx].view();
        if (v.getParent() != null) ((FrameLayout) v.getParent()).removeView(v);
        pageArea.addView(v, new FrameLayout.LayoutParams(-1, -1));
        if (!Ui.prefs(this).getBoolean("lite_mode", false)) {
            // Pages come from the side their button is on (the bar runs right to left), or grow out of the middle the first time.
            boolean fast = Ui.prefs(this).getBoolean("anim_fast", false);
            v.setAlpha(0f);
            if (from < 0) { v.setScaleX(0.94f); v.setScaleY(0.94f); v.setTranslationX(0f); }
            else { v.setScaleX(1f); v.setScaleY(1f); v.setTranslationX((idx > from ? -1 : 1) * Ui.dp(this, 70)); }
            v.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f).setDuration(fast ? 180 : 340)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        }
        current = idx;
        pages[idx].onShow();
        if (latest != null) pages[idx].onCar(latest);
        for (int i = 0; i < 5; i++) {
            boolean on = i == idx;
            tabs[i].setBackground(on ? Ui.round(this, Ui.PINK, 10) : null);
            tabs[i].setTextColor(on ? Ui.on(Ui.PINK) : Ui.TEXT);
        }
    }

    private Page makePage(int idx) {
        switch (idx) {
            case 1: return new VoicePage(this);
            case 2: return new AppsPage(this);
            case 3: return new StatsPage(this);
            case 4: return new SettingsPage(this);
            default: return new HomePage(this);
        }
    }

    /** Rebuilds every page, e.g. after the theme or colour changed. */
    public void rebuild() {
        int keep = current < 0 ? 0 : current;
        for (int i = 0; i < 5; i++) { if (pages[i] != null) pages[i].onHide(); pages[i] = null; }
        current = -1;
        Ui.applyPalette(this);
        build();
        show(keep);
    }

    // ---------- car polling ----------

    @Override
    protected void onResume() {
        super.onResume();
        running = true;
        carThread = new HandlerThread("car-reader");
        carThread.start();
        carHandler = new Handler(carThread.getLooper());
        carHandler.post(carLoop);
        main.post(clockLoop);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
            } catch (Exception ignored) { }
        }
        if (current >= 0 && pages[current] != null) pages[current].onShow();
    }

    @Override
    protected void onPause() {
        super.onPause();
        running = false;
        if (carThread != null) carThread.quitSafely();
        main.removeCallbacks(clockLoop);
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) lm.removeUpdates(this);
        } catch (Exception ignored) { }
        if (current >= 0 && pages[current] != null) pages[current].onHide();
    }

    private final Runnable clockLoop = new Runnable() {
        @Override public void run() {
            boolean h24 = Ui.prefs(ShellActivity.this).getBoolean("clock_24", false);
            clock.setText(new SimpleDateFormat(h24 ? "HH:mm" : "hh:mm a", Locale.US).format(new Date()));
            main.postDelayed(this, 10_000);
        }
    };

    private final Runnable carLoop = new Runnable() {
        @Override public void run() {
            if (!running) return;
            CarData.Snapshot s = CarData.read(getApplicationContext());
            boolean gpsFirst = "gps".equals(Ui.prefs(ShellActivity.this).getString("speed_source", "car"));
            if ((gpsFirst || s.speed == null) && gpsSpeed >= 0) s.speed = gpsSpeed;
            derive(s);
            latest = s;
            main.post(() -> { if (current >= 0 && pages[current] != null) pages[current].onCar(s); });
            boolean lite = Ui.prefs(ShellActivity.this).getBoolean("lite_mode", false);
            long next = (s.speed != null && s.speed > 0.5) ? 300 : (lite ? 3000 : 1000);
            if (running && carHandler != null) carHandler.postDelayed(this, next);
        }
    };

    /** Peak power, 0–100 timing, driving totals and the statistics log, from successive readings. */
    private void derive(CarData.Snapshot s) {
        long now = s.at;
        Context c = getApplicationContext();
        if (s.powerKw != null) peakPower = Double.isNaN(peakPower) ? s.powerKw : Math.max(peakPower, s.powerKw);
        if (s.speed != null) {
            double v = s.speed;
            if (v < 1) { armed0to100 = true; accelStart = 0; }
            else if (armed0to100 && accelStart == 0) accelStart = now;
            if (armed0to100 && accelStart > 0 && v >= 100) {
                double sec = (now - accelStart) / 1000.0;
                armed0to100 = false;
                if (sec > 1.5 && sec < 40) {
                    lastZeroTo100 = sec;
                    StatsStore.setBest0to100(c, sec);
                }
            }
            if (lastTick > 0 && v > 0.5) {
                double dt = (now - lastTick) / 1000.0;
                if (dt < 10) StatsStore.addDriving(c, v * dt / 3600.0, dt, v);
            }
        }
        lastTick = now;
        if (s.lvVolt != null) {
            if (!startVoltLogged) { StatsStore.logVoltage(c, s.lvVolt, "start"); startVoltLogged = true; }
            else if (s.speed != null && s.speed > 5) StatsStore.logVoltage(c, s.lvVolt, "drive");
        }
        if (s.soc != null) StatsStore.logSoc(c, s.soc);
    }

    public double peakPower() { return peakPower; }
    public Double zeroTo100() { return lastZeroTo100; }

    @Override public void onLocationChanged(Location loc) {
        gpsSpeed = loc.hasSpeed() ? loc.getSpeed() * 3.6 : 0;
        ArrivalRemindersActivity.check(this, loc);
    }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { gpsSpeed = -1; }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }

    // ---------- search ----------

    private void openSearch() {
        LinearLayout box = Ui.col(this);
        int p = Ui.dp(this, 14);
        box.setPadding(p, p, p, p);
        EditText q = new EditText(this);
        q.setHint("ابحث عن ميزة أو تطبيق أو إعداد");
        q.setTextColor(Ui.TEXT);
        q.setHintTextColor(Ui.MUTED);
        box.addView(q);
        LinearLayout results = Ui.col(this);
        ScrollView sv = new ScrollView(this);
        sv.addView(results);
        box.addView(sv, Ui.lp(-1, Ui.dp(this, 360)));
        AlertDialog d = new AlertDialog.Builder(this).setView(box).create();
        List<AppsPage.Entry> all = AppsPage.searchable(this);
        Runnable fill = () -> {
            results.removeAllViews();
            String s = q.getText().toString().trim();
            int n = 0;
            for (AppsPage.Entry e : all) {
                if (!s.isEmpty() && !e.label.contains(s) && !e.label.toLowerCase(Locale.ROOT).contains(s.toLowerCase(Locale.ROOT))) continue;
                LinearLayout r = Ui.navRow(this, e.glyph, e.label, null, () -> { d.dismiss(); e.open(this); });
                results.addView(r);
                if (++n >= 40) break;
            }
        };
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence a, int b, int c, int e) { }
            @Override public void onTextChanged(CharSequence a, int b, int c, int e) { fill.run(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        fill.run();
        d.show();
        if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(Ui.round(this, Ui.CARD, 18));
    }

    @Override
    public void onBackPressed() {
        if (current != 0) show(0);
        else if (!Ui.prefs(this).getBoolean("as_launcher", false)) super.onBackPressed();
    }

    /** Small helper for pages: a toast-like line at the bottom. */
    public void say(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }
}
