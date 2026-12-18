package com.bydassistantng.features;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * الراديو — internet radio player. Seeded with real public Quran-radio streams
 * (bundled station list); the user can add any other stream URL. Uses MediaPlayer
 * streaming over the network; no car access.
 */
public class RadioActivity extends Activity {

    private final List<String> names = new ArrayList<>();
    private final List<String> urls = new ArrayList<>();
    private MediaPlayer mp;
    private int current = -1;
    private TextView status;
    private Button playBtn;
    private ListView list;
    private ArrayAdapter<String> adapter;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("radio", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(12);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("الراديو");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(16);
        status.setTextColor(Color.rgb(120, 220, 170));
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(6), 0, dp(6));
        status.setText("اختر محطة");
        root.addView(status);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(bar);
        playBtn = btn("▶ تشغيل/إيقاف");
        Button add = btn("➕ محطة");
        bar.addView(playBtn, eq());
        bar.addView(add, eq());

        list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);
        loadStations();

        playBtn.setOnClickListener(v -> toggle());
        add.setOnClickListener(v -> addDialog());
        list.setOnItemClickListener((p, v, pos, id) -> play(pos));
    }

    private void loadStations() {
        names.clear(); urls.clear();
        try (InputStream is = getAssets().open("stations.json")) {
            StringBuilder sb = new StringBuilder();
            BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String line; while ((line = br.readLine()) != null) sb.append(line);
            JSONArray arr = new JSONArray(sb.toString());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                names.add(o.getString("n")); urls.add(o.getString("u"));
            }
        } catch (Exception e) {
            status.setText("تعذّر تحميل قائمة المحطات المضمّنة");
        }
        // user-added stations
        String extra = prefs.getString("custom", "[]");
        try {
            JSONArray arr = new JSONArray(extra);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                names.add("★ " + o.getString("n")); urls.add(o.getString("u"));
            }
        } catch (Exception ignored) { }

        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, names) {
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(pos == current ? Color.rgb(120, 220, 170) : Color.WHITE);
                tv.setTextDirection(View.TEXT_DIRECTION_RTL);
                return tv;
            }
        };
        list.setAdapter(adapter);
    }

    private void play(int pos) {
        if (pos < 0 || pos >= urls.size()) return;
        current = pos;
        adapter.notifyDataSetChanged();
        release();
        status.setText("جارٍ الاتصال… " + stripStar(names.get(pos)));
        try {
            mp = new MediaPlayer();
            mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
            mp.setDataSource(urls.get(pos));
            mp.setOnPreparedListener(m -> { m.start(); status.setText("▶ " + stripStar(names.get(current))); });
            mp.setOnErrorListener((m, what, extra) -> {
                status.setText("تعذّر تشغيل المحطة — تحقّق من الإنترنت");
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            status.setText("رابط غير صالح");
        }
    }

    private void toggle() {
        if (mp == null) { if (!urls.isEmpty()) play(current < 0 ? 0 : current); return; }
        try {
            if (mp.isPlaying()) { mp.pause(); status.setText("⏸ متوقّف مؤقتًا"); }
            else { mp.start(); status.setText("▶ " + stripStar(names.get(current))); }
        } catch (IllegalStateException ignored) { }
    }

    private void addDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = dp(16); box.setPadding(p, p, p, p);
        EditText nm = new EditText(this); nm.setHint("اسم المحطة");
        EditText url = new EditText(this); url.setHint("رابط البثّ (http...)"); url.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(nm); box.addView(url);
        new android.app.AlertDialog.Builder(this)
                .setTitle("إضافة محطة")
                .setView(box)
                .setPositiveButton("إضافة", (d, w) -> {
                    String n = nm.getText().toString().trim(), u = url.getText().toString().trim();
                    if (n.isEmpty() || u.isEmpty()) return;
                    try {
                        JSONArray arr = new JSONArray(prefs.getString("custom", "[]"));
                        JSONObject o = new JSONObject(); o.put("n", n); o.put("u", u); arr.put(o);
                        prefs.edit().putString("custom", arr.toString()).apply();
                        loadStations();
                        Toast.makeText(this, "أُضيفت", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "تعذّرت الإضافة", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private String stripStar(String s) { return s.startsWith("★ ") ? s.substring(2) : s; }

    private void release() {
        if (mp != null) { try { mp.reset(); mp.release(); } catch (Exception ignored) { } mp = null; }
    }

    @Override protected void onStop() { super.onStop(); }
    @Override protected void onDestroy() { super.onDestroy(); release(); }

    private Button btn(String s) {
        Button b = new Button(this);
        b.setText(s); b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.rgb(28, 42, 58));
        return b;
    }

    private LinearLayout.LayoutParams eq() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.setMargins(dp(3), 0, dp(3), 0);
        return p;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
