package com.bydassistantng.cartools;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Read-only diagnostics shared by the setup and grant screens: where ADB is
 * actually listening (never assume 5555), and the live state of the switches a
 * non-expert needs to flip. Nothing here signs in or drives the car.
 */
public final class Diag {

    private static final int A_CNXN = 0x4e584e43;
    private static final int A_AUTH = 0x48545541;

    private Diag() {}

    /** An ADB endpoint found by scanning. */
    public static final class Endpoint {
        public final String host;
        public final int port;
        public final String state; // "adbd", "open", "closed"
        Endpoint(String h, int p, String s) { host = h; port = p; state = s; }
        public boolean isAdb() { return "adbd".equals(state); }
        public String toString() { return host + ":" + port + " -> " + state; }
    }

    /** TCP ports to probe: those named in properties, then the usual range. */
    public static List<Integer> candidatePorts() {
        Set<Integer> ports = new LinkedHashSet<>();
        for (String key : new String[]{
                "service.adb.tcp.port", "persist.adb.tcp.port",
                "persist.sys.adb.tcp.port", "persist.sys.adb.wiress.port"}) {
            int p = propInt(key);
            if (p > 0) ports.add(p);
        }
        ports.add(5555);
        for (int p = 5555; p <= 5565; p++) ports.add(p); // tcpip usually lands here
        ports.add(4444);
        ports.add(5037); // unlikely on device, probed for completeness
        return new ArrayList<>(ports);
    }

    /** Probes every candidate endpoint and returns the report plus the list. */
    public static List<Endpoint> scan(StringBuilder report) {
        List<Endpoint> found = new ArrayList<>();
        report.append("[AdbEndpoints] adb tcp port props: ");
        boolean anyProp = false;
        for (String key : new String[]{"service.adb.tcp.port", "persist.adb.tcp.port",
                "persist.sys.adb.tcp.port", "persist.sys.adb.wiress.port"}) {
            int p = propInt(key);
            if (p > 0) { report.append(key).append('=').append(p).append(' '); anyProp = true; }
        }
        if (!anyProp) report.append("(none set — adbd may be USB-only)");
        report.append('\n');

        for (String host : new String[]{"127.0.0.1", "localhost"}) {
            for (int port : candidatePorts()) {
                Endpoint e = probe(host, port);
                if (!"closed".equals(e.state)) {
                    found.add(e);
                    report.append("  ").append(e).append('\n');
                }
            }
        }
        if (found.isEmpty()) {
            report.append("  no open ADB port found. Wireless ADB is not listening on this unit.\n");
        }
        return found;
    }

    /** Opens a TCP socket, sends one CNXN, and classifies the reply. No auth, no dialog. */
    public static Endpoint probe(String host, int port) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(host, port), 500);
            s.setSoTimeout(1200);
            OutputStream out = s.getOutputStream();
            byte[] payload = "host::\0".getBytes("US-ASCII");
            ByteBuffer h = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
            h.putInt(A_CNXN);
            h.putInt(0x01000001);
            h.putInt(256 * 1024);
            h.putInt(payload.length);
            int sum = 0;
            for (byte b : payload) sum += (b & 0xff);
            h.putInt(sum);
            h.putInt(A_CNXN ^ 0xffffffff);
            out.write(h.array());
            out.write(payload);
            out.flush();
            byte[] head = new byte[4];
            int n = s.getInputStream().read(head);
            if (n >= 4) {
                int cmd = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN).getInt();
                if (cmd == A_AUTH || cmd == A_CNXN) return new Endpoint(host, port, "adbd");
            }
            return new Endpoint(host, port, "open");
        } catch (Exception e) {
            return new Endpoint(host, port, "closed");
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    /** First endpoint that answered as adbd, or null. */
    public static Endpoint firstAdb(List<Endpoint> eps) {
        for (Endpoint e : eps) if (e.isAdb()) return e;
        return null;
    }

    // ---- switch states ----

    public static boolean devOptionsOn(Context ctx) {
        return globalInt(ctx, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) == 1;
    }

    public static boolean usbDebugOn(Context ctx) {
        return globalInt(ctx, Settings.Global.ADB_ENABLED) == 1;
    }

    public static int grantedByd(Context ctx) {
        int n = 0;
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(
                    ctx.getPackageName(), PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions != null) {
                for (int i = 0; i < pi.requestedPermissions.length; i++) {
                    boolean g = (pi.requestedPermissionsFlags[i]
                            & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                    if (g && pi.requestedPermissions[i].contains("BYDAUTO")) n++;
                }
            }
        } catch (Exception ignored) { }
        return n;
    }

    private static int globalInt(Context ctx, String key) {
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), key, 0);
        } catch (Throwable t) {
            return -1;
        }
    }

    public static int propInt(String key) {
        String v = prop(key);
        if (v == null) return -1;
        try {
            return Integer.parseInt(v.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    public static String prop(String key) {
        for (String line : Probe.exec("getprop " + key)) {
            if (line != null && !line.startsWith("exec failed")) return line.trim();
        }
        return null;
    }
}
