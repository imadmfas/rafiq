package com.bydassistantng.cartools;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * A friend-friendly checklist that a remote tester can walk top to bottom: it
 * shows, live, which switch is still off and gives one button each to open the
 * exact system page. Everything it reports is read-only.
 */
public class SetupActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView list;
    private volatile boolean running = true;
    private volatile String adbLine = "جارٍ فحص منفذ ADB…";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 22, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("تهيئة التحكم بالسيارة");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("اتبع القائمة من الأعلى. المطلوب أن تصير كل العلامات ✓. الأزرار تحتها تفتح صفحات النظام مباشرة.");
        hint.setTextSize(15);
        hint.setTextColor(Color.rgb(200, 210, 215));
        root.addView(hint);

        ScrollView sv = new ScrollView(this);
        list = new TextView(this);
        list.setTextSize(17);
        list.setTextColor(Color.rgb(220, 230, 235));
        list.setLineSpacing(dp(6), 1f);
        list.setPadding(0, dp(10), 0, dp(10));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        root.addView(open("فتح خيارات المطوّر", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        root.addView(open("فتح معلومات الجهاز (للنقر على رقم الإصدار ٧ مرات)", Settings.ACTION_DEVICE_INFO_SETTINGS));
        root.addView(open("فتح إعدادات النظام", Settings.ACTION_SETTINGS));

        Button grant = button("طلب الإذن ومنح صلاحيات السيارة");
        grant.setOnClickListener(v -> startActivity(new Intent(this, GrantActivity.class)));
        root.addView(grant);

        setContentView(root);
        new Thread(this::adbWatch, "setup-adb").start();
        refresh();
    }

    @Override
    protected void onDestroy() {
        running = false;
        super.onDestroy();
    }

    /** Polls the ADB endpoints in the background so the UI thread never blocks. */
    private void adbWatch() {
        while (running) {
            StringBuilder sb = new StringBuilder();
            List<Diag.Endpoint> eps = Diag.scan(sb);
            Diag.Endpoint adb = Diag.firstAdb(eps);
            if (adb != null) {
                adbLine = "✓  ADB يستمع ومتاح على " + adb.host + ":" + adb.port;
            } else if (!eps.isEmpty()) {
                adbLine = "…  منفذ مفتوح لكنه لا يجيب كـ ADB — " + eps.get(0);
            } else {
                int port = Diag.propInt("service.adb.tcp.port");
                adbLine = "✗  لا يوجد منفذ ADB يستمع" + (port > 0 ? " (المنفذ المعلن " + port + ")" : " (المنفذ غير معلن)");
            }
            ui.post(this::refresh);
            try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
        }
    }

    private void refresh() {
        Context c = getApplicationContext();
        boolean dev = Diag.devOptionsOn(c);
        boolean usb = Diag.usbDebugOn(c);
        int granted = Diag.grantedByd(c);
        StringBuilder s = new StringBuilder();
        s.append(mark(dev)).append("  خيارات المطوّر مفعّلة\n\n");
        s.append(mark(usb)).append("  تصحيح USB مفعّل\n\n");
        s.append(adbLine).append("\n\n");
        s.append(mark(granted > 6)).append("  صلاحيات السيارة ممنوحة (الممنوح الآن: ").append(granted).append(")\n\n");
        if (granted > 6) {
            s.append("التحكم جاهز. ارجع وجرّب المكيف في مستكشف الأوامر.\n");
        } else {
            s.append("حين تصير أول ثلاث علامات ✓، اضغط «طلب الإذن ومنح صلاحيات السيارة».\n");
        }
        list.setText(s.toString());
    }

    private String mark(boolean ok) {
        return ok ? "✓" : "✗";
    }

    private Button open(String label, final String action) {
        Button b = button(label);
        b.setOnClickListener(v -> {
            try {
                startActivity(new Intent(action));
            } catch (Throwable t) {
                try {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                } catch (Throwable ignored) { }
            }
        });
        return b;
    }

    private Button button(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setTextSize(17);
        b.setAllCaps(false);
        b.setMinHeight(dp(56));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
