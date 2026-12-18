package com.bydassistantng.shell;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bydassistantng.features.DialectGameActivity;
import com.bydassistantng.features.LightShowActivity;
import com.bydassistantng.features.MusicPlayerActivity;
import com.bydassistantng.features.RoadRushActivity;

/**
 * قفل الأطفال — pins the screen to a kids' page (music, games, light show) so a child cannot open
 * anything else; leaving it asks for the PIN. Uses Android's screen pinning, which the system confirms once.
 */
public class ChildLockActivity extends ShellScreen {

    @Override protected String title() { return "قفل الأطفال"; }

    private boolean pinned() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) return am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE;
        return am.isInLockTaskMode();
    }

    @Override
    protected void fill(LinearLayout body) {
        boolean on = pinned();
        body.addView(Ui.text(this, on
                ? "قفل الأطفال يعمل: لا يمكن الخروج من هذه الصفحة إلا بالرمز السري."
                : "عند التشغيل تُثبَّت الشاشة على صفحة الأطفال، ولا يمكن فتح غيرها حتى يُدخَل الرمز السري.", 14, Ui.MUTED, false));
        body.addView(gap(12));

        if (!Pin.isSet(this)) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.navRow(this, "🔑", "اختر رمزًا سريًّا أولًا", "4 أرقام لفتح القفل", () -> Pin.change(this, this::refill)));
            Ui.addCard(body, c);
            return;
        }

        TextView btn = Ui.pill(this, on ? "إيقاف قفل الأطفال" : "تشغيل قفل الأطفال", on ? Ui.RED : Ui.ACCENT, () -> {
            if (pinned()) Pin.ask(this, "أدخل الرمز لإيقاف القفل", () -> { try { stopLockTask(); } catch (Exception ignored) { } refill(); }, null);
            else { try { startLockTask(); } catch (Exception ignored) { } body.postDelayed(this::refill, 800); }
        });
        btn.setTextSize(17);
        LinearLayout.LayoutParams bl = Ui.lp(-1, Ui.dp(this, 56));
        body.addView(btn, bl);
        body.addView(gap(16));

        body.addView(Ui.section(this, "صفحة الأطفال"));
        GridLayout g = new GridLayout(this);
        g.setColumnCount(4);
        Object[][] kids = {
                {"🎵", "الموسيقى", MusicPlayerActivity.class},
                {"🎮", "لعبة السباق", RoadRushActivity.class},
                {"✨", "عرض الإضاءة", LightShowActivity.class},
                {"🗣️", "تحدّي اللهجات", DialectGameActivity.class},
        };
        int w = (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 100)) / 4;
        for (Object[] k : kids) {
            TextView t = Ui.text(this, k[0] + "\n" + k[1], 16, Color.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.round(this, Ui.CARD2, 16));
            Class<?> cls = (Class<?>) k[2];
            t.setOnClickListener(v -> startActivity(new Intent(this, cls)));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w;
            lp.height = Ui.dp(this, 110);
            lp.setMargins(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
            g.addView(t, lp);
        }
        body.addView(g);
    }

    @Override
    public void onBackPressed() {
        if (pinned()) Pin.ask(this, "أدخل الرمز للخروج", () -> { try { stopLockTask(); } catch (Exception ignored) { } finish(); }, null);
        else super.onBackPressed();
    }
}
