package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * مشغّل الموسيقى — plays audio files already on the head unit / USB, via MediaStore.
 * Needs only read access to audio, granted at runtime. No network, no car permissions.
 */
public class MusicPlayerActivity extends Activity {

    private final List<String> titles = new ArrayList<>();
    private final List<Uri> uris = new ArrayList<>();
    private MediaPlayer mp;
    private int current = -1;
    private ListView list;
    private TextView nowPlaying;
    private Button playPause;
    private SeekBar seek;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean repeat;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(12);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("مشغّل الموسيقى");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        nowPlaying = new TextView(this);
        nowPlaying.setTextSize(16);
        nowPlaying.setTextColor(Color.rgb(120, 220, 170));
        nowPlaying.setGravity(Gravity.CENTER);
        nowPlaying.setPadding(0, dp(6), 0, dp(6));
        nowPlaying.setText("اختر مقطعًا");
        root.addView(nowPlaying);

        seek = new SeekBar(this);
        root.addView(seek);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        Button prev = big("⏮"), next = big("⏭");
        playPause = big("▶");
        Button rep = big("🔁");
        bar.addView(prev, eq()); bar.addView(playPause, eq());
        bar.addView(next, eq()); bar.addView(rep, eq());

        list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);

        playPause.setOnClickListener(v -> toggle());
        next.setOnClickListener(v -> skip(1));
        prev.setOnClickListener(v -> skip(-1));
        rep.setOnClickListener(v -> { repeat = !repeat; rep.setAlpha(repeat ? 1f : 0.4f); });
        rep.setAlpha(0.4f);
        list.setOnItemClickListener((p, v, pos, id) -> play(pos));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int prog, boolean fromUser) {
                if (fromUser && mp != null) mp.seekTo(prog);
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });

        ensurePermissionThenLoad();
    }

    private void ensurePermissionThenLoad() {
        String perm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) loadTracks();
        else requestPermissions(new String[]{perm}, 7);
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 7 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) loadTracks();
        else nowPlaying.setText("يلزم إذن الوصول إلى الصوت لعرض المقاطع");
    }

    private void loadTracks() {
        titles.clear(); uris.clear();
        String[] proj = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST};
        try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj,
                MediaStore.Audio.Media.IS_MUSIC + "!=0", null, MediaStore.Audio.Media.TITLE + " ASC")) {
            if (c != null) {
                int idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                int tCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                int aCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                while (c.moveToNext()) {
                    long id = c.getLong(idCol);
                    uris.add(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id));
                    String artist = c.getString(aCol);
                    titles.add(c.getString(tCol) + (artist != null && !artist.equals("<unknown>") ? " — " + artist : ""));
                }
            }
        } catch (Exception e) {
            nowPlaying.setText("تعذّر قراءة المقاطع");
        }
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, titles) {
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(Color.WHITE);
                tv.setTextDirection(View.TEXT_DIRECTION_RTL);
                return tv;
            }
        };
        list.setAdapter(ad);
        if (titles.isEmpty()) nowPlaying.setText("لا توجد مقاطع صوتية على الجهاز");
    }

    private void play(int pos) {
        if (pos < 0 || pos >= uris.size()) return;
        current = pos;
        release();
        mp = MediaPlayer.create(this, uris.get(pos));
        if (mp == null) { nowPlaying.setText("تعذّر تشغيل المقطع"); return; }
        mp.setOnCompletionListener(m -> { if (repeat) play(current); else skip(1); });
        mp.start();
        seek.setMax(mp.getDuration());
        playPause.setText("⏸");
        nowPlaying.setText(titles.get(pos));
        tick();
    }

    private void toggle() {
        if (mp == null) { if (!uris.isEmpty()) play(0); return; }
        if (mp.isPlaying()) { mp.pause(); playPause.setText("▶"); }
        else { mp.start(); playPause.setText("⏸"); tick(); }
    }

    private void skip(int d) {
        if (uris.isEmpty()) return;
        play((current + d + uris.size()) % uris.size());
    }

    private void tick() {
        if (mp != null && mp.isPlaying()) {
            seek.setProgress(mp.getCurrentPosition());
            handler.postDelayed(this::tick, 500);
        }
    }

    private void release() {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
    }

    @Override protected void onDestroy() { super.onDestroy(); release(); }

    private Button big(String s) {
        Button b = new Button(this);
        b.setText(s); b.setTextSize(20);
        b.setBackgroundColor(Color.rgb(28, 42, 58));
        b.setTextColor(Color.WHITE);
        return b;
    }

    private LinearLayout.LayoutParams eq() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.setMargins(dp(3), 0, dp(3), 0);
        return p;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
