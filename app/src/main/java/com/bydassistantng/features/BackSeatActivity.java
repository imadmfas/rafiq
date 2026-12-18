package com.bydassistantng.features;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * تذكير المقعد الخلفي — a safety reminder to check the back seat (child, bag)
 * when you park. Choose a delay; the app raises a notification and an on-screen
 * alert after it. Self-contained; no car access.
 */
public class BackSeatActivity extends Activity {

    private static final String CH = "backseat";
    private TextView status;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pending;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("تذكير المقعد الخلفي");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("لا تنسَ طفلك أو أغراضك في المقعد الخلفي.\nاختر مدة التذكير:");
        hint.setTextColor(Color.rgb(180,200,220)); hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, UiTheme.dp(this,12), 0, UiTheme.dp(this,12));
        root.addView(hint);

        int[] mins = {1, 3, 5, 10, 15};
        for (int m : mins) {
            final int mm = m;
            Button b2 = new Button(this);
            b2.setText("تذكير بعد " + m + " دقيقة");
            b2.setTextSize(18); b2.setBackgroundColor(Color.rgb(30, 90, 70)); b2.setTextColor(Color.WHITE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, UiTheme.dp(this,6), 0, 0); b2.setLayoutParams(lp);
            b2.setOnClickListener(v -> schedule(mm));
            root.addView(b2);
        }

        Button cancel = new Button(this);
        cancel.setText("إلغاء التذكير");
        cancel.setBackgroundColor(Color.rgb(70, 40, 40)); cancel.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(0, UiTheme.dp(this,12), 0, 0); cancel.setLayoutParams(clp);
        root.addView(cancel);

        status = new TextView(this);
        status.setTextColor(Color.rgb(120, 220, 170)); status.setGravity(Gravity.CENTER);
        status.setPadding(0, UiTheme.dp(this,16), 0, 0);
        root.addView(status);

        setContentView(root);
        ensureChannel();
        cancel.setOnClickListener(v -> {
            if (pending != null) handler.removeCallbacks(pending);
            status.setText("أُلغي التذكير");
        });
    }

    private void schedule(int minutes) {
        if (pending != null) handler.removeCallbacks(pending);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 11);
        }
        pending = () -> {
            notifyNow();
            UiSound.confirm(this);
            status.setText("⚠ تذكير: تفقّد المقعد الخلفي الآن");
        };
        handler.postDelayed(pending, minutes * 60_000L);
        status.setText("سيصلك تذكير بعد " + minutes + " دقيقة");
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CH, "تذكير المقعد الخلفي", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
    }

    private void notifyNow() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, BackSeatActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        android.app.Notification n = new android.app.Notification.Builder(this, CH)
                .setContentTitle("تفقّد المقعد الخلفي")
                .setContentText("تأكّد من عدم ترك طفل أو أغراض في المقعد الخلفي")
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentIntent(pi).setAutoCancel(true).build();
        nm.notify(42, n);
    }

    @Override protected void onDestroy() { super.onDestroy(); if (pending != null) handler.removeCallbacks(pending); }
}
