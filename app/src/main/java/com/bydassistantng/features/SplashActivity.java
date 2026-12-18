package com.bydassistantng.features;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

/**
 * شاشة البدء — the single launcher entry: shows the brand logo on a themed
 * background, plays the startup chime, then opens the features hub (launcher).
 */
public class SplashActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackground(UiTheme.windowBg(this));

        ImageView logo = new ImageView(this);
        int id = getResources().getIdentifier("brand_logo", "drawable", getPackageName());
        if (id != 0) logo.setImageResource(id);
        logo.setAdjustViewBounds(true);
        int pad = UiTheme.dp(this, 24);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(pad, 0, pad, 0);
        root.addView(logo, lp);
        setContentView(root);

        android.content.SharedPreferences shell = getSharedPreferences("shell", MODE_PRIVATE);
        String sound = shell.getString("welcome_sound", "first_of_day");
        String today = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date());
        if ("every_start".equals(sound) || ("first_of_day".equals(sound) && !today.equals(shell.getString("welcome_day", "")))) {
            UiSound.confirm(this);
            shell.edit().putString("welcome_day", today).apply();
        }
        boolean screen = shell.getBoolean("welcome_screen", true);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            Runnable go = () -> {
                startActivity(new Intent(this, com.bydassistantng.shell.ShellActivity.class));
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            };
            if (shell.getBoolean("lock_home", false)) com.bydassistantng.shell.Pin.ask(this, "أدخل الرمز السري", go, this::finish);
            else go.run();
        }, screen ? 1400 : 10);
    }
}
