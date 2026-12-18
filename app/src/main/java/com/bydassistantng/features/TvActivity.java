package com.bydassistantng.features;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * التلفاز والبثّ — a grid of TV/video links that open in the in-app browser.
 * Seeded with popular public web-video destinations; the user can add links.
 */
public class TvActivity extends Activity {

    private final String[][] seed = {
            {"يوتيوب", "https://m.youtube.com"},
            {"أخبار مباشرة", "https://www.youtube.com/results?search_query=أخبار+بث+مباشر"},
            {"قرآن مباشر", "https://www.youtube.com/results?search_query=قناة+القرآن+الكريم+بث+مباشر"},
            {"مباريات اليوم", "https://www.google.com/search?q=مباريات+اليوم+مباشر"},
            {"الطقس", "https://www.google.com/search?q=الطقس"},
            {"خرائط", "https://maps.google.com"},
    };

    private SharedPreferences prefs;
    private GridLayout grid;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("tv", MODE_PRIVATE);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("التلفاز والبثّ");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        Button add = new Button(this);
        add.setText("➕ إضافة رابط");
        add.setBackgroundColor(Color.rgb(30, 90, 70)); add.setTextColor(Color.WHITE);
        root.addView(add);

        grid = new GridLayout(this);
        grid.setColumnCount(getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(grid);
        setContentView(sv);

        add.setOnClickListener(v -> addDialog());
        render();
    }

    private void render() {
        grid.removeAllViews();
        int cols = grid.getColumnCount();
        int gw = (getResources().getDisplayMetrics().widthPixels - UiTheme.dp(this, 14) * 2 - UiTheme.dp(this, 10) * cols) / cols;

        for (String[] s : seed) addTile(s[0], s[1], gw);
        try {
            JSONArray arr = new JSONArray(prefs.getString("custom", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                addTile("★ " + o.getString("n"), o.getString("u"), gw);
            }
        } catch (Exception ignored) { }
    }

    private void addTile(String name, String url, int gw) {
        TextView tile = new TextView(this);
        tile.setText(name);
        tile.setTextColor(Color.WHITE); tile.setTextSize(16); tile.setTypeface(Typeface.DEFAULT_BOLD);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(UiTheme.tileBg(this, 0xFF2E3A5A));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = gw; lp.height = UiTheme.dp(this, 84);
        lp.setMargins(UiTheme.dp(this, 5), UiTheme.dp(this, 5), UiTheme.dp(this, 5), UiTheme.dp(this, 5));
        tile.setLayoutParams(lp);
        tile.setOnClickListener(v -> {
            UiSound.click(this);
            startActivity(new Intent(this, WebBrowserActivity.class).putExtra("url", url));
        });
        grid.addView(tile);
    }

    private void addDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int p = UiTheme.dp(this, 16); box.setPadding(p, p, p, p);
        EditText nm = new EditText(this); nm.setHint("الاسم");
        EditText url = new EditText(this); url.setHint("الرابط (http...)"); url.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(nm); box.addView(url);
        new android.app.AlertDialog.Builder(this)
                .setTitle("إضافة رابط")
                .setView(box)
                .setPositiveButton("إضافة", (d, w) -> {
                    String n = nm.getText().toString().trim(), u = url.getText().toString().trim();
                    if (n.isEmpty() || u.isEmpty()) return;
                    try {
                        JSONArray arr = new JSONArray(prefs.getString("custom", "[]"));
                        JSONObject o = new JSONObject(); o.put("n", n); o.put("u", u); arr.put(o);
                        prefs.edit().putString("custom", arr.toString()).apply();
                        render();
                    } catch (Exception e) { Toast.makeText(this, "تعذّرت الإضافة", Toast.LENGTH_SHORT).show(); }
                })
                .setNegativeButton("إلغاء", null).show();
    }
}
