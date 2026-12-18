package com.bydassistantng.features;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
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

import java.util.ArrayList;
import java.util.List;

/** المفكّرة — a simple local notepad; notes are kept on the device. */
public class NotesActivity extends Activity {

    private SharedPreferences prefs;
    private final List<String> notes = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private EditText field;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("notes", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(12);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("المفكّرة");
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        field = new EditText(this);
        field.setHint("اكتب ملاحظة…");
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(Color.rgb(120, 140, 160));
        root.addView(field);

        Button add = new Button(this);
        add.setText("إضافة");
        add.setBackgroundColor(Color.rgb(30, 90, 70));
        add.setTextColor(Color.WHITE);
        root.addView(add);

        ListView list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        load();
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, notes) {
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(Color.WHITE);
                tv.setTextDirection(View.TEXT_DIRECTION_RTL);
                return tv;
            }
        };
        list.setAdapter(adapter);

        add.setOnClickListener(v -> {
            String t = field.getText().toString().trim();
            if (t.isEmpty()) return;
            notes.add(0, t); field.setText(""); save(); adapter.notifyDataSetChanged();
        });
        list.setOnItemClickListener((p, v, pos, id) ->
                new android.app.AlertDialog.Builder(this)
                        .setMessage(notes.get(pos))
                        .setPositiveButton("حذف", (d, w) -> { notes.remove(pos); save(); adapter.notifyDataSetChanged(); })
                        .setNegativeButton("إغلاق", null).show());
    }

    private void load() {
        notes.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString("items", "[]"));
            for (int i = 0; i < arr.length(); i++) notes.add(arr.getString(i));
        } catch (Exception ignored) { }
    }

    private void save() {
        JSONArray arr = new JSONArray();
        for (String n : notes) arr.put(n);
        prefs.edit().putString("items", arr.toString()).apply();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
