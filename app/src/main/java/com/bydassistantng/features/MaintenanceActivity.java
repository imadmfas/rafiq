package com.bydassistantng.features;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;

/**
 * مذكّر الصيانة — logs the current odometer and the last service for key items,
 * then shows how far until each is due. Everything stored locally; no car access.
 */
public class MaintenanceActivity extends Activity {

    // item key, Arabic label, default interval (km)
    private static final String[][] ITEMS = {
            {"oil", "زيت المحرك", "10000"},
            {"filter", "فلتر الهواء", "20000"},
            {"tires", "تدوير الإطارات", "10000"},
            {"brakes", "فحص الفرامل", "20000"},
            {"coolant", "سائل التبريد", "40000"},
            {"battery", "فحص البطارية", "30000"},
    };

    private SharedPreferences prefs;
    private EditText odoInput;
    private LinearLayout rows;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("maint", MODE_PRIVATE);

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("مذكّر الصيانة");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView odoLbl = new TextView(this);
        odoLbl.setText("عدّاد المسافة الحالي (كم):");
        odoLbl.setTextColor(Color.rgb(180, 200, 220));
        odoLbl.setTextSize(16);
        root.addView(odoLbl);

        odoInput = new EditText(this);
        odoInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        odoInput.setTextColor(Color.WHITE);
        odoInput.setText(String.valueOf(prefs.getInt("odo", 0)));
        root.addView(odoInput);

        Button save = new Button(this);
        save.setText("حفظ العدّاد وتحديث التنبيهات");
        save.setBackgroundColor(Color.rgb(30, 90, 70));
        save.setTextColor(Color.WHITE);
        root.addView(save);

        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        rows.setPadding(0, dp(12), 0, 0);
        root.addView(rows);

        setContentView(sv);
        save.setOnClickListener(v -> {
            try { prefs.edit().putInt("odo", Integer.parseInt(odoInput.getText().toString().trim())).apply(); }
            catch (NumberFormatException ignored) { }
            render();
        });
        render();
    }

    private void render() {
        rows.removeAllViews();
        int odo = prefs.getInt("odo", 0);
        for (String[] it : ITEMS) {
            final String key = it[0];
            String label = it[1];
            int interval = Integer.parseInt(it[2]);
            int last = prefs.getInt("last_" + key, -1);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            card.setBackgroundColor(Color.rgb(22, 32, 46));
            int m = dp(10);
            card.setPadding(m, m, m, m);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
            clp.setMargins(0, 0, 0, dp(8));
            card.setLayoutParams(clp);

            TextView name = new TextView(this);
            name.setText(label + "  (كل " + interval + " كم)");
            name.setTextColor(Color.WHITE);
            name.setTextSize(18);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(name);

            TextView status = new TextView(this);
            status.setTextSize(15);
            if (last < 0) {
                status.setText("لم يُسجَّل بعد — اضغط «أنجزت الآن»");
                status.setTextColor(Color.rgb(170, 190, 210));
            } else {
                int due = last + interval;
                int remain = due - odo;
                if (remain <= 0) {
                    status.setText("تجاوز الموعد بمقدار " + (-remain) + " كم — يُنصح بالصيانة الآن");
                    status.setTextColor(Color.rgb(235, 120, 90));
                } else if (remain <= interval * 0.1) {
                    status.setText("يقترب الموعد: متبقٍّ " + remain + " كم");
                    status.setTextColor(Color.rgb(235, 200, 90));
                } else {
                    status.setText("متبقٍّ " + remain + " كم (آخر صيانة عند " + last + " كم)");
                    status.setTextColor(Color.rgb(120, 220, 170));
                }
            }
            card.addView(status);

            Button done = new Button(this);
            done.setText("أنجزت الآن");
            done.setOnClickListener(v -> {
                prefs.edit().putInt("last_" + key, prefs.getInt("odo", 0))
                        .putLong("date_" + key, Calendar.getInstance().getTimeInMillis()).apply();
                render();
            });
            card.addView(done);
            rows.addView(card);
        }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
