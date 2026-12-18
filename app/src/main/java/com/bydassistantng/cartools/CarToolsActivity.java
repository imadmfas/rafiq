package com.bydassistantng.cartools;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

public class CarToolsActivity extends Activity {

    static final int PORT = 8765;
    static volatile String report = "";
    static final StringBuilder actionLog = new StringBuilder();

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status;
    private TextView body;
    private Button explore;
    private static ServerSocket server;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 1);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 22, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("أدوات السيارة — فحص ومنح الصلاحيات");
        title.setTextSize(26);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(12), 0, dp(12));
        Button scan = button("١. افحص السيارة");
        Button serve = button("٢. أرسل التقرير إلى الهاتف");
        explore = button("٣. مستكشف الأوامر");
        explore.setEnabled(false);
        row.addView(scan, weight());
        row.addView(serve, weight());
        row.addView(explore, weight());
        root.addView(row);

        Button setup = button("تهيئة التحكم بالسيارة");
        root.addView(setup);
        setup.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));

        status = new TextView(this);
        status.setTextSize(18);
        status.setTextColor(Color.rgb(140, 220, 200));
        status.setText("اضغط «افحص السيارة» والسيارة في وضع التشغيل ومتوقفة.");
        root.addView(status);

        ScrollView sv = new ScrollView(this);
        body = new TextView(this);
        body.setTextSize(13);
        body.setTextColor(Color.rgb(210, 220, 225));
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextDirection(View.TEXT_DIRECTION_LTR);
        body.setGravity(Gravity.LEFT);
        body.setTextIsSelectable(true);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        scan.setOnClickListener(v -> runProbe(scan));
        serve.setOnClickListener(v -> startServer());
        explore.setOnClickListener(v -> startActivity(new Intent(this, ExplorerActivity.class)));
    }

    private void runProbe(Button scan) {
        scan.setEnabled(false);
        status.setText("جارٍ الفحص…");
        new Thread(() -> {
            String r;
            try {
                r = Probe.run(getApplicationContext());
            } catch (Throwable t) {
                r = "PROBE CRASHED: " + android.util.Log.getStackTraceString(t);
            }
            report = r;
            final String saved = save(r);
            final String shown = r.length() > 60000 ? r.substring(0, 60000) + "\n… (التقرير الكامل في الملف)" : r;
            ui.post(() -> {
                body.setText(shown);
                status.setText("اكتمل الفحص: " + Probe.CLASSES.size() + " صنفًا من واجهات BYD.\nحُفظ في: " + saved);
                scan.setEnabled(true);
                explore.setEnabled(!Probe.CLASSES.isEmpty());
            });
        }, "probe").start();
    }

    /** Full text = probe report + everything done in the explorer. */
    static String fullReport() {
        synchronized (actionLog) {
            return report + "\n##### EXPLORER LOG\n" + actionLog;
        }
    }

    private String save(String text) {
        String name = "rafiq-report-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
        File[] targets = {
                new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name),
                new File(getExternalFilesDir(null), name),
                new File(getFilesDir(), name)
        };
        for (File f : targets) {
            try {
                File dir = f.getParentFile();
                if (dir != null) dir.mkdirs();
                FileOutputStream o = new FileOutputStream(f);
                o.write(text.getBytes("UTF-8"));
                o.close();
                return f.getAbsolutePath();
            } catch (Throwable ignored) { }
        }
        return "(تعذّر الحفظ)";
    }

    private void startServer() {
        if (report.isEmpty()) {
            status.setText("نفّذ الفحص أولًا.");
            return;
        }
        if (server == null) {
            new Thread(() -> {
                try {
                    server = new ServerSocket(PORT);
                    while (true) {
                        final Socket s = server.accept();
                        new Thread(() -> serve(s)).start();
                    }
                } catch (Throwable t) {
                    server = null;
                    ui.post(() -> status.setText("تعذّر تشغيل الخادم: " + t));
                }
            }, "http").start();
        }
        StringBuilder sb = new StringBuilder("صِل الهاتف بالشبكة نفسها (نقطة اتصال السيارة أو الهاتف) وافتح في متصفحه:\n");
        boolean any = false;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address) {
                        sb.append("http://").append(a.getHostAddress()).append(':').append(PORT).append("/   (").append(ni.getName()).append(")\n");
                        any = true;
                    }
                }
            }
        } catch (Throwable ignored) { }
        if (!any) sb.append("لا يوجد اتصال شبكي حاليًّا؛ التقرير محفوظ في مجلد التنزيلات ويمكن نقله بذاكرة USB.");
        status.setText(sb.toString());
    }

    private static void serve(Socket s) {
        try {
            s.setSoTimeout(5000);
            s.getInputStream().read(new byte[2048]);
            byte[] data = fullReport().getBytes("UTF-8");
            OutputStream o = s.getOutputStream();
            o.write(("HTTP/1.0 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\n"
                    + "Content-Disposition: attachment; filename=\"rafiq-report.txt\"\r\n"
                    + "Content-Length: " + data.length + "\r\n\r\n").getBytes("US-ASCII"));
            o.write(data);
            o.flush();
        } catch (Throwable ignored) {
        } finally {
            try { s.close(); } catch (Throwable ignored) { }
        }
    }

    private Button button(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setTextSize(20);
        b.setAllCaps(false);
        b.setMinHeight(dp(72));
        return b;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        return lp;
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
