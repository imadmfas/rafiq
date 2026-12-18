package com.bydassistantng.shell;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.icu.util.IslamicCalendar;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bydassistantng.features.TranslatorActivity;
import com.bydassistantng.service.MediaAccessService;
import com.bydassistantng.ui.MainActivity;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The floating elements shown over other apps: date and hijri card, current song, live car data bar,
 * speed limit board, a microphone button and a translate button. Each can be dragged and remembers
 * where it was left. Which ones show is set in Settings → Floating; their size in Settings → Appearance.
 */
public class FloatingService extends Service implements LocationListener {

    private static final String[] KEYS = {"float_date", "float_song", "float_bar", "float_speedlimit", "float_mic", "float_translate"};

    /** Starts or stops the service to match the settings. */
    public static void sync(Context c) {
        boolean any = false;
        for (String k : KEYS) any |= Ui.prefs(c).getBoolean(k, false);
        Intent i = new Intent(c, FloatingService.class);
        boolean allowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
        try {
            if (any && allowed) {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            } else {
                c.stopService(i);
            }
        } catch (Exception ignored) { }
    }

    private WindowManager wm;
    private final List<View> shown = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private HandlerThread worker;
    private Handler work;
    private TextView dateV, songV, barV, limitV, speedV;
    private volatile int speedLimit = -1;
    private Location lastLimitAt;
    private long lastLimitTime;
    private SharedPreferences.OnSharedPreferenceChangeListener prefWatch;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        foreground();
        rebuild();
        return START_STICKY;
    }

    private void foreground() {
        String ch = "floating";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(ch, "العناصر العائمة", NotificationManager.IMPORTANCE_MIN));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, ch) : new Notification.Builder(this);
        b.setContentTitle("العناصر العائمة تعمل").setSmallIcon(android.R.drawable.ic_menu_view);
        try { startForeground(52, b.build()); } catch (Exception ignored) { }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        worker = new HandlerThread("floating");
        worker.start();
        work = new Handler(worker.getLooper());
        work.post(loop);
        prefWatch = (sp, key) -> {
            if (key != null && (key.startsWith("float_") || key.startsWith("size_"))) main.post(this::rebuild);
        };
        Ui.prefs(this).registerOnSharedPreferenceChangeListener(prefWatch);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 10, this, Looper.getMainLooper());
            } catch (Exception ignored) { }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Ui.prefs(this).unregisterOnSharedPreferenceChangeListener(prefWatch);
        clear();
        if (worker != null) worker.quitSafely();
        try { ((LocationManager) getSystemService(Context.LOCATION_SERVICE)).removeUpdates(this); } catch (Exception ignored) { }
    }

    private void clear() {
        for (View v : shown) { try { wm.removeView(v); } catch (Exception ignored) { } }
        shown.clear();
        dateV = songV = barV = limitV = speedV = null;
    }

    private float scale(String key) { return Ui.prefs(this).getInt(key, 100) / 100f; }

    private void rebuild() {
        clear();
        Ui.applyPalette(this);
        SharedPreferences p = Ui.prefs(this);
        if (p.getBoolean("float_date", false)) dateV = add("date", pill(14 * scale("size_island")), 40, 40);
        if (p.getBoolean("float_song", false)) {
            songV = add("song", pill(13 * scale("size_island")), 40, 140);
            songV.setOnClickListener(v -> mediaToggle());
        }
        if (p.getBoolean("float_bar", false)) barV = add("bar", pill(15 * scale("size_bar")), 300, 20);
        if (p.getBoolean("float_speedlimit", false)) {
            limitV = add("limit", circle(22 * scale("size_speedlimit"), Color.WHITE, 0xFFDC2626), 40, 260);
            speedV = add("speed", circle(22 * scale("size_speed"), 0xFF0F172A, 0xFF3B7BFF), 120, 260);
        }
        if (p.getBoolean("float_mic", false)) {
            TextView mic = add("mic", circle(20 * scale("size_mic"), 0xFF2F6BFF, 0xFF2F6BFF), 20, 400);
            mic.setText("🎙");
            mic.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        }
        if (p.getBoolean("float_translate", false)) {
            TextView tr = add("translate", circle(18 * scale("size_mic"), 0xFF0EA5E9, 0xFF0EA5E9), 20, 480);
            tr.setText("🌐");
            tr.setOnClickListener(v -> startActivity(new Intent(this, TranslatorActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        }
        if (shown.isEmpty()) stopSelf();
    }

    private TextView pill(float sp) {
        TextView t = Ui.text(this, "…", sp, Color.WHITE, true);
        t.setBackground(Ui.round(this, 0xE60F172A, 14));
        int p = Ui.dp(this, 10);
        t.setPadding(p + p / 2, p, p + p / 2, p);
        return t;
    }

    private TextView circle(float sp, int fill, int ring) {
        TextView t = Ui.text(this, "—", sp, fill == Color.WHITE ? Color.BLACK : Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(fill);
        g.setStroke(Ui.dp(this, 5), ring);
        t.setBackground(g);
        int s = Ui.dp(this, sp * 3.2f);
        t.setMinWidth(s);
        t.setMinHeight(s);
        return t;
    }

    @SuppressLint("ClickableViewAccessibility")
    private TextView add(String id, TextView v, int defX, int defY) {
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2, -2, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        SharedPreferences pos = getSharedPreferences("float_pos", MODE_PRIVATE);
        lp.x = pos.getInt(id + "_x", Ui.dp(this, defX));
        lp.y = pos.getInt(id + "_y", Ui.dp(this, defY));
        final float[] start = new float[4];
        final boolean[] moved = {false};
        v.setOnTouchListener((view, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = lp.x; start[1] = lp.y; start[2] = e.getRawX(); start[3] = e.getRawY(); moved[0] = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - start[2], dy = e.getRawY() - start[3];
                    if (Math.abs(dx) + Math.abs(dy) > Ui.dp(this, 8)) moved[0] = true;
                    if (moved[0]) {
                        lp.x = (int) (start[0] + dx);
                        lp.y = (int) (start[1] + dy);
                        try { wm.updateViewLayout(view, lp); } catch (Exception ignored) { }
                    }
                    return moved[0];
                case MotionEvent.ACTION_UP:
                    if (moved[0]) { pos.edit().putInt(id + "_x", lp.x).putInt(id + "_y", lp.y).apply(); return true; }
                    return false;
                default:
                    return false;
            }
        });
        try { wm.addView(v, lp); shown.add(v); } catch (Exception ignored) { }
        return v;
    }

    // ---------- updates ----------

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            CarData.Snapshot s = ShellActivity.latest != null && System.currentTimeMillis() - ShellActivity.latest.at < 3000
                    ? ShellActivity.latest : CarData.read(getApplicationContext());
            if (s.speed == null && gpsSpeed >= 0) s.speed = gpsSpeed;
            String song = currentSong();
            main.post(() -> paint(s, song));
            work.postDelayed(this, Ui.prefs(FloatingService.this).getBoolean("lite_mode", false) ? 3000 : 1000);
        }
    };

    private double gpsSpeed = -1;

    private void paint(CarData.Snapshot s, String song) {
        if (dateV != null) {
            Date now = new Date();
            String time = new SimpleDateFormat(Ui.prefs(this).getBoolean("clock_24", false) ? "HH:mm" : "hh:mm a", Locale.US).format(now);
            String date = new SimpleDateFormat("EEE d MMM", new Locale("ar")).format(now);
            String temp = s.outTemp != null ? "  " + Math.round(s.outTemp) + "°" : "";
            dateV.setText(time + temp + "\n" + date + "  ·  " + hijri());
        }
        if (songV != null) {
            songV.setVisibility(song == null ? View.GONE : View.VISIBLE);
            if (song != null) songV.setText("🎵 " + song);
        }
        if (barV != null) {
            Double range = s.evRange != null ? s.evRange : s.fuelRange;
            barV.setText(String.format(Locale.US, "🔋 %s   ⏱ %s   ⟶ %s",
                    s.soc == null ? "—" : Math.round(s.soc) + "%",
                    s.speed == null ? "—" : Math.round(s.speed) + " كم/س",
                    range == null ? "—" : Math.round(range) + " كم"));
        }
        if (speedV != null) speedV.setText(s.speed == null ? "—" : String.valueOf(Math.round(s.speed)));
        if (limitV != null) {
            limitV.setText(speedLimit > 0 ? String.valueOf(speedLimit) : "—");
            boolean over = speedLimit > 0 && s.speed != null && s.speed > speedLimit + 3;
            limitV.setTextColor(over ? 0xFFDC2626 : Color.BLACK);
        }
    }

    private String hijri() {
        try {
            IslamicCalendar ic = new IslamicCalendar();
            ic.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            int adj = Integer.parseInt(Ui.prefs(this).getString("hijri_adj", "0"));
            ic.add(IslamicCalendar.DAY_OF_MONTH, adj);
            String[] months = {"محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};
            return ic.get(IslamicCalendar.DAY_OF_MONTH) + " " + months[ic.get(IslamicCalendar.MONTH)] + " " + ic.get(IslamicCalendar.YEAR) + " هـ";
        } catch (Throwable t) {
            return "";
        }
    }

    private String currentSong() {
        if (songV == null) return null;
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            for (MediaController mc : msm.getActiveSessions(new ComponentName(this, MediaAccessService.class))) {
                PlaybackState st = mc.getPlaybackState();
                MediaMetadata md = mc.getMetadata();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING && md != null) {
                    String t = md.getString(MediaMetadata.METADATA_KEY_TITLE);
                    if (t != null) return t;
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private void mediaToggle() {
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            for (MediaController mc : msm.getActiveSessions(new ComponentName(this, MediaAccessService.class))) {
                PlaybackState st = mc.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) { mc.getTransportControls().pause(); return; }
            }
        } catch (Exception ignored) { }
    }

    // ---------- speed limit (OpenStreetMap) ----------

    @Override
    public void onLocationChanged(Location loc) {
        gpsSpeed = loc.hasSpeed() ? loc.getSpeed() * 3.6 : gpsSpeed;
        if (limitV == null) return;
        long now = System.currentTimeMillis();
        boolean far = lastLimitAt == null || loc.distanceTo(lastLimitAt) > 150;
        if (far && now - lastLimitTime > 15_000) {
            lastLimitAt = loc;
            lastLimitTime = now;
            work.post(() -> speedLimit = lookupLimit(loc.getLatitude(), loc.getLongitude()));
        }
    }

    /** Asks OpenStreetMap's Overpass service for the maxspeed of the nearest road; -1 when unknown. */
    static int lookupLimit(double lat, double lon) {
        try {
            String q = "[out:json][timeout:8];way(around:25," + lat + "," + lon + ")[highway][maxspeed];out tags 1;";
            URL u = new URL("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8"));
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()));
            StringBuilder b = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) b.append(line);
            r.close();
            Matcher m = Pattern.compile("\"maxspeed\"\\s*:\\s*\"(\\d+)").matcher(b);
            return m.find() ? Integer.parseInt(m.group(1)) : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
}
