package com.bydassistantng.features;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * الملاحة — quick navigation: search a destination or open saved home/work,
 * handed to the head unit's maps app (BYD nav, Google Maps, or any geo handler).
 */
public class NavActivity extends Activity {

    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("nav", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("الملاحة");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        EditText dest = new EditText(this);
        dest.setHint("الوجهة (مثال: جامع الموصل الكبير)");
        dest.setTextColor(Color.WHITE); dest.setHintTextColor(Color.rgb(120,140,160));
        dest.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        root.addView(dest);

        Button search = big("بحث وملاحة");
        root.addView(search);

        Button maps = big("فتح الخرائط");
        root.addView(maps);

        LinearLayout saved = new LinearLayout(this);
        saved.setOrientation(LinearLayout.HORIZONTAL);
        saved.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(saved);
        Button home = big("🏠 المنزل");
        Button work = big("💼 العمل");
        saved.addView(home, new LinearLayout.LayoutParams(0, -2, 1f));
        saved.addView(work, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout setRow = new LinearLayout(this);
        setRow.setOrientation(LinearLayout.HORIZONTAL);
        setRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(setRow);
        Button setHome = small("تعيين المنزل");
        Button setWork = small("تعيين العمل");
        setRow.addView(setHome, new LinearLayout.LayoutParams(0, -2, 1f));
        setRow.addView(setWork, new LinearLayout.LayoutParams(0, -2, 1f));

        setContentView(root);

        search.setOnClickListener(v -> navTo(dest.getText().toString()));
        dest.setOnEditorActionListener((v, a, e) -> { navTo(dest.getText().toString()); return true; });
        maps.setOnClickListener(v -> open(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))));
        home.setOnClickListener(v -> navTo(prefs.getString("home", "")));
        work.setOnClickListener(v -> navTo(prefs.getString("work", "")));
        setHome.setOnClickListener(v -> { prefs.edit().putString("home", dest.getText().toString().trim()).apply(); Toast.makeText(this, "حُفظ المنزل", Toast.LENGTH_SHORT).show(); });
        setWork.setOnClickListener(v -> { prefs.edit().putString("work", dest.getText().toString().trim()).apply(); Toast.makeText(this, "حُفظ العمل", Toast.LENGTH_SHORT).show(); });
    }

    private void navTo(String q) {
        q = q.trim();
        if (q.isEmpty()) { Toast.makeText(this, "أدخل وجهة", Toast.LENGTH_SHORT).show(); return; }
        // navigation intent first, then a plain map query as fallback
        Intent nav = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(q)));
        if (nav.resolveActivity(getPackageManager()) != null) { startActivity(nav); return; }
        open(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q))));
    }

    private void open(Intent i) {
        if (i.resolveActivity(getPackageManager()) != null) startActivity(i);
        else Toast.makeText(this, "لا يوجد تطبيق خرائط على الجهاز", Toast.LENGTH_LONG).show();
    }

    private Button big(String s) {
        Button b = new Button(this); b.setText(s); b.setTextSize(18);
        b.setBackgroundColor(Color.rgb(30, 90, 70)); b.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, UiTheme.dp(this, 8), 0, 0); b.setLayoutParams(lp);
        return b;
    }
    private Button small(String s) {
        Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.rgb(28, 42, 58)); return b;
    }
}
