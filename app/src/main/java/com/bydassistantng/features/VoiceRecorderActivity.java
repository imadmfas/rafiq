package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * المسجّل الصوتي — records voice memos to the app's own storage (no extra
 * permission beyond the microphone), lists them, and plays them back.
 */
public class VoiceRecorderActivity extends Activity {

    private MediaRecorder rec;
    private MediaPlayer mp;
    private File current;
    private boolean recording;
    private long startMs;
    private Button recBtn;
    private TextView timer;
    private ListView list;
    private final List<File> files = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("المسجّل الصوتي");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        timer = new TextView(this);
        timer.setTextColor(Color.rgb(255,90,80)); timer.setTextSize(28); timer.setGravity(Gravity.CENTER);
        timer.setPadding(0, UiTheme.dp(this,8), 0, UiTheme.dp(this,8));
        root.addView(timer);

        recBtn = new Button(this);
        recBtn.setText("● بدء التسجيل"); recBtn.setTextSize(18);
        recBtn.setBackgroundColor(Color.rgb(150, 30, 30)); recBtn.setTextColor(Color.WHITE);
        root.addView(recBtn);

        TextView hh = new TextView(this);
        hh.setText("التسجيلات:"); hh.setTextColor(Color.rgb(180,200,220));
        hh.setPadding(0, UiTheme.dp(this,12), 0, UiTheme.dp(this,4));
        root.addView(hh);

        list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        loadFiles();
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels()) {
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(Color.WHITE); tv.setTextDirection(View.TEXT_DIRECTION_RTL);
                return tv;
            }
        };
        list.setAdapter(adapter);

        recBtn.setOnClickListener(v -> { if (!recording) startRec(); else stopRec(); });
        list.setOnItemClickListener((p, v, pos, id) -> play(files.get(pos)));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            File f = files.get(pos);
            new android.app.AlertDialog.Builder(this).setMessage(f.getName())
                    .setPositiveButton("حذف", (d, w) -> { f.delete(); loadFiles(); refresh(); })
                    .setNegativeButton("إغلاق", null).show();
            return true;
        });
    }

    private void startRec() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 29);
            return;
        }
        try {
            File dir = getExternalFilesDir("recordings");
            if (dir != null && !dir.exists()) dir.mkdirs();
            current = new File(dir, "مذكرة_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new java.util.Date()) + ".m4a");
            rec = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? new MediaRecorder(this) : new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioEncodingBitRate(128000);
            rec.setAudioSamplingRate(44100);
            rec.setOutputFile(current.getAbsolutePath());
            rec.prepare(); rec.start();
            recording = true; startMs = SystemClock.elapsedRealtime();
            recBtn.setText("■ إيقاف"); h.post(tick);
        } catch (Exception e) { timer.setText("تعذّر بدء التسجيل"); }
    }

    private void stopRec() {
        recording = false; h.removeCallbacks(tick); timer.setText("");
        recBtn.setText("● بدء التسجيل");
        try { if (rec != null) { rec.stop(); rec.release(); } } catch (Exception ignored) { }
        rec = null;
        loadFiles(); refresh();
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == 29 && r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) startRec();
        else timer.setText("يلزم إذن الميكروفون");
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            long s = (SystemClock.elapsedRealtime() - startMs) / 1000;
            timer.setText(String.format(Locale.US, "● %02d:%02d", s / 60, s % 60));
            h.postDelayed(this, 500);
        }
    };

    private void play(File f) {
        try {
            if (mp != null) { mp.release(); mp = null; }
            mp = new MediaPlayer(); mp.setDataSource(f.getAbsolutePath());
            mp.setOnPreparedListener(MediaPlayer::start);
            mp.prepareAsync();
        } catch (Exception ignored) { }
    }

    private void loadFiles() {
        files.clear();
        File dir = getExternalFilesDir("recordings");
        if (dir != null && dir.exists()) {
            File[] arr = dir.listFiles((d, n) -> n.endsWith(".m4a"));
            if (arr != null) { List<File> l = new ArrayList<>(Arrays.asList(arr)); Collections.sort(l, (a, b2) -> Long.compare(b2.lastModified(), a.lastModified())); files.addAll(l); }
        }
    }

    private List<String> labels() {
        List<String> l = new ArrayList<>();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US);
        for (File f : files) l.add(fmt.format(f.lastModified()) + "  (" + (f.length() / 1024) + " ك.ب)");
        return l;
    }

    private void refresh() {
        adapter.clear(); adapter.addAll(labels()); adapter.notifyDataSetChanged();
    }

    @Override protected void onPause() {
        super.onPause();
        if (recording) stopRec();
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
    }
}
