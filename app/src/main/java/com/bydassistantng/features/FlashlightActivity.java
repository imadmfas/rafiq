package com.bydassistantng.features;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * الكشّاف — toggles the device camera flash as a torch (CameraManager, no camera
 * permission needed). Falls back to a bright white screen if there is no flash.
 */
public class FlashlightActivity extends Activity {

    private CameraManager cm;
    private String camId;
    private boolean on, screenMode;
    private LinearLayout root;
    private TextView bulb, hint;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        bulb = new TextView(this);
        bulb.setText("🔦"); bulb.setTextSize(120); bulb.setGravity(Gravity.CENTER);
        root.addView(bulb);

        TextView title = new TextView(this);
        title.setText("الكشّاف"); title.setTextColor(Color.WHITE); title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD); title.setGravity(Gravity.CENTER);
        root.addView(title);

        hint = new TextView(this);
        hint.setText("اضغط للتشغيل/الإطفاء");
        hint.setTextColor(Color.rgb(170,190,210)); hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, UiTheme.dp(this,12), 0, 0);
        root.addView(hint);

        setContentView(root);

        cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try {
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(flash)) { camId = id; break; }
            }
        } catch (Exception ignored) { }
        if (camId == null) { screenMode = true; hint.setText("لا يوجد فلاش — سيُستخدم ضوء الشاشة"); }

        root.setOnClickListener(v -> toggle());
    }

    private void toggle() {
        on = !on;
        if (screenMode) {
            root.setBackgroundColor(on ? Color.WHITE : Color.BLACK);
            bulb.setText(on ? "💡" : "🔦");
            try { getWindow().getAttributes().screenBrightness = on ? 1f : -1f;
                getWindow().setAttributes(getWindow().getAttributes()); } catch (Exception ignored) { }
            return;
        }
        try {
            cm.setTorchMode(camId, on);
            bulb.setText(on ? "💡" : "🔦");
            hint.setText(on ? "مُضاء — اضغط للإطفاء" : "اضغط للتشغيل");
        } catch (Exception e) { hint.setText("تعذّر تشغيل الفلاش"); }
    }

    @Override protected void onPause() {
        super.onPause();
        if (on && !screenMode && camId != null) { try { cm.setTorchMode(camId, false); } catch (Exception ignored) { } on = false; }
    }
}
