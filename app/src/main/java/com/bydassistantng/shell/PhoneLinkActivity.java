package com.bydassistantng.shell;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** ربط هاتف — the QR a phone scans to open the car's control page. */
public class PhoneLinkActivity extends ShellScreen {

    @Override protected String title() { return "ربط هاتف"; }

    @Override
    protected void fill(LinearLayout body) {
        LinearLayout sw = Ui.card(this);
        sw.addView(Ui.switchRow(this, "📶", "السماح للهواتف بالتحكم", "يعمل فقط على شبكة الواي فاي نفسها", "phone_control", false, () -> {
            PhoneLink.sync(this);
            body.postDelayed(this::refill, 600);
        }));
        Ui.addCard(body, sw);

        if (!Ui.prefs(this).getBoolean("phone_control", false)) {
            body.addView(Ui.text(this, "شغّل الخيار أعلاه أولًا.", 14, Ui.MUTED, false));
            return;
        }
        String url = PhoneLink.url(this);
        if (url == null) {
            body.addView(Ui.text(this, "السيارة غير متصلة بشبكة واي فاي. شغّل نقطة الاتصال في السيارة واربط هاتفك بها، أو اربط السيارة بشبكة هاتفك، ثم ارجع لهذه الصفحة.", 14, Ui.MUTED, false));
            return;
        }
        body.addView(Ui.text(this, "1. اربط الهاتف والسيارة بالشبكة نفسها.\n2. امسح الرمز بكاميرا الهاتف.\n3. تفتح لوحة التحكم في متصفح الهاتف.", 14, Ui.TEXT, false));
        Bitmap qr = Qr.make(url, 600);
        if (qr != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(qr);
            iv.setBackground(Ui.round(this, 0xFFFFFFFF, 12));
            LinearLayout.LayoutParams l = Ui.lp(Ui.dp(this, 240), Ui.dp(this, 240));
            l.gravity = Gravity.CENTER_HORIZONTAL;
            l.topMargin = Ui.dp(this, 14);
            l.bottomMargin = Ui.dp(this, 10);
            body.addView(iv, l);
        }
        body.addView(Ui.text(this, url, 12, Ui.MUTED, false));
        body.addView(gap(10));
        LinearLayout c = Ui.card(this);
        c.addView(Ui.navRow(this, "♻️", "إلغاء كل الهواتف المرتبطة", "يغيّر الرمز السري للربط، فيلزم مسح الرمز من جديد", () -> {
            PhoneLink.resetToken(this);
            refill();
        }));
        Ui.addCard(body, c);
    }
}
