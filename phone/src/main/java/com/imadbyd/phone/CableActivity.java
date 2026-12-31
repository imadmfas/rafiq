package com.imadbyd.phone;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;

/** تفعيل السيارة بالكابل — the phone, as the computer, gives the car's app its permissions once. Only on the owner's press, and the car asks too. */
public class CableActivity extends Activity {
    private static final String ALLOW = "com.imadbyd.phone.USB";
    private static final int BG = 0xFF070F1F, CARD = 0xFF101C35, TEXT = 0xFFF3F6FC, MUTED = 0xFF9FB2D3, GOLD = 0xFFE9C46A, GREEN = 0xFF3DDC97, RED = 0xFFFF6B6B;

    private final Handler main = new Handler(Looper.getMainLooper());
    private UsbManager usb;
    private TextView state, go, share;
    private CheckBox open;
    private volatile boolean working;
    private boolean waiting;
    private long waitUntil;
    private String report = "";

    private final BroadcastReceiver answered = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            UsbDevice d = find();
            if (d != null && usb.hasPermission(d)) work(d);
            else { idle(); say("لم تسمح للتطبيق باستعمال الكابل على هذا الهاتف. اضغط مرة أخرى واختر موافق.", RED); }
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        usb = (UsbManager) getSystemService(USB_SERVICE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        IntentFilter f = new IntentFilter(ALLOW);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(answered, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(answered, f);

        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(18), dp(20), dp(28));
        l.addView(text("تفعيل السيارة بالكابل", 25, TEXT, true));
        l.addView(text("مرة واحدة فقط، وبلا حاسوب. لازم لسيارات DiLink 2، ومفيد لغيرها إن لم يعمل المكيف.", 15, MUTED, false), top(6));
        l.addView(card("ما تحتاجه", "• محوّل OTG من نوع USB-C أو موزّع USB، يُركّب على الهاتف.\n• كابل بيانات من المحوّل إلى منفذ السيارة:\n   منفذ السيارة USB-A: كابل بطرفي USB-A\n   منفذ السيارة USB-C: كابل USB-A إلى USB-C\nالكابل المباشر من السيارة إلى الهاتف لا يعمل."), top(16));
        l.addView(card("الخطوات", "1. ثبّت «عماد بي واي دي» في السيارة، وأوقفها على P.\n2. تأكد أن تصحيح أخطاء USB مفعّل في السيارة.\n3. وصّل الكابل، ثم اضغط الزر أدناه.\n4. اختر «موافق» على الهاتف، ثم «السماح دائمًا» على شاشة السيارة."), top(10));
        l.addView(card("ما سيُعطى لتطبيق السيارة", "تشغيل خدمة المكيف وزر المقود وإبقاؤهما بعد كل إطفاء، وقراءة سجل النظام لمعرفة البطارية والسرعة، والظهور فوق الشاشات، والاستثناء من توفير الطاقة."), top(10));
        open = new CheckBox(this);
        open.setText("افتح أيضًا اتصال ADB على الشبكة حتى إطفاء السيارة. اتركه مطفأً إلا إذا طُلب منك.");
        open.setTextColor(MUTED);
        open.setTextSize(13.5f);
        l.addView(open, top(12));
        go = button("ابدأ التفعيل", GOLD, 0xFF1B1406);
        go.setOnClickListener(v -> begin());
        l.addView(go, new LinearLayout.LayoutParams(-1, dp(58)) {{ topMargin = dp(14); }});
        state = text("", 16, MUTED, true);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(state, top(16));
        share = button("إرسال التقرير", CARD, TEXT);
        share.setVisibility(View.GONE);
        share.setOnClickListener(v -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), "إرسال التقرير")));
        l.addView(share, new LinearLayout.LayoutParams(-1, dp(50)) {{ topMargin = dp(14); }});

        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(BG);
        s.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        s.addView(l);
        s.setOnApplyWindowInsetsListener((v, in) -> { v.setPadding(0, in.getSystemWindowInsetTop(), 0, in.getSystemWindowInsetBottom()); return in; });
        setContentView(s);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        unregisterReceiver(answered);
    }

    private void begin() {
        if (working || waiting) return;
        share.setVisibility(View.GONE);
        go.setAlpha(.45f);
        waiting = true;
        waitUntil = System.currentTimeMillis() + 120_000;
        look();
    }

    private void idle() { waiting = false; working = false; go.setAlpha(1); }

    /** Waits for the car to show itself on the cable. */
    private void look() {
        if (!waiting) return;
        UsbDevice d = find();
        if (d != null) {
            waiting = false;
            if (usb.hasPermission(d)) { work(d); return; }
            say("اسمح للتطبيق باستعمال الكابل على هذا الهاتف…", GOLD);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            usb.requestPermission(d, PendingIntent.getBroadcast(this, 0, new Intent(ALLOW).setPackage(getPackageName()), flags));
            return;
        }
        if (System.currentTimeMillis() > waitUntil) {
            idle();
            say("لم تظهر السيارة على الكابل. جرّب منفذ USB الآخر في السيارة، وتأكد أن الكابل ينقل البيانات، وأن المحوّل مركّب على الهاتف.", RED);
            return;
        }
        Intent held = registerReceiver(null, new IntentFilter("android.hardware.usb.action.USB_STATE"));
        boolean carLeads = held != null && held.getBooleanExtra("connected", false);
        say(carLeads ? "السيارة هي التي تتحكم بالكابل الآن. ركّب محوّل OTG على جهة الهاتف."
                : usb.getDeviceList().isEmpty() ? "بانتظار السيارة على الكابل…"
                : "يرى الهاتف جهازًا على الكابل، لكنه لا يقبل ADB. جرّب المنفذ الآخر، أو فعّل تصحيح أخطاء USB في السيارة.", MUTED);
        main.postDelayed(this::look, 1000);
    }

    private void work(UsbDevice d) {
        if (working) return;
        working = true;
        boolean leaveOpen = open.isChecked();
        say("جارٍ الاتصال بالسيارة…", GOLD);
        new Thread(() -> {
            CarSetup setup = new CarSetup();
            String text;
            boolean good = false;
            try (Adb adb = Adb.connect(new Cable(usb, d), key(), "imad-byd@phone", 90_000, () -> say("على شاشة السيارة: اختر «السماح دائمًا» ثم موافق…", GOLD))) {
                say("سمحت السيارة. جارٍ التفعيل، لا تفصل الكابل…", GOLD);
                setup.run(adb, leaveOpen);
                good = setup.done();
                text = good ? "تم التفعيل. افصل الكابل، ثم قل في السيارة: «شغل المكيف»." + (setup.logs ? "" : "\nلم تقبل السيارة قراءة السجل، فقد لا تظهر البطارية والسرعة.")
                        : "لم تقبل السيارة كل الصلاحيات. أرسل التقرير لأعرف السبب.";
            } catch (Adb.NotAllowed e) {
                text = "لم تصل الموافقة من شاشة السيارة. اضغط مرة أخرى واختر «السماح دائمًا».";
            } catch (CarSetup.NoApp e) {
                text = "«عماد بي واي دي» غير مثبّت في السيارة. ثبّته أولًا ثم أعد المحاولة.";
            } catch (Exception e) {
                setup.report.append("## error\n").append(e);
                text = "انقطع الاتصال بالسيارة. افصل الكابل وأعد توصيله، ثم حاول مرة أخرى.";
            }
            String t = text;
            boolean ok = good;
            main.post(() -> {
                idle();
                report = "عماد بي واي دي، تفعيل الكابل\n" + setup.report;
                share.setVisibility(View.VISIBLE);
                say(t, ok ? GREEN : RED);
            });
        }, "cable").start();
    }

    private void say(String t, int color) {
        main.post(() -> { state.setText(t); state.setTextColor(color); });
    }

    /** This phone's own key: the car remembers it after "always allow". */
    private KeyPair key() throws Exception {
        File f = new File(getFilesDir(), "cable_key");
        if (f.exists()) {
            byte[] b = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) { new java.io.DataInputStream(in).readFully(b); }
            KeyFactory k = KeyFactory.getInstance("RSA");
            RSAPrivateCrtKey p = (RSAPrivateCrtKey) k.generatePrivate(new PKCS8EncodedKeySpec(b));
            return new KeyPair(k.generatePublic(new RSAPublicKeySpec(p.getModulus(), p.getPublicExponent())), p);
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair k = g.generateKeyPair();
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(k.getPrivate().getEncoded()); }
        return k;
    }

    // ------------------------------------------------------------------ the cable

    private UsbDevice find() {
        for (UsbDevice d : usb.getDeviceList().values()) if (adbSide(d) != null) return d;
        return null;
    }

    /** ADB on USB is vendor class 255, subclass 66, protocol 1. */
    private static UsbInterface adbSide(UsbDevice d) {
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface f = d.getInterface(i);
            if (f.getInterfaceClass() == 255 && f.getInterfaceSubclass() == 66 && f.getInterfaceProtocol() == 1) return f;
        }
        return null;
    }

    private static final class Cable implements Adb.Pipe {
        private final UsbDeviceConnection c;
        private final UsbInterface side;
        private UsbEndpoint in, out;
        private final byte[] got = new byte[16384];
        private int at, have;

        Cable(UsbManager usb, UsbDevice d) throws IOException {
            side = adbSide(d);
            c = side == null ? null : usb.openDevice(d);
            if (c == null) throw new IOException("the cable could not be opened");
            if (!c.claimInterface(side, true)) { c.close(); throw new IOException("the cable is in use"); }
            for (int i = 0; i < side.getEndpointCount(); i++) {
                UsbEndpoint e = side.getEndpoint(i);
                if (e.getType() != UsbConstants.USB_ENDPOINT_XFER_BULK) continue;
                if (e.getDirection() == UsbConstants.USB_DIR_IN) in = e; else out = e;
            }
            if (in == null || out == null) { close(); throw new IOException("no way in or out"); }
        }

        @Override public void write(byte[] b) throws IOException {
            for (int i = 0; i < b.length; ) {
                int n = c.bulkTransfer(out, b, i, Math.min(16384, b.length - i), 5_000);
                if (n <= 0) throw new IOException("the car stopped listening");
                i += n;
            }
        }

        @Override public void read(byte[] b, int waitMs) throws IOException {
            long until = System.currentTimeMillis() + waitMs;
            for (int i = 0; i < b.length; ) {
                if (at == have) {
                    int left = (int) (until - System.currentTimeMillis());
                    if (left <= 0) throw new SocketTimeoutException();
                    long began = System.currentTimeMillis();
                    int n = c.bulkTransfer(in, got, got.length, left);
                    // -1 at once is a pulled cable; -1 after the wait is silence.
                    if (n < 0) { if (System.currentTimeMillis() - began < Math.min(left, 500) - 50) throw new IOException("the cable was pulled"); throw new SocketTimeoutException(); }
                    at = 0;
                    have = n;
                    continue;
                }
                int n = Math.min(b.length - i, have - at);
                System.arraycopy(got, at, b, i, n);
                at += n;
                i += n;
            }
        }

        @Override public void close() {
            c.releaseInterface(side);
            c.close();
        }
    }

    // ------------------------------------------------------------------ pieces

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout.LayoutParams top(int m) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(m); return p; }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable shape(int color, float r) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(r)); return d; }

    private View card(String title, String body) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(shape(CARD, 18));
        c.setPadding(dp(15), dp(12), dp(15), dp(14));
        c.addView(text(title, 15, GOLD, true));
        c.addView(text(body, 15, TEXT, false), top(5));
        return c;
    }

    private TextView button(String s, int color, int ink) {
        TextView t = text(s, 17, ink, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(shape(color, 15));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }
}
