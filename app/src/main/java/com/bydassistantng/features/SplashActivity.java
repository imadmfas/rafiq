package com.bydassistantng.features;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The launcher entry: goes straight to the home screen (after the PIN, where the owner set one). It has no screen of its own. */
public class SplashActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences shell = getSharedPreferences("shell", MODE_PRIVATE);
        String sound = shell.getString("welcome_sound", "first_of_day");
        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        if ("every_start".equals(sound) || ("first_of_day".equals(sound) && !today.equals(shell.getString("welcome_day", "")))) {
            UiSound.confirm(this);
            shell.edit().putString("welcome_day", today).apply();
        }
        Runnable go = () -> {
            startActivity(new Intent(this, com.bydassistantng.shell.ShellActivity.class));
            overridePendingTransition(0, 0);
            finish();
        };
        if (shell.getBoolean("lock_home", false)) com.bydassistantng.shell.Pin.ask(this, "أدخل الرمز السري", go, this::finish);
        else go.run();
    }
}
