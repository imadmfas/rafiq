package com.bydassistantng.features;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

/**
 * الأزرار العائمة — a draggable floating panel shown over any screen. Buttons
 * capture the current climate UI and tap mapped controls through the accessibility
 * service. The AC labels are stored in prefs and set after capturing the car's UI.
 */
public class OverlayService extends Service {

    private WindowManager wm;
    private View panel;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundSafe();
        if (panel == null) showPanel();
        return START_STICKY;
    }

    private void startForegroundSafe() {
        String ch = "overlay";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(ch, "الأزرار العائمة", NotificationManager.IMPORTANCE_MIN));
        }
        Notification n = new Notification.Builder(this, ch)
                .setContentTitle("أزرار التحكّم العائمة تعمل")
                .setSmallIcon(android.R.drawable.ic_menu_manage).build();
        try { startForeground(51, n); } catch (Exception ignored) { }
    }

    private void showPanel() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        SharedPreferences prefs = getSharedPreferences("climate", MODE_PRIVATE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xDD16202E);
        int pad = dp(6); box.setPadding(pad, pad, pad, pad);

        box.addView(btn("التقاط واجهة المكيف", 0xFF1E5A46, v -> capture()));
        box.addView(btn("المكيف ▲", 0xFF2E4A5A, v -> tap(prefs.getString("ac_up", "رفع"))));
        box.addView(btn("المكيف ▼", 0xFF2E4A5A, v -> tap(prefs.getString("ac_down", "خفض"))));
        box.addView(btn("✖ إغلاق", 0xFF5A2E2E, v -> stopSelf()));

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(16); lp.y = dp(120);
        makeDraggable(box, lp);
        panel = box;
        try { wm.addView(box, lp); } catch (Exception e) { Toast.makeText(this, "تعذّر عرض الأزرار", Toast.LENGTH_LONG).show(); stopSelf(); }
    }

    private void capture() {
        ClimateAccessibilityService s = ClimateAccessibilityService.instance;
        if (s == null) { Toast.makeText(this, "فعّل خدمة الوصول أولًا", Toast.LENGTH_LONG).show(); return; }
        String path = s.captureTree();
        Toast.makeText(this, path != null ? "حُفظ الالتقاط: " + path : "افتح شاشة المكيف ثم أعد المحاولة", Toast.LENGTH_LONG).show();
    }

    private void tap(String label) {
        ClimateAccessibilityService s = ClimateAccessibilityService.instance;
        if (s == null) { Toast.makeText(this, "فعّل خدمة الوصول أولًا", Toast.LENGTH_LONG).show(); return; }
        boolean ok = s.tapByText(label);
        if (!ok) Toast.makeText(this, "لم يُعثر على زرّ «" + label + "» — التقط الواجهة واضبط التسمية", Toast.LENGTH_LONG).show();
    }

    private Button btn(String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text); b.setTextColor(Color.WHITE); b.setAllCaps(false);
        b.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(3), 0, dp(3)); b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    private void makeDraggable(View v, WindowManager.LayoutParams lp) {
        v.setOnTouchListener(new View.OnTouchListener() {
            int ix, iy; float tx, ty;
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN: ix = lp.x; iy = lp.y; tx = e.getRawX(); ty = e.getRawY(); return false;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = ix + (int) (e.getRawX() - tx); lp.y = iy + (int) (e.getRawY() - ty);
                        try { wm.updateViewLayout(v, lp); } catch (Exception ignored) { } return false;
                }
                return false;
            }
        });
    }

    @Override public void onDestroy() {
        super.onDestroy();
        if (panel != null && wm != null) { try { wm.removeView(panel); } catch (Exception ignored) { } panel = null; }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
