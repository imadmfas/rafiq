package com.bydassistantng.shell;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** ربط هاتف — this car's own QR code, which the phone app scans to add the car. */
public class PhoneLinkActivity extends ShellScreen {

    private TextView net;

    @Override protected String title() { return "ربط هاتف"; }

    @Override
    protected void onCreate(Bundle b) {
        // Coming here is asking for it; switched off here, it stays off.
        if (!Ui.prefs(this).contains("phone_control")) Ui.prefs(this).edit().putBoolean("phone_control", true).apply();
        PhoneLink.sync(this);
        super.onCreate(b);
    }

    @Override
    protected void fill(LinearLayout body) {
        boolean on = Ui.prefs(this).getBoolean("phone_control", false);
        if (on) {
            LinearLayout top = Ui.row(this);
            Bitmap qr = Qr.make(PhoneHost.pairing(this).toUri(), 720);
            if (qr != null) {
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(qr);
                iv.setBackground(Ui.round(this, 0xFFFFFFFF, 16));
                int p = Ui.dp(this, 8);
                iv.setPadding(p, p, p, p);
                iv.setContentDescription("رمز الربط الخاص بهذه السيارة");
                top.addView(iv, Ui.lp(Ui.dp(this, 270), Ui.dp(this, 270)));
            }
            LinearLayout words = Ui.col(this);
            words.setGravity(Gravity.CENTER_VERTICAL);
            words.setPadding(Ui.dp(this, 26), 0, Ui.dp(this, 26), 0);
            words.addView(Ui.text(this, PhoneHost.pairing(this).name, 24, Ui.TEXT, true));
            words.addView(gap(10));
            words.addView(Ui.text(this, "1. افتح تطبيق «عماد بي واي دي» في هاتفك.\n2. اضغط «إضافة سيارة».\n3. وجّه الكاميرا إلى هذا الرمز.", 17, Ui.TEXT, false));
            words.addView(gap(12));
            words.addView(Ui.text(this, "هذا الرمز خاص بسيارتك وحدها، ومن يمسحه يستطيع التحكم بها. لا تنشر صورته.", 14, Ui.MUTED, false));
            words.addView(gap(12));
            net = Ui.text(this, "", 14, Ui.ACCENT, true);
            words.addView(net);
            top.addView(words, Ui.weight(1));
            body.addView(top);
            body.addView(gap(16));
            tick();
        } else net = null;

        LinearLayout c = Ui.card(this);
        c.addView(Ui.switchRow(this, "📱", "السماح للهواتف المرتبطة", "قراءة معلومات السيارة والتحكم بها", "phone_control", false, () -> { restart(); body.postDelayed(this::refill, 400); }));
        c.addView(Ui.switchRow(this, "🌐", "التحكم عبر الإنترنت", "عندما تكون السيارة متصلة بالإنترنت. الرسائل مشفّرة بين هاتفك والسيارة", "phone_internet", true, this::restart));
        c.addView(Ui.switchRow(this, "🪟", "الشبابيك والستارة والصندوق عبر الإنترنت", "تتحرك والسيارة على وضع P فقط", "phone_moving_internet", true, null));
        c.addView(Ui.switchRow(this, "📍", "إرسال موقع السيارة إلى الهاتف", "يصل إلى الهواتف المرتبطة وحدها", "phone_location", true, null));
        c.addView(Ui.navRow(this, "✏️", "اسم السيارة", PhoneHost.pairing(this).name, this::rename));
        Ui.addCard(body, c);

        List<String> phones = PhoneHost.phones(this);
        if (!phones.isEmpty()) {
            body.addView(Ui.section(this, "الهواتف المرتبطة"));
            LinearLayout l = Ui.card(this);
            for (String ph : phones) {
                int at = ph.lastIndexOf('|');
                long min = Math.max(0, System.currentTimeMillis() - Long.parseLong(ph.substring(at + 1))) / 60_000;
                String when = min < 2 ? "الآن" : min < 60 ? "قبل " + min + " د" : min < 2880 ? "قبل " + min / 60 + " س" : "قبل " + min / 1440 + " يوم";
                l.addView(Ui.listRow(this, "📱", ph.substring(0, at), "آخر اتصال: " + when, null));
            }
            Ui.addCard(body, l);
        }

        LinearLayout r = Ui.card(this);
        r.addView(Ui.navRow(this, "♻️", "رمز جديد", "يلغي كل الهواتف المرتبطة، ويلزمها مسح الرمز من جديد", () -> new AlertDialog.Builder(this)
                .setTitle("إنشاء رمز جديد؟").setMessage("ستفقد كل الهواتف المرتبطة اتصالها بالسيارة.")
                .setPositiveButton("إنشاء", (d, w) -> { PhoneHost.resetKey(this); refill(); }).setNegativeButton("إلغاء", null).show()));
        r.addView(Ui.switchRow(this, "🌍", "صفحة المتصفح القديمة", "تحكم محدود من متصفح الهاتف على الواي فاي نفسه، بلا تشفير", "phone_browser", false, () -> { restart(); body.postDelayed(this::refill, 400); }));
        if (on && Ui.prefs(this).getBoolean("phone_browser", false)) {
            String url = PhoneLink.url(this);
            r.addView(Ui.listRow(this, "🔗", "رابط الصفحة", url == null ? "السيارة غير متصلة بشبكة واي فاي" : url, null));
        }
        Ui.addCard(body, r);
    }

    /** The service reads its switches when it starts. */
    private void restart() {
        stopService(new android.content.Intent(this, PhoneLink.class));
        body.postDelayed(() -> PhoneLink.sync(getApplicationContext()), 300);
    }

    private void tick() {
        if (net == null || isDestroyed()) return;
        boolean wanted = Ui.prefs(this).getBoolean("phone_internet", true);
        net.setText(PhoneHost.relays() > 0 ? "● متصلة بالإنترنت، والتحكم عن بعد جاهز"
                : !wanted ? "● الواي فاي نفسه فقط" : "○ بانتظار الإنترنت… الواي فاي المشترك يعمل الآن");
        TextView now = net;
        net.postDelayed(() -> { if (now == net) tick(); }, 1500);
    }

    private void rename() {
        EditText e = new EditText(this);
        e.setText(PhoneHost.pairing(this).name);
        new AlertDialog.Builder(this).setTitle("اسم السيارة").setView(e)
                .setPositiveButton("حفظ", (d, w) -> { if (!e.getText().toString().trim().isEmpty()) PhoneHost.setName(this, e.getText().toString()); refill(); })
                .setNegativeButton("إلغاء", null).show();
    }
}
