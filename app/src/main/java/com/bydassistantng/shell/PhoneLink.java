package com.bydassistantng.shell;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * التحكم من الهاتف — keeps {@link PhoneHost} (the phone app's other end) running and, when the owner switches the browser page on, a small web server on the car's Wi-Fi (port 8765). A phone that scanned the
 * pairing QR (which carries a secret token) opens a control page in its browser: live speed and
 * battery, media keys, drive mode, and — if allowed — the dash-cam recordings. Requests without the
 * token are refused. It runs only while "phone control" is switched on.
 */
public class PhoneLink extends Service {

    public static final int PORT = 8765;

    public static void sync(Context c) {
        Intent i = new Intent(c, PhoneLink.class);
        try {
            if (Ui.prefs(c).getBoolean("phone_control", false)) {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            } else c.stopService(i);
        } catch (Exception ignored) { }
    }

    public static String token(Context c) {
        String t = Ui.prefs(c).getString("phone_token", "");
        if (t.length() < 16) {
            byte[] b = new byte[12];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format(Locale.US, "%02x", x));
            t = s.toString();
            Ui.prefs(c).edit().putString("phone_token", t).apply();
        }
        return t;
    }

    public static void resetToken(Context c) { Ui.prefs(c).edit().remove("phone_token").apply(); token(c); }

    /** The car's address on the local network, or null when it has none. */
    public static String address() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress ad : Collections.list(ni.getInetAddresses())) {
                    if (ad instanceof Inet4Address && ad.isSiteLocalAddress()) return ad.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return null;
    }

    public static String url(Context c) {
        String ip = address();
        return ip == null ? null : "http://" + ip + ":" + PORT + "/?t=" + token(c);
    }

    private ServerSocket server;
    private volatile boolean running;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String ch = "phone";
        if (Build.VERSION.SDK_INT >= 26) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                    .createNotificationChannel(new NotificationChannel(ch, "التحكم من الهاتف", NotificationManager.IMPORTANCE_MIN));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, ch) : new Notification.Builder(this);
        b.setContentTitle("تطبيق الهاتف مرتبط بالسيارة").setSmallIcon(android.R.drawable.stat_sys_data_bluetooth);
        try { startForeground(53, b.build()); } catch (Exception ignored) { }
        PhoneHost.start(this);
        if (!running && Ui.prefs(this).getBoolean("phone_browser", false)) start();
        return START_STICKY;
    }

    private void start() {
        running = true;
        new Thread(() -> {
            try {
                server = new ServerSocket(PORT);
                while (running) {
                    Socket s = server.accept();
                    new Thread(() -> handle(s)).start();
                }
            } catch (Exception ignored) {
            }
        }, "phone-link").start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        PhoneHost.stop(this);
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(15000);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String first = r.readLine();
            if (first == null) { s.close(); return; }
            String line;
            while ((line = r.readLine()) != null && !line.isEmpty()) { /* skip headers */ }
            String[] parts = first.split(" ");
            String target = parts.length > 1 ? parts[1] : "/";
            String path = target;
            Map<String, String> q = new HashMap<>();
            int qi = target.indexOf('?');
            if (qi >= 0) {
                path = target.substring(0, qi);
                for (String kv : target.substring(qi + 1).split("&")) {
                    int e = kv.indexOf('=');
                    if (e > 0) q.put(kv.substring(0, e), Uri.decode(kv.substring(e + 1)));
                }
            }
            OutputStream out = s.getOutputStream();
            if (!token(this).equals(q.get("t"))) {
                send(out, 403, "text/plain; charset=utf-8", "رمز الربط غير صحيح. امسح رمز QR من شاشة السيارة.".getBytes(StandardCharsets.UTF_8));
            } else if (path.equals("/")) {
                send(out, 200, "text/html; charset=utf-8", page(q.get("t")).getBytes(StandardCharsets.UTF_8));
            } else if (path.equals("/status")) {
                send(out, 200, "application/json", status().getBytes(StandardCharsets.UTF_8));
            } else if (path.equals("/cmd")) {
                String res = command(q.get("c"));
                send(out, 200, "text/plain; charset=utf-8", res.getBytes(StandardCharsets.UTF_8));
            } else if (path.equals("/rec") && Ui.prefs(this).getBoolean("phone_recordings", false)) {
                send(out, 200, "application/json", recordings().getBytes(StandardCharsets.UTF_8));
            } else if (path.startsWith("/rec/") && Ui.prefs(this).getBoolean("phone_recordings", false)) {
                stream(out, Long.parseLong(path.substring(5)));
            } else {
                send(out, 404, "text/plain", "not found".getBytes(StandardCharsets.UTF_8));
            }
            out.flush();
            s.close();
        } catch (Exception e) {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    private static void send(OutputStream out, int code, String type, byte[] body) throws Exception {
        String head = "HTTP/1.1 " + code + " OK\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
        out.write(body);
    }

    private String status() {
        CarData.Snapshot s = ShellActivity.latest != null ? ShellActivity.latest : CarData.read(this);
        try {
            JSONObject o = new JSONObject();
            o.put("speed", s.speed == null ? JSONObject.NULL : Math.round(s.speed));
            o.put("soc", s.soc == null ? JSONObject.NULL : Math.round(s.soc));
            Double range = s.evRange != null ? s.evRange : s.fuelRange;
            o.put("range", range == null ? JSONObject.NULL : Math.round(range));
            o.put("gear", s.gearLetter());
            o.put("volt", s.lvVolt == null ? JSONObject.NULL : s.lvVolt);
            o.put("rec", Ui.prefs(this).getBoolean("phone_recordings", false));
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    private String command(String c) {
        if (c == null) return "؟";
        switch (c) {
            case "prev": key(KeyEvent.KEYCODE_MEDIA_PREVIOUS); return "السابق";
            case "play": key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); return "تشغيل/إيقاف";
            case "next": key(KeyEvent.KEYCODE_MEDIA_NEXT); return "التالي";
            case "volup": vol(AudioManager.ADJUST_RAISE); return "رفع الصوت";
            case "voldown": vol(AudioManager.ADJUST_LOWER); return "خفض الصوت";
            case "eco": case "normal": case "sport":
                main.post(() -> ShellBridge.switchDriveMode(this, c, t -> { }));
                return "أُرسل طلب الوضع " + c;
            case "assistant":
                startActivity(new Intent(this, com.bydassistantng.ui.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return "فُتح المساعد على الشاشة";
            case "camera":
                startActivity(new Intent(this, com.bydassistantng.features.CameraViewActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return "فُتحت الكاميرا على الشاشة";
            default: return "أمر غير معروف";
        }
    }

    private void key(int code) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        long t = SystemClock.uptimeMillis();
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0));
        am.dispatchMediaKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0));
    }

    private void vol(int dir) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
    }

    private String recordings() {
        JSONArray a = new JSONArray();
        String[] cols = {MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.SIZE};
        try (Cursor c = getContentResolver().query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cols,
                MediaStore.Video.Media.DISPLAY_NAME + " LIKE ?", new String[]{"%"}, MediaStore.Video.Media.DATE_ADDED + " DESC")) {
            int n = 0;
            while (c != null && c.moveToNext() && n++ < 60) {
                a.put(new JSONObject().put("id", c.getLong(0)).put("name", c.getString(1)).put("mb", c.getLong(2) / 1048576));
            }
        } catch (Exception ignored) { }
        return a.toString();
    }

    private void stream(OutputStream out, long id) throws Exception {
        Uri u = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id);
        long size = -1;
        try (Cursor c = getContentResolver().query(u, new String[]{MediaStore.Video.Media.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) size = c.getLong(0);
        }
        try (InputStream in = getContentResolver().openInputStream(u)) {
            String head = "HTTP/1.1 200 OK\r\nContent-Type: video/mp4\r\n" + (size > 0 ? "Content-Length: " + size + "\r\n" : "")
                    + "Content-Disposition: attachment; filename=\"byd-" + id + ".mp4\"\r\nConnection: close\r\n\r\n";
            out.write(head.getBytes(StandardCharsets.UTF_8));
            byte[] buf = new byte[64 * 1024];
            int n;
            while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }

    private static String page(String t) {
        return "<!doctype html><html lang=ar dir=rtl><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>عماد بي واي دي</title><style>"
                + "body{margin:0;font-family:system-ui,sans-serif;background:#0b1222;color:#f1f5f9;padding:16px}"
                + "h1{font-size:20px;margin:0 0 12px}.g{display:grid;grid-template-columns:repeat(3,1fr);gap:10px;margin-bottom:14px}"
                + ".t{background:#16213a;border-radius:14px;padding:12px;text-align:center}.t b{display:block;font-size:26px;margin-top:4px}"
                + "button{background:#3b7bff;color:#fff;border:0;border-radius:12px;padding:16px 0;font-size:17px;font-weight:700;width:100%}"
                + ".s{color:#94a3b8;font-size:13px;margin:16px 0 8px}#msg{color:#22c55e;min-height:20px}a{color:#7aa7ff}li{margin:6px 0}</style></head><body>"
                + "<h1>عماد بي واي دي</h1><div class=g><div class=t>السرعة<b id=sp>—</b></div><div class=t>البطارية<b id=so>—</b></div><div class=t>المدى<b id=ra>—</b></div></div>"
                + "<div class=s>الموسيقى</div><div class=g><button onclick=c('prev')>⏮</button><button onclick=c('play')>⏯</button><button onclick=c('next')>⏭</button>"
                + "<button onclick=c('voldown')>🔉</button><button onclick=c('assistant')>🎙</button><button onclick=c('volup')>🔊</button></div>"
                + "<div class=s>وضع القيادة</div><div class=g><button style='background:#16a34a' onclick=c('eco')>ECO</button><button onclick=c('normal')>NORMAL</button><button style='background:#dc2626' onclick=c('sport')>SPORT</button></div>"
                + "<div class=s>الكاميرا</div><div class=g><button onclick=c('camera')>📷 افتح الكاميرا على الشاشة</button></div>"
                + "<div id=msg></div><div id=rec></div>"
                + "<script>var T='" + t + "';function c(x){fetch('/cmd?t='+T+'&c='+x).then(r=>r.text()).then(m=>{document.getElementById('msg').textContent=m})}"
                + "function u(){fetch('/status?t='+T).then(r=>r.json()).then(d=>{sp.textContent=d.speed==null?'—':d.speed;so.textContent=d.soc==null?'—':d.soc+'%';ra.textContent=d.range==null?'—':d.range;"
                + "if(d.rec&&!window.L){window.L=1;fetch('/rec?t='+T).then(r=>r.json()).then(l=>{rec.innerHTML='<div class=s>تسجيلات الطريق</div><ul>'+l.map(v=>'<li><a href=\"/rec/'+v.id+'?t='+T+'\">'+v.name+' ('+v.mb+' MB)</a></li>').join('')+'</ul>'})}})}"
                + "setInterval(u,1500);u()</script></body></html>";
    }
}
