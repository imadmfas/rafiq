package com.bydassistantng.shell;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bydassistantng.features.NavActivity;
import com.bydassistantng.service.MediaAccessService;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** الرئيسية — the live cluster with date, drive mode buttons, "Where to?" and a small media player. */
public class HomePage implements Page {

    private final ShellActivity a;
    private final LinearLayout root;
    private final ClusterView cluster;
    private final TextView header, track;
    private final TextView[] modes = new TextView[3];
    private final TextView playBtn;
    private final Handler h = new Handler(Looper.getMainLooper());

    HomePage(ShellActivity a) {
        this.a = a;
        root = Ui.col(a);
        int p = Ui.dp(a, 12);
        root.setPadding(Ui.dp(a, 64), p, Ui.dp(a, 64), Ui.dp(a, 6));

        // header: style button, date // time // temperature
        LinearLayout top = Ui.row(a);
        header = Ui.text(a, "", 14, Ui.MUTED, true);
        header.setGravity(Gravity.CENTER);
        top.addView(header, Ui.weight(1));
        TextView styleBtn = Ui.text(a, "☰", 18, Ui.TEXT, true);
        styleBtn.setPadding(p, 0, p, 0);
        styleBtn.setOnClickListener(v -> pickStyle());
        top.addView(styleBtn);
        root.addView(top);

        cluster = new ClusterView(a);
        cluster.setStyle(ClusterView.styleOf(a));
        cluster.setLive(true, Ui.prefs(a).getBoolean("lite_mode", false));
        root.addView(cluster, new LinearLayout.LayoutParams(-1, 0, 1f));

        // bottom row: Where to? · ECO NORMAL SPORT · media
        LinearLayout bottom = Ui.row(a);
        bottom.setPadding(0, Ui.dp(a, 6), 0, 0);

        TextView where = Ui.text(a, "➤  إلى أين؟", 15, Ui.TEXT, true);
        where.setOnClickListener(v -> openNav());
        bottom.addView(where, Ui.weight(1));

        LinearLayout modeRow = Ui.row(a);
        String[] words = {"eco", "normal", "sport"};
        String[] labels = {"ECO", "NORMAL", "SPORT"};
        for (int i = 0; i < 3; i++) {
            final String w = words[i];
            TextView m = Ui.text(a, labels[i], 12, Ui.TEXT, true);
            m.setGravity(Gravity.CENTER);
            m.setPadding(Ui.dp(a, 12), Ui.dp(a, 7), Ui.dp(a, 12), Ui.dp(a, 7));
            m.setBackground(Ui.stroke(a, Ui.CARD, Ui.LINE, 8));
            m.setOnClickListener(v -> setMode(w));
            Ui.springy(m);
            modes[i] = m;
            LinearLayout.LayoutParams l = Ui.lp(-2, -2);
            l.setMargins(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
            modeRow.addView(m, l);
        }
        bottom.addView(modeRow);

        LinearLayout media = Ui.row(a);
        media.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        track = Ui.text(a, "لا توجد موسيقى", 12, Ui.MUTED, false);
        track.setSingleLine(true);
        track.setEllipsize(TextUtils.TruncateAt.END);
        track.setMaxWidth(Ui.dp(a, 180));
        media.addView(track);
        TextView prev = control("⏮", KeyEvent.KEYCODE_MEDIA_PREVIOUS);
        playBtn = control("⏯", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        TextView next = control("⏭", KeyEvent.KEYCODE_MEDIA_NEXT);
        media.addView(next);
        media.addView(playBtn);
        media.addView(prev);
        bottom.addView(media, Ui.weight(1));

        root.addView(bottom);
        paintModes(Ui.prefs(a).getString("drive_mode_shown", "normal"));
    }

    private TextView control(String glyph, int key) {
        TextView t = Ui.text(a, glyph, 18, Ui.TEXT, false);
        t.setPadding(Ui.dp(a, 8), 0, Ui.dp(a, 8), 0);
        t.setOnClickListener(v -> mediaKey(key));
        return t;
    }

    private void mediaKey(int code) {
        AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        long t = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0));
        h.postDelayed(this::refreshTrack, 600);
    }

    private void setMode(String word) {
        paintModes(word);
        Ui.prefs(a).edit().putString("drive_mode_shown", word).apply();
        if ("eco".equals(word) || "sport".equals(word) || "normal".equals(word)) {
            if ("eco".equals(Ui.prefs(a).getString("accent_by", "")) || "sport".equals(Ui.prefs(a).getString("accent_by", ""))
                    || "normal".equals(Ui.prefs(a).getString("accent_by", ""))) {
                Ui.prefs(a).edit().putString("accent_by", word).apply();
            }
        }
        ShellBridge.switchDriveMode(a, word, a::say);
    }

    private String paintedMode;

    private void paintModes(String word) {
        paintedMode = word;
        String[] words = {"eco", "normal", "sport"};
        int[] colors = {0xFF22C55E, Ui.livingTheme(a) >= 0 ? 0xFF3B7BFF : Ui.ACCENT, 0xFFEF4444};
        for (int i = 0; i < 3; i++) {
            boolean on = words[i].equals(word);
            modes[i].setBackground(on ? Ui.round(a, colors[i], 8) : Ui.stroke(a, Ui.CARD, Ui.LINE, 8));
            modes[i].setTextColor(on ? Color.WHITE : Ui.TEXT);
        }
    }

    private void openNav() {
        String pkg = Ui.prefs(a).getString("nav_app", "");
        Intent i = pkg.isEmpty() ? null : a.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) i = a.getPackageManager().getLaunchIntentForPackage("com.waze");
        if (i == null) i = new Intent(a, NavActivity.class);
        a.startActivity(i);
    }

    private void pickStyle() {
        String[] names = new String[ClusterView.GALLERY.length];
        for (int i = 0; i < names.length; i++) names[i] = ClusterView.STYLE_NAMES[ClusterView.GALLERY[i]];
        new android.app.AlertDialog.Builder(a)
                .setTitle("شكل الواجهة")
                .setItems(names, (d, which) -> {
                    Ui.prefs(a).edit().putInt("cluster_style", ClusterView.GALLERY[which]).apply();
                    // The colours of the whole shell go with the design.
                    a.rebuild();
                })
                .show();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            String date = new SimpleDateFormat("EEE d MMM", new Locale("ar")).format(new Date());
            String time = new SimpleDateFormat(Ui.prefs(a).getBoolean("clock_24", false) ? "HH:mm" : "hh:mm a", Locale.US).format(new Date());
            CarData.Snapshot s = ShellActivity.latest;
            String temp = (s != null && s.outTemp != null) ? Math.round(s.outTemp) + "°C" : "";
            // Each part keeps its own direction, or the clock and the degrees change places in the Arabic line.
            header.setText("\u2067" + date + "\u2069  //  \u2066" + time + "\u2069" + (temp.isEmpty() ? "" : "  //  \u2066" + temp + "\u2069"));
            refreshTrack();
            h.postDelayed(this, 5000);
        }
    };

    private void refreshTrack() {
        try {
            MediaSessionManager msm = (MediaSessionManager) a.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> list = msm.getActiveSessions(new ComponentName(a, MediaAccessService.class));
            for (MediaController mc : list) {
                MediaMetadata md = mc.getMetadata();
                PlaybackState st = mc.getPlaybackState();
                if (md == null) continue;
                String title = md.getString(MediaMetadata.METADATA_KEY_TITLE);
                String artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
                if (title == null) continue;
                track.setText(artist == null ? title : title + " — " + artist);
                boolean playing = st != null && st.getState() == PlaybackState.STATE_PLAYING;
                playBtn.setText(playing ? "⏸" : "▶");
                return;
            }
        } catch (Exception ignored) {
            // no notification access yet: keep the plain controls
        }
        track.setText("لا توجد موسيقى");
    }

    @Override public View view() { return root; }

    @Override public void onShow() {
        cluster.setStyle(ClusterView.styleOf(a));
        cluster.setLive(true, Ui.prefs(a).getBoolean("lite_mode", false));
        h.post(tick);
    }

    @Override public void onHide() { h.removeCallbacks(tick); }

    @Override public void onCar(CarData.Snapshot s) {
        // The mode the car is in, not only the last one pressed here.
        if (s.driveMode != null && !s.driveMode.equals(paintedMode)) paintModes(s.driveMode);
        double peak = a.peakPower();
        Double range = s.evRange != null ? s.evRange : s.fuelRange;
        boolean onPhone = "phone".equals(Ui.prefs(a).getString("speed_reading", "car"));
        cluster.setFuel(s.fuelPct);
        cluster.setData(onPhone ? null : s.speed, s.gearLetter(), s.soc, range, s.powerKw,
                Double.isNaN(peak) ? null : peak, a.zeroTo100());
    }
}
