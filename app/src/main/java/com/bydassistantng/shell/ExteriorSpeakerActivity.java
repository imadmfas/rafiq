package com.bydassistantng.shell;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** مكبّر الصوت الخارجي — talk to people outside the car through its exterior speaker. */
public class ExteriorSpeakerActivity extends ShellScreen {

    private TextView big, state;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override protected String title() { return "مكبّر الصوت الخارجي"; }

    @Override
    protected void fill(LinearLayout body) {
        ShellBridge.broadcastPrepare(this);
        body.addView(Ui.text(this, "اضغط الزر وتكلّم: يخرج صوتك من سماعة السيارة الخارجية. اضغط مرة أخرى للإيقاف.", 14, Ui.MUTED, false));
        body.addView(gap(16));

        big = Ui.text(this, "🎤\nاضغط للتحدث", 22, Color.WHITE, true);
        big.setGravity(Gravity.CENTER);
        big.setBackground(Ui.round(this, Ui.ACCENT, 90));
        LinearLayout.LayoutParams l = Ui.lp(Ui.dp(this, 180), Ui.dp(this, 180));
        l.gravity = Gravity.CENTER_HORIZONTAL;
        body.addView(big, l);
        big.setOnClickListener(v -> toggle());

        state = Ui.text(this, "", 14, Ui.MUTED, true);
        state.setGravity(Gravity.CENTER);
        state.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        body.addView(state);

        LinearLayout card = Ui.card(this);
        card.addView(Ui.block(this, "🔊", "مستوى الصوت في الخارج", "يُطبّق فورًا أثناء البث وفي المرات القادمة",
                Ui.segmented(this, "outside_loud", "medium", new String[]{"low", "medium", "high"},
                        new String[]{"منخفض", "متوسط", "عالٍ"},
                        () -> ShellBridge.broadcastLoudness(this, Ui.prefs(this).getString("outside_loud", "medium")))));
        Ui.addCard(body, card);
        body.addView(Ui.text(this, "يتطلب تفعيل «مكبّر الصوت الخارجي» من إعدادات المساعد المتقدمة، ووصول التطبيق إلى بيانات السيارة.", 12, Ui.MUTED, false));
        paint();
    }

    private void toggle() {
        if (ShellBridge.broadcastActive(this)) {
            ShellBridge.broadcastStop(this);
        } else {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 5);
                return;
            }
            ShellBridge.broadcastLoudness(this, Ui.prefs(this).getString("outside_loud", "medium"));
            String why = ShellBridge.broadcastStart(this);
            if (why != null) state.setText(why);
        }
        h.postDelayed(this::paint, 400);
    }

    private void paint() {
        boolean on = ShellBridge.broadcastActive(this);
        big.setText(on ? "⏹\nإيقاف" : "🎤\nاضغط للتحدث");
        big.setBackground(Ui.round(this, on ? Ui.RED : Ui.ACCENT, 90));
        if (on) state.setText("صوتك يخرج الآن من السماعة الخارجية");
        if (on) h.postDelayed(this::paint, 1000);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        h.removeCallbacksAndMessages(null);
        ShellBridge.broadcastStop(this);
    }
}
