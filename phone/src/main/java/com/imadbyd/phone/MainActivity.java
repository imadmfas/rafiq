package com.imadbyd.phone;

import android.app.Activity;
import android.app.AlertDialog;

import android.content.Intent;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import com.imadbyd.link.Lan;
import com.imadbyd.link.Pairing;
import com.imadbyd.link.PhoneClient;
import com.imadbyd.link.Relay;

import org.json.JSONObject;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Everything there is: the cars, what the chosen one says of itself, and what can be asked of it. */
public class MainActivity extends Activity {
    private static final int BG = 0xFF070F1F, CARD = 0xFF101C35, CARD2 = 0xFF1A2948, LINE = 0xFF233557, TEXT = 0xFFF3F6FC, MUTED = 0xFF9FB2D3,
            GOLD = 0xFFE9C46A, BLUE = 0xFF4C8DFF, GREEN = 0xFF3DDC97, RED = 0xFFFF6B6B;
    private static final int SPEAK = 71;

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService asking, doing;
    private ConnectivityManager.NetworkCallback watcher;
    private Cars.Car car;
    private PhoneClient link;
    private boolean visible, live;
    private int misses;
    private long busyUntil;

    private TextView state, says, tempText, place, order;
    private View dot;
    private Ring ring;
    private LinearLayout tiles;
    private Integer temp;
    private JSONObject last;

    // ------------------------------------------------------------------ life

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        asking = Executors.newSingleThreadExecutor();
        doing = Executors.newFixedThreadPool(2);
        show();
        if (b == null) fromLink(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); fromLink(i); }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        connect();
        watcher = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { PhoneClient l = link; if (l != null) l.networkChanged(); }
        };
        try { ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).registerDefaultNetworkCallback(watcher); } catch (Exception e) { watcher = null; }
    }

    @Override protected void onStop() {
        super.onStop();
        visible = false;
        main.removeCallbacksAndMessages(null);
        if (watcher != null) try { ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(watcher); } catch (Exception ignored) { }
        disconnect();
    }

    @Override protected void onDestroy() { super.onDestroy(); asking.shutdownNow(); doing.shutdownNow(); }

    private void connect() {
        disconnect();
        if (car == null || !visible) return;
        link = new PhoneClient(car.pairing, Cars.phoneId(this), (Build.MANUFACTURER + " " + Build.MODEL).trim(), this::routes);
        link.start(BuildConfig.RELAYS.isEmpty() ? Relay.PUBLIC : BuildConfig.RELAYS.split(","));
        live = false;
        misses = 0;
        state("جارٍ الاتصال بالسيارة…", MUTED);
        poll(0);
    }

    private void disconnect() { if (link != null) { PhoneClient l = link; link = null; l.stop(); } }

    /** The Wi-Fi networks first, by name: without internet on them Android would send to mobile data. */
    private List<Lan.Route> routes() {
        List<Lan.Route> l = new ArrayList<>();
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities c = cm.getNetworkCapabilities(n);
            if (c == null || !c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
            l.add(new Lan.Route() {
                @Override public void bind(Socket s) throws IOException { n.bindSocket(s); }
                @Override public void bind(DatagramSocket s) throws IOException { n.bindSocket(s); }
            });
        }
        l.add(Lan.PLAIN); // the phone's own hotspot
        return l;
    }

    private void poll(long after) {
        PhoneClient l = link;
        if (l == null) return;
        main.postDelayed(() -> {
            if (l != link || asking.isShutdown()) return;
            asking.execute(() -> {
                JSONObject a = null;
                try { a = l.ask(new JSONObject().put("c", "status"), misses == 0 ? 9_000 : 6_000); } catch (Exception ignored) { }
                JSONObject answer = a;
                main.post(() -> {
                    if (l != link) return;
                    if (answer != null && answer.optBoolean("ok")) {
                        misses = 0;
                        live = true;
                        last = answer;
                        Cars.keep(this, car.id(), answer);
                        state(l.way.equals("wifi") ? "متصل بالسيارة عبر الواي فاي" : "متصل بالسيارة عبر الإنترنت", GREEN);
                        fill();
                    } else if (++misses >= 2 || !live) {
                        live = false;
                        state(!l.online() ? "لا يوجد اتصال من هاتفك" : last == null ? "السيارة غير متصلة بالإنترنت الآن" : "السيارة غير متصلة • آخر قراءة " + ago(last.optLong("at")), RED);
                        fill();
                    }
                    poll(live ? 3_000 : 5_000);
                });
            });
        }, after);
    }

    // ------------------------------------------------------------------ asking

    private void send(JSONObject q) {
        PhoneClient l = link;
        if (l == null) return;
        getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        say("جارٍ الإرسال…", MUTED, 0);
        doing.execute(() -> {
            String text;
            boolean ok = false;
            try {
                JSONObject a = l.ask(q, 15_000);
                ok = a.optBoolean("ok");
                text = a.optString("say", ok ? "تم" : "لم يُنفّذ");
            } catch (PhoneClient.Unreachable e) {
                text = e.sent ? "لم يصل رد من السيارة. قد يكون الأمر نُفّذ أو لم يُنفّذ" : "لا يوجد اتصال بالسيارة، ولم يُرسل الأمر";
            } catch (Exception e) {
                text = "تعذّر الإرسال";
            }
            String t = text;
            boolean good = ok;
            main.post(() -> { if (l == link) say(t, good ? GREEN : RED, 6_000); });
        });
    }

    private void set(String f, String s, Object v) { send(json("set").put2("f", f).put2("s", s).put2("v", String.valueOf(v))); }

    private static Q json(String c) { return new Q().put2("c", c); }

    private static final class Q extends JSONObject {
        Q put2(String k, String v) { try { put(k, v); } catch (Exception ignored) { } return this; }
    }

    private void sure(String title, String text, Runnable yes) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("نعم", (d, w) -> yes.run()).setNegativeButton("إلغاء", null).show();
    }

    // ------------------------------------------------------------------ adding a car

    private void scan() {
        IntentIntegrator i = new IntentIntegrator(this);
        i.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
        i.setPrompt("وجّه الكاميرا إلى الرمز على شاشة السيارة");
        i.setBeepEnabled(false);
        i.setOrientationLocked(false);
        i.initiateScan();
    }

    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        if (rq == SPEAK) {
            ArrayList<String> l = rs == RESULT_OK && d != null ? d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            if (l != null && !l.isEmpty()) { order.setText(l.get(0)); }
            return;
        }
        IntentResult r = IntentIntegrator.parseActivityResult(rq, rs, d);
        if (r == null) { super.onActivityResult(rq, rs, d); return; }
        if (r.getContents() != null) offer(r.getContents(), false);
    }

    private void fromLink(Intent i) {
        if (i == null || i.getData() == null) return;
        String u = i.getData().toString();
        i.setData(null);
        offer(u, true);
    }

    private void offer(String code, boolean ask) {
        Pairing p = Pairing.parse(code);
        if (p == null) {
            new AlertDialog.Builder(this).setTitle("هذا ليس رمز سيارة")
                    .setMessage("افتح «عماد بي واي دي» في السيارة، ثم الإعدادات ← الاتصال ← ربط هاتف، وامسح الرمز الذي يظهر هناك.")
                    .setPositiveButton("حسنًا", null).show();
            return;
        }
        Runnable add = () -> { Cars.add(this, p); show(); connect(); };
        if (ask) sure("إضافة سيارة؟", "«" + p.name + "»\nأضفها فقط إذا مسحت الرمز من شاشة سيارتك.", add);
        else add.run();
    }

    // ------------------------------------------------------------------ drawing

    private void show() {
        car = Cars.chosen(this);
        last = car == null ? null : Cars.last(this, car.id());
        live = false;
        setContentView(car == null ? welcome() : dashboard());
        if (car != null) fill();
    }

    private View page(LinearLayout body) {
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(BG);
        s.setFillViewport(true);
        s.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout wrap = col();
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        int wide = getResources().getDisplayMetrics().widthPixels;
        wrap.addView(body, new LinearLayout.LayoutParams(Math.min(wide, dp(620)), -1));
        s.addView(wrap);
        // Android 15 draws behind the bars.
        s.setOnApplyWindowInsetsListener((v, in) -> { v.setPadding(0, in.getSystemWindowInsetTop(), 0, in.getSystemWindowInsetBottom()); return in; });
        return s;
    }

    private View welcome() {
        LinearLayout b = col();
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(28), dp(28), dp(28), dp(28));
        ImageView i = new ImageView(this);
        i.setImageResource(R.mipmap.ic_launcher);
        b.addView(i, new LinearLayout.LayoutParams(dp(112), dp(112)));
        TextView n = text("عماد بي واي دي", 27, TEXT, true);
        n.setGravity(Gravity.CENTER);
        b.addView(n, top(18));
        TextView t = text("سيارتك في جيبك. أضفها مرة واحدة بمسح رمزها، ثم اعرف حالتها وتحكم بها من أي مكان ما دامت متصلة بالإنترنت.", 16, MUTED, false);
        t.setGravity(Gravity.CENTER);
        b.addView(t, top(10));
        TextView go = button("إضافة سيارة", GOLD, 0xFF1B1406, this::scan);
        go.setTextSize(18);
        b.addView(go, new LinearLayout.LayoutParams(-1, dp(58)) {{ topMargin = dp(30); }});
        TextView h = text("في السيارة: الإعدادات ← الاتصال ← ربط هاتف", 14, MUTED, false);
        h.setGravity(Gravity.CENTER);
        b.addView(h, top(16));
        b.addView(button("تفعيل السيارة بالكابل (DiLink 2)", CARD, TEXT, () -> startActivity(new Intent(this, CableActivity.class))), new LinearLayout.LayoutParams(-1, dp(52)) {{ topMargin = dp(26); }});
        return page(b);
    }

    private View dashboard() {
        LinearLayout b = col();
        b.setPadding(dp(16), dp(10), dp(16), dp(24));

        LinearLayout head = row();
        LinearLayout names = col();
        names.addView(text(car.name, 23, TEXT, true));
        LinearLayout st = row();
        dot = new View(this);
        st.addView(dot, new LinearLayout.LayoutParams(dp(9), dp(9)) {{ setMarginEnd(dp(7)); }});
        state = text("", 13.5f, MUTED, false);
        st.addView(state);
        names.addView(st, top(3));
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        TextView menu = button("⋮", CARD, TEXT, null);
        menu.setTextSize(22);
        menu.setContentDescription("خيارات السيارة");
        menu.setOnClickListener(this::menu);
        head.addView(menu, new LinearLayout.LayoutParams(dp(48), dp(48)));
        b.addView(head);

        List<Cars.Car> all = Cars.all(this);
        if (all.size() > 1) {
            LinearLayout r = row();
            for (Cars.Car c : all) {
                boolean on = c.id().equals(car.id());
                TextView t = button(c.name, on ? GOLD : CARD, on ? 0xFF1B1406 : TEXT, () -> { Cars.choose(this, c.id()); show(); connect(); });
                t.setPadding(dp(16), 0, dp(16), 0);
                r.addView(t, new LinearLayout.LayoutParams(-2, dp(42)) {{ setMarginEnd(dp(8)); }});
            }
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(r);
            b.addView(hs, top(12));
        }

        ring = new Ring(this);
        b.addView(ring, new LinearLayout.LayoutParams(-1, dp(230)) {{ topMargin = dp(8); }});
        tiles = col();
        b.addView(tiles);

        says = text("", 15, MUTED, true);
        says.setGravity(Gravity.CENTER);
        says.setPadding(dp(12), dp(10), dp(12), dp(10));
        says.setMinHeight(dp(44));
        says.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        b.addView(says, top(4));

        // --- climate
        LinearLayout c = card(b, "المكيف");
        LinearLayout t = row();
        t.addView(round("−", "خفض الحرارة", () -> warmer(-1)));
        tempText = text("—", 34, TEXT, false);
        tempText.setGravity(Gravity.CENTER);
        t.addView(tempText, new LinearLayout.LayoutParams(0, -2, 1));
        t.addView(round("+", "رفع الحرارة", () -> warmer(1)));
        c.addView(t);
        c.addView(buttons(new String[]{"تشغيل", "إطفاء", "إزالة الضباب"}, new int[]{BLUE, CARD2, CARD2},
                () -> set("ac", "power", "on"), () -> set("ac", "power", "off"), () -> set("ac", "frontDefrost", "on")), top(12));
        c.addView(buttons(new String[]{"❄️ برّدها", "🔥 دفّيها"}, new int[]{CARD2, CARD2}, () -> prepare(20), () -> prepare(28)), top(8));

        // --- glass and trunk
        LinearLayout g = card(b, "الشبابيك والستارة");
        g.addView(buttons(new String[]{"تهوية", "نصف", "إغلاق الكل"}, new int[]{CARD2, CARD2, BLUE},
                () -> set("window", "all", "breath"), () -> sure("فتح الشبابيك إلى النصف؟", "ستبقى مفتوحة حتى تغلقها.", () -> set("window", "all", "half")),
                () -> sure("إغلاق كل الشبابيك؟", "تأكد أن لا أحد يضع يده أو رأسه عند الشباك.", () -> set("window", "all", "close"))));
        g.addView(buttons(new String[]{"فتح الستارة", "سد الستارة", "فتح الصندوق"}, new int[]{CARD2, CARD2, CARD2},
                () -> set("sunshade", "percent", 100), () -> set("sunshade", "percent", 0),
                () -> sure("فتح صندوق السيارة؟", "سيبقى مفتوحًا حتى يُغلق.", () -> set("trunk", "", "open"))), top(8));
        g.addView(text("تتحرك والسيارة متوقفة على وضع P فقط.", 12.5f, MUTED, false), top(9));

        // --- order
        LinearLayout o = card(b, "اكتب أمرًا أو رسالة");
        LinearLayout line = row();
        EditText e = new EditText(this);
        order = e;
        e.setHint("مثال: طفي الإنارة الداخلية");
        e.setHintTextColor(0xFF6E82A6);
        e.setTextColor(TEXT);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_ACTION_SEND);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        e.setBackground(shape(CARD2, 14));
        e.setPadding(dp(14), 0, dp(14), 0);
        e.setOnEditorActionListener((v, a, k) -> { written("order"); return true; });
        line.addView(e, new LinearLayout.LayoutParams(0, dp(50), 1));
        if (new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(getPackageManager()) != null) {
            TextView mic = button("🎙", CARD2, TEXT, this::listen);
            mic.setTextSize(20);
            mic.setContentDescription("تكلّم بدل الكتابة");
            line.addView(mic, new LinearLayout.LayoutParams(dp(50), dp(50)) {{ setMarginStart(dp(8)); }});
        }
        o.addView(line);
        o.addView(buttons(new String[]{"نفّذ الأمر", "اقرأها في السيارة"}, new int[]{BLUE, CARD2}, () -> written("order"), () -> written("say")), top(10));

        // --- music and light
        LinearLayout m = card(b, "الموسيقى والإنارة");
        LinearLayout keys = row();
        String[][] k = {{"⏮", "prev", "السابق"}, {"🔉", "down", "خفض الصوت"}, {"⏯", "play", "تشغيل أو إيقاف"}, {"🔊", "up", "رفع الصوت"}, {"⏭", "next", "التالي"}};
        for (String[] x : k) {
            TextView v = button(x[0], CARD2, TEXT, () -> send(json("media").put2("v", x[1])));
            v.setTextSize(19);
            v.setContentDescription(x[2]);
            keys.addView(v, gapped(k.length, x == k[0]));
        }
        keys.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        m.addView(keys);
        m.addView(buttons(new String[]{"إنارة داخلية", "إطفاء الإنارة"}, new int[]{CARD2, CARD2}, () -> set("cabin", "light", "on"), () -> set("cabin", "light", "off")), top(8));

        // --- place
        LinearLayout w = card(b, "موقع السيارة");
        place = text("", 14.5f, MUTED, false);
        w.addView(place);
        w.addView(button("افتح الخريطة", CARD2, TEXT, this::map), new LinearLayout.LayoutParams(-1, dp(50)) {{ topMargin = dp(10); }});
        return page(b);
    }

    private void menu(View v) {
        PopupMenu p = new PopupMenu(this, v);
        p.getMenu().add("إضافة سيارة أخرى").setOnMenuItemClickListener(i -> { scan(); return true; });
        p.getMenu().add("تفعيل السيارة بالكابل").setOnMenuItemClickListener(i -> { startActivity(new Intent(this, CableActivity.class)); return true; });
        p.getMenu().add("تغيير الاسم").setOnMenuItemClickListener(i -> {
            EditText e = new EditText(this);
            e.setText(car.name);
            new AlertDialog.Builder(this).setTitle("اسم السيارة").setView(e).setNegativeButton("إلغاء", null)
                    .setPositiveButton("حفظ", (d, w) -> { String n = e.getText().toString().trim(); if (!n.isEmpty()) { Cars.rename(this, car.id(), n); show(); connect(); } }).show();
            return true;
        });
        p.getMenu().add("حذف السيارة من الهاتف").setOnMenuItemClickListener(i -> {
            sure("حذف «" + car.name + "»؟", "يلزمك مسح رمزها من جديد لإضافتها.", () -> { disconnect(); Cars.remove(this, car.id()); show(); connect(); });
            return true;
        });
        p.show();
    }

    private void fill() {
        if (ring == null || car == null) return;
        JSONObject s = last == null ? new JSONObject() : last;
        ring.set(s.has("soc") ? (Integer) (int) Math.round(s.optDouble("soc")) : null, s.has("ev") ? "المدى " + whole(s, "ev") + " كم" : "", live);
        tiles.removeAllViews();
        List<String[]> t = new ArrayList<>();
        if (s.has("fuel")) t.add(new String[]{"البنزين", whole(s, "fuel") + "%"});
        if (s.has("fuelRange")) t.add(new String[]{"مدى البنزين", whole(s, "fuelRange") + " كم"});
        String gear = s.optString("gear");
        if (!gear.isEmpty()) t.add(new String[]{"الحالة", gear.equals("P") ? "متوقفة P" : gear + (s.has("speed") ? " • " + whole(s, "speed") + " كم/س" : "")});
        if (s.has("out")) t.add(new String[]{"الجو خارجها", whole(s, "out") + "°"});
        if (s.has("odo")) t.add(new String[]{"العداد", String.format(Locale.US, "%,d كم", Math.round(s.optDouble("odo")))});
        if (s.has("volt")) t.add(new String[]{"بطارية 12", s.optDouble("volt") + " V"});
        for (int i = 0; i < t.size(); i += 3) {
            LinearLayout r = row();
            for (int j = i; j < Math.min(i + 3, t.size()); j++) {
                LinearLayout c = col();
                c.setGravity(Gravity.CENTER);
                c.setBackground(shape(CARD, 16));
                c.setPadding(dp(6), dp(11), dp(6), dp(11));
                TextView l = text(t.get(j)[0], 12.5f, MUTED, false), v = text(t.get(j)[1], 16.5f, live ? TEXT : MUTED, true);
                l.setGravity(Gravity.CENTER);
                v.setGravity(Gravity.CENTER);
                c.addView(l);
                c.addView(v, top(3));
                r.addView(c, gapped(3, j == i));
            }
            tiles.addView(r, top(8));
        }
        if (System.currentTimeMillis() > busyUntil) {
            temp = s.has("temp") ? (Integer) s.optInt("temp") : null;
            tempText.setText(temp == null ? "—" : temp + "°");
        }
        JSONObject p = s.optJSONObject("place");
        place.setText(p == null ? "لم ترسل السيارة موقعها بعد." : "آخر موقع أرسلته السيارة: " + ago(p.optLong("at")));
    }

    private void warmer(int by) {
        temp = Math.max(17, Math.min(33, (temp == null ? 23 : temp) + by));
        tempText.setText(temp + "°");
        busyUntil = System.currentTimeMillis() + 12_000;
        // Several presses, one order.
        main.removeCallbacks(sendTemp);
        main.postDelayed(sendTemp, 800);
    }

    private final Runnable sendTemp = () -> { if (temp != null) set("ac", "temperature", temp); };

    /** The climate on, at a temperature: one press before going down to the car. */
    private void prepare(int degrees) {
        temp = degrees;
        tempText.setText(degrees + "°");
        busyUntil = System.currentTimeMillis() + 15_000;
        send(json("order").put2("v", "شغل المكيف وخلي الحرارة " + degrees));
    }

    private void written(String how) {
        String t = order.getText().toString().trim();
        if (t.isEmpty()) return;
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(order.getWindowToken(), 0);
        send(json(how).put2("v", t));
        order.setText("");
    }

    private void listen() {
        try {
            startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ")
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, "قل الأمر"), SPEAK);
        } catch (Exception e) { say("لا يوجد تعرّف على الكلام في هذا الهاتف", RED, 5_000); }
    }

    private void map() {
        JSONObject p = last == null ? null : last.optJSONObject("place");
        if (p == null) { say("لم ترسل السيارة موقعها بعد", RED, 5_000); return; }
        String at = p.optDouble("lat") + "," + p.optDouble("lon");
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + at + "?q=" + at + "(" + Uri.encode(car.name) + ")"))); }
        catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + at))); }
    }

    private void state(String t, int color) {
        if (state == null) return;
        state.setText(t);
        dot.setBackground(shape(color, 9));
    }

    private final Runnable quiet = () -> { if (says != null) { says.setText(""); says.setBackground(null); } };

    private void say(String t, int color, long forMs) {
        if (says == null) return;
        says.setText(t);
        says.setTextColor(color);
        says.setBackground(shape(CARD, 14));
        main.removeCallbacks(quiet);
        if (forMs > 0) main.postDelayed(quiet, forMs);
    }

    // ------------------------------------------------------------------ pieces

    private static String whole(JSONObject o, String k) { return String.valueOf(Math.round(o.optDouble(k))); }

    private static String ago(long at) {
        long m = Math.max(0, System.currentTimeMillis() - at) / 60_000;
        if (at <= 0) return "";
        if (m < 1) return "قبل أقل من دقيقة";
        if (m < 60) return "قبل " + m + " د";
        if (m < 48 * 60) return "قبل " + m / 60 + " س";
        return "قبل " + m / 1440 + " يوم";
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout col() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }

    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    private LinearLayout.LayoutParams top(int m) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(m); return p; }

    private LinearLayout.LayoutParams gapped(int of, boolean first) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, of == 5 ? dp(50) : -2, 1);
        if (!first) p.setMarginStart(dp(8));
        return p;
    }

    private GradientDrawable shape(int color, float r) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(r)); return d; }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    private TextView button(String s, int color, int ink, Runnable r) {
        TextView t = text(s, 15, ink, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape(color, 14), null));
        t.setClickable(true);
        t.setFocusable(true);
        if (r != null) t.setOnClickListener(v -> r.run());
        return t;
    }

    private View round(String s, String about, Runnable r) {
        TextView t = button(s, CARD2, GOLD, r);
        t.setTextSize(26);
        t.setContentDescription(about);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(58), dp(58)));
        return t;
    }

    private LinearLayout buttons(String[] names, int[] colors, Runnable... does) {
        LinearLayout r = row();
        for (int i = 0; i < names.length; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(50), 1);
            if (i > 0) p.setMarginStart(dp(8));
            r.addView(button(names[i], colors[i], Color.WHITE, does[i]), p);
        }
        return r;
    }

    private LinearLayout card(LinearLayout to, String title) {
        LinearLayout c = col();
        GradientDrawable d = shape(CARD, 20);
        d.setStroke(dp(1), LINE);
        c.setBackground(d);
        c.setPadding(dp(14), dp(13), dp(14), dp(14));
        c.addView(text(title, 14, MUTED, true), new LinearLayout.LayoutParams(-1, -2) {{ bottomMargin = dp(10); }});
        to.addView(c, top(12));
        return c;
    }
}
