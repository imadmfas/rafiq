package com.bydassistantng.features;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * مركز التحكّم بالمكيف — a step-by-step setup (like SmartBYD's permissions screen)
 * that grants the overlay permission, enables the climate accessibility service,
 * shows the floating buttons, and captures the car's climate UI to map controls.
 */
public class CarControlSetupActivity extends Activity {

    @Override protected void onCreate(Bundle b) { super.onCreate(b); }
    @Override protected void onResume() { super.onResume(); render(); }

    private void render() {
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("مركز التحكّم بالمكيف");
        title.setTextColor(Color.WHITE); title.setTextSize(24); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView intro = new TextView(this);
        intro.setText("للتحكّم بالمكيف على DiLink 2 يعمل التطبيق مثل سمارت بي واي دي: عبر الضغط الآلي على شاشة المناخ الأصلية. فعّل الأذونات بنفسك خطوة خطوة.");
        intro.setTextColor(Color.rgb(180,200,220)); intro.setTextSize(14);
        intro.setPadding(0, UiTheme.dp(this,6), 0, UiTheme.dp(this,14));
        root.addView(intro);

        boolean overlay = Settings.canDrawOverlays(this);
        boolean access = isAccessibilityOn();

        step(root, "١) العرض فوق التطبيقات", "للأزرار العائمة فوق أي شاشة.", overlay,
                "منح الإذن", v -> {
                    try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                    catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
                });

        step(root, "٢) خدمة التحكّم بالمكيف (Accessibility)", "فعّل «بي واي دي الموصل بلس» من قائمة إمكانية الوصول.", access,
                "فتح الإعدادات", v -> {
                    try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                    catch (Exception e) { Toast.makeText(this, "افتح: الإعدادات ← إمكانية الوصول", Toast.LENGTH_LONG).show(); }
                });

        step(root, "٣) إظهار الأزرار العائمة", "تظهر فوق أي شاشة، واسحبها إلى المكان المناسب.", false,
                "تشغيل الأزرار", v -> {
                    if (!Settings.canDrawOverlays(this)) { Toast.makeText(this, "امنح «العرض فوق التطبيقات» أولًا", Toast.LENGTH_LONG).show(); return; }
                    startService(new Intent(this, OverlayService.class));
                    Toast.makeText(this, "ظهرت الأزرار العائمة", Toast.LENGTH_SHORT).show();
                });

        step(root, "٤) التقاط واجهة المكيف", "افتح شاشة المكيف في السيارة ثم اضغط «التقاط» من الأزرار العائمة؛ يُحفظ ملف بالمعرّفات نربط به الأزرار.", false,
                "إيقاف الأزرار", v -> stopService(new Intent(this, OverlayService.class)));

        step(root, "٥) إرسال ملف الالتقاط", "اعرض آخر ملف التقاط وأرسله (واتساب/بريد) لأربط به أزرار المكيف.", false,
                "عرض ومشاركة آخر التقاط", v -> shareLatestCapture());

        TextView note = new TextView(this);
        note.setText("ملاحظة: على DiLink 3 و5 حيث يمنح النظام الصلاحيات مباشرةً، يعمل التحكّم أيضًا عبر «أدوات السيارة» دون هذا المسار.");
        note.setTextColor(Color.rgb(150,170,190)); note.setTextSize(13);
        note.setPadding(0, UiTheme.dp(this,14), 0, 0);
        root.addView(note);

        setContentView(sv);
    }

    private void step(LinearLayout root, String titleTxt, String desc, boolean done, String btnTxt, View.OnClickListener l) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setBackground(UiTheme.tileBg(this, 0xFF2E3A4A));
        int m = UiTheme.dp(this, 14); card.setPadding(m, m, m, m);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(0, 0, 0, UiTheme.dp(this,10)); card.setLayoutParams(clp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(titleTxt); t.setTextColor(Color.WHITE); t.setTextSize(18); t.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (done) { TextView chk = new TextView(this); chk.setText("✓"); chk.setTextColor(Color.rgb(90,220,150)); chk.setTextSize(22); row.addView(chk); }
        card.addView(row);

        TextView d = new TextView(this);
        d.setText(desc); d.setTextColor(Color.rgb(180,200,220)); d.setTextSize(14);
        d.setPadding(0, UiTheme.dp(this,4), 0, UiTheme.dp(this,8));
        card.addView(d);

        Button b = new Button(this);
        b.setText(btnTxt); b.setTextColor(Color.WHITE); b.setBackgroundColor(Color.rgb(30, 90, 70));
        b.setOnClickListener(l);
        card.addView(b);
        root.addView(card);
    }

    private void shareLatestCapture() {
        java.io.File dir = getExternalFilesDir("capture");
        java.io.File newest = null;
        if (dir != null && dir.exists()) {
            java.io.File[] fs = dir.listFiles((d, n) -> n.startsWith("climate_") && n.endsWith(".txt"));
            if (fs != null) for (java.io.File f : fs) if (newest == null || f.lastModified() > newest.lastModified()) newest = f;
        }
        if (newest == null) {
            Toast.makeText(this, "لا يوجد ملف التقاط بعد — نفّذ الخطوة ٤ أولًا على شاشة المكيف", Toast.LENGTH_LONG).show();
            return;
        }
        final java.io.File captureFile = newest;
        StringBuilder sb = new StringBuilder();
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(captureFile))) {
            String line; while ((line = br.readLine()) != null) sb.append(line).append("\n");
        } catch (Exception e) { Toast.makeText(this, "تعذّرت قراءة الملف", Toast.LENGTH_SHORT).show(); return; }
        final String text = sb.toString();

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(text); tv.setTextIsSelectable(true); tv.setTextColor(Color.WHITE); tv.setTextSize(12);
        int m = UiTheme.dp(this, 14); tv.setPadding(m, m, m, m);
        sc.addView(tv);
        new android.app.AlertDialog.Builder(this)
                .setTitle("آخر التقاط (" + captureFile.getName() + ")")
                .setView(sc)
                .setPositiveButton("مشاركة", (d, w) -> {
                    Intent s = new Intent(Intent.ACTION_SEND);
                    s.setType("text/plain");
                    s.putExtra(Intent.EXTRA_SUBJECT, "التقاط واجهة المكيف - " + captureFile.getName());
                    s.putExtra(Intent.EXTRA_TEXT, text);
                    startActivity(Intent.createChooser(s, "إرسال الالتقاط"));
                })
                .setNegativeButton("إغلاق", null).show();
    }

    private boolean isAccessibilityOn() {
        String flat = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(flat)) return false;
        String me = getPackageName() + "/" + ClimateAccessibilityService.class.getName();
        return flat.contains(me) || flat.contains(getPackageName() + "/.features.ClimateAccessibilityService");
    }
}
