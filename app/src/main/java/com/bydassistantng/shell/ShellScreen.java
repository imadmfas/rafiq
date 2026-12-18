package com.bydassistantng.shell;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Base for the shell's own full-screen pages: a title bar with a back arrow over a scrolling body. */
public abstract class ShellScreen extends Activity {

    protected LinearLayout body;

    protected abstract String title();

    protected abstract void fill(LinearLayout body);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyPalette(this);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout bar = Ui.row(this);
        int p = Ui.dp(this, 14);
        bar.setPadding(p, p, p, p);
        TextView t = Ui.text(this, title(), 20, Ui.TEXT, true);
        bar.addView(t, Ui.weight(1));
        TextView back = Ui.text(this, "→", 22, Ui.ACCENT, true);
        back.setGravity(Gravity.CENTER);
        back.setPadding(p, 0, p, 0);
        back.setOnClickListener(v -> onBackPressed());
        bar.addView(back, 0);
        root.addView(bar);

        ScrollView sv = new ScrollView(this);
        body = Ui.col(this);
        body.setPadding(Ui.dp(this, 40), 0, Ui.dp(this, 40), p);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        fill(body);
    }

    protected void refill() {
        body.removeAllViews();
        fill(body);
    }

    protected View gap(int dp) {
        View v = new View(this);
        v.setLayoutParams(Ui.lp(-1, Ui.dp(this, dp)));
        return v;
    }
}
