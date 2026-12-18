package com.bydassistantng.shell;

import android.content.Intent;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** مشاركة التطبيق — a QR code and a share button so friends can install the app. */
public class ShareAppActivity extends ShellScreen {

    static final String LINK = "https://github.com/imadmfas/rafiq/releases";

    @Override protected String title() { return "مشاركة التطبيق"; }

    @Override
    protected void fill(LinearLayout body) {
        body.addView(Ui.text(this, "امسح الرمز بكاميرا الهاتف لفتح صفحة تنزيل «بي واي دي الموصل بلس».", 14, Ui.MUTED, false));
        Bitmap qr = Qr.make(LINK, 600);
        if (qr != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(qr);
            iv.setBackground(Ui.round(this, 0xFFFFFFFF, 12));
            int p = Ui.dp(this, 10);
            iv.setPadding(p, p, p, p);
            LinearLayout.LayoutParams l = Ui.lp(Ui.dp(this, 240), Ui.dp(this, 240));
            l.gravity = Gravity.CENTER_HORIZONTAL;
            l.topMargin = Ui.dp(this, 16);
            l.bottomMargin = Ui.dp(this, 16);
            body.addView(iv, l);
        }
        LinearLayout card = Ui.card(this);
        card.addView(Ui.navRow(this, "🔗", "مشاركة الرابط", LINK, () -> {
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "تطبيق بي واي دي الموصل بلس لشاشات BYD: " + LINK);
            startActivity(Intent.createChooser(s, "مشاركة"));
        }));
        Ui.addCard(body, card);
    }
}
