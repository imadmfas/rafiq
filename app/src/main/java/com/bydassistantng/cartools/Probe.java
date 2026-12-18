package com.bydassistantng.cartools;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.DisplayMetrics;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Discovers what the head unit actually offers: BYD framework classes, their
 * methods and constants, current readable values, and which permissions the
 * system granted. Read-only: it only calls zero-argument getters.
 */
public final class Probe {

    /** className -> live device instance (null when getInstance failed). */
    public static final Map<String, Object> DEVICES = new LinkedHashMap<>();
    public static final List<String> CLASSES = new ArrayList<>();

    private static final String PREFIX = "android.hardware.bydauto";

    /** Module names used to guess class names when the framework jars cannot be read. */
    private static final String[] MODULES = {
            "ac:Ac", "adas:ADAS", "audio:Audio", "aux:Aux", "bigdata:BigData", "bluetooth:Bluetooth",
            "bodywork:Bodywork", "charging:Charging", "collision:Collision", "doorlock:DoorLock",
            "dtc:Dtc", "energy:Energy", "engine:Engine", "funcnotice:FuncNotice", "gb:GB",
            "gearbox:Gearbox", "instrument:Instrument", "light:Light", "location:Location",
            "motor:Motor", "mqtt:Mqtt", "multimedia:Multimedia", "ota:Ota", "panorama:Panorama",
            "phone:Phone", "pm2p5:PM2p5", "power:Power", "qcfs:Qcfs", "radar:Radar", "radio:Radio",
            "rearviewmirror:RearViewMirror", "reminder:Reminder", "rescue:Rescue",
            "safetybelt:SafetyBelt", "security:Security", "sensor:Sensor", "setting:Setting",
            "signal:Signal", "special:Special", "speed:Speed", "statistic:Statistic", "test:Test",
            "time:Time", "tyre:Tyre", "vehicledata:VehicleData", "version:Version", "video:Video",
            "wiper:Wiper", "yun:Yun"
    };

    private Probe() {}

    public static String run(Context ctx) {
        StringBuilder sb = new StringBuilder(1 << 16);
        sb.append("=== Rafiq probe report v0.1.0 ===\n");
        section(sb, "DEVICE");
        kv(sb, "MANUFACTURER", Build.MANUFACTURER);
        kv(sb, "BRAND", Build.BRAND);
        kv(sb, "MODEL", Build.MODEL);
        kv(sb, "DEVICE", Build.DEVICE);
        kv(sb, "PRODUCT", Build.PRODUCT);
        kv(sb, "HARDWARE", Build.HARDWARE);
        kv(sb, "BOARD", Build.BOARD);
        kv(sb, "DISPLAY", Build.DISPLAY);
        kv(sb, "FINGERPRINT", Build.FINGERPRINT);
        kv(sb, "ANDROID", Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");
        kv(sb, "ABIS", Arrays.toString(Build.SUPPORTED_ABIS));
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        kv(sb, "SCREEN", dm.widthPixels + "x" + dm.heightPixels + " dpi=" + dm.densityDpi);

        section(sb, "SYSTEM PROPERTIES (filtered)");
        for (String line : exec("getprop")) {
            String l = line.toLowerCase();
            if (l.contains("byd") || l.contains("dilink") || l.contains("ro.build.") || l.contains("ro.product.")
                    || l.contains("ro.board") || l.contains("ro.hardware") || l.contains("adb")
                    || l.contains("ro.vendor.build") || l.contains("persist.sys.language")) {
                sb.append(line).append('\n');
            }
        }

        section(sb, "PERMISSIONS");
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), PackageManager.GET_PERMISSIONS);
            int granted = 0;
            List<String> denied = new ArrayList<>();
            if (pi.requestedPermissions != null) {
                for (int i = 0; i < pi.requestedPermissions.length; i++) {
                    boolean g = (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                    if (g) granted++; else denied.add(pi.requestedPermissions[i]);
                }
                kv(sb, "requested", String.valueOf(pi.requestedPermissions.length));
            }
            kv(sb, "granted", String.valueOf(granted));
            kv(sb, "not granted", String.valueOf(denied.size()));
            for (String d : denied) sb.append("  - ").append(d).append('\n');
        } catch (Throwable t) {
            sb.append("error: ").append(t).append('\n');
        }

        section(sb, "BYD-RELATED PACKAGES");
        try {
            List<PackageInfo> pkgs = ctx.getPackageManager().getInstalledPackages(0);
            List<String> names = new ArrayList<>();
            for (PackageInfo p : pkgs) {
                String n = p.packageName.toLowerCase();
                if (n.contains("byd") || n.contains("dilink") || n.contains("voice") || n.contains("launcher")) {
                    names.add(p.packageName + "  v" + p.versionName);
                }
            }
            Collections.sort(names);
            for (String n : names) sb.append(n).append('\n');
            kv(sb, "total packages", String.valueOf(pkgs.size()));
        } catch (Throwable t) {
            sb.append("error: ").append(t).append('\n');
        }

        section(sb, "FRAMEWORK CLASS DISCOVERY");
        TreeSet<String> found = new TreeSet<>();
        scanFrameworkJars(sb, found);
        int fromJars = found.size();
        for (String m : MODULES) {
            String[] p = m.split(":");
            String c = PREFIX + "." + p[0] + ".BYDAuto" + p[1] + "Device";
            if (exists(c)) found.add(c);
        }
        kv(sb, "classes from jars", String.valueOf(fromJars));
        kv(sb, "classes total (with guesses)", String.valueOf(found.size()));

        CLASSES.clear();
        DEVICES.clear();
        List<String> deviceClasses = new ArrayList<>();
        for (String c : found) {
            if (c.contains("$")) continue;
            if (c.endsWith("Device") || c.endsWith("Manager")) deviceClasses.add(c);
        }
        sb.append("\nAll discovered names:\n");
        for (String c : found) sb.append("  ").append(c).append('\n');

        for (String cn : deviceClasses) {
            section(sb, "CLASS " + cn);
            Class<?> cls;
            try {
                cls = Class.forName(cn);
            } catch (Throwable t) {
                sb.append("load failed: ").append(t).append('\n');
                continue;
            }
            CLASSES.add(cn);
            Object inst = instance(cls, ctx, sb);
            DEVICES.put(cn, inst);

            sb.append("-- constants\n");
            try {
                Field[] fs = cls.getFields();
                Arrays.sort(fs, new Comparator<Field>() {
                    public int compare(Field a, Field b) { return a.getName().compareTo(b.getName()); }
                });
                for (Field f : fs) {
                    if (!Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        sb.append("  ").append(f.getName()).append(" = ").append(String.valueOf(f.get(null))).append('\n');
                    } catch (Throwable ignored) { }
                }
            } catch (Throwable t) {
                sb.append("  error: ").append(t).append('\n');
            }

            sb.append("-- methods\n");
            for (Method m : sortedMethods(cls)) {
                sb.append("  ").append(signature(m));
                if (inst != null && isSafeGetter(m)) {
                    try {
                        Object v = m.invoke(inst);
                        sb.append("  => ").append(valueToString(v));
                    } catch (InvocationTargetException e) {
                        sb.append("  => THROWS ").append(String.valueOf(e.getCause()));
                    } catch (Throwable t) {
                        sb.append("  => ERROR ").append(t);
                    }
                }
                sb.append('\n');
            }
        }
        sb.append("\n=== end of report ===\n");
        return sb.toString();
    }

    public static List<Method> sortedMethods(Class<?> cls) {
        List<Method> out = new ArrayList<>();
        try {
            for (Method m : cls.getMethods()) {
                if (m.getDeclaringClass() == Object.class) continue;
                out.add(m);
            }
        } catch (Throwable ignored) { }
        Collections.sort(out, new Comparator<Method>() {
            public int compare(Method a, Method b) { return signature(a).compareTo(signature(b)); }
        });
        return out;
    }

    public static String signature(Method m) {
        StringBuilder s = new StringBuilder();
        if (Modifier.isStatic(m.getModifiers())) s.append("static ");
        s.append(m.getReturnType().getSimpleName()).append(' ').append(m.getName()).append('(');
        Class<?>[] ps = m.getParameterTypes();
        for (int i = 0; i < ps.length; i++) {
            if (i > 0) s.append(", ");
            s.append(ps[i].getSimpleName());
        }
        return s.append(')').toString();
    }

    public static boolean isSafeGetter(Method m) {
        if (Modifier.isStatic(m.getModifiers())) return false;
        if (m.getParameterTypes().length != 0) return false;
        String n = m.getName();
        if (!(n.startsWith("get") || n.startsWith("is") || n.startsWith("has"))) return false;
        Class<?> r = m.getReturnType();
        return r.isPrimitive() && r != void.class || r == String.class || r.isArray();
    }

    public static String valueToString(Object v) {
        if (v == null) return "null";
        if (v instanceof int[]) return Arrays.toString((int[]) v);
        if (v instanceof double[]) return Arrays.toString((double[]) v);
        if (v instanceof float[]) return Arrays.toString((float[]) v);
        if (v instanceof byte[]) return Arrays.toString((byte[]) v);
        if (v instanceof long[]) return Arrays.toString((long[]) v);
        if (v instanceof boolean[]) return Arrays.toString((boolean[]) v);
        if (v instanceof Object[]) return Arrays.toString((Object[]) v);
        return String.valueOf(v);
    }

    private static Object instance(Class<?> cls, Context ctx, StringBuilder sb) {
        try {
            Method gi = cls.getMethod("getInstance", Context.class);
            Object o = gi.invoke(null, ctx.getApplicationContext());
            sb.append("getInstance(Context): ").append(o == null ? "null" : "OK").append('\n');
            return o;
        } catch (NoSuchMethodException e) {
            sb.append("getInstance(Context): not present\n");
        } catch (InvocationTargetException e) {
            sb.append("getInstance(Context) THROWS ").append(String.valueOf(e.getCause())).append('\n');
        } catch (Throwable t) {
            sb.append("getInstance(Context) ERROR ").append(t).append('\n');
        }
        return null;
    }

    private static boolean exists(String cn) {
        try {
            Class.forName(cn);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static void scanFrameworkJars(StringBuilder sb, TreeSet<String> found) {
        TreeSet<String> jars = new TreeSet<>();
        String bcp = System.getenv("BOOTCLASSPATH");
        if (bcp != null) jars.addAll(Arrays.asList(bcp.split(":")));
        String sscp = System.getenv("SYSTEMSERVERCLASSPATH");
        if (sscp != null) jars.addAll(Arrays.asList(sscp.split(":")));
        for (String dir : new String[]{"/system/framework", "/system_ext/framework", "/vendor/framework", "/product/framework"}) {
            File[] fs = new File(dir).listFiles();
            if (fs == null) continue;
            for (File f : fs) if (f.getName().endsWith(".jar")) jars.add(f.getAbsolutePath());
        }
        for (String jar : jars) {
            if (jar.isEmpty()) continue;
            int n = 0;
            String err = null;
            try {
                dalvik.system.DexFile df = new dalvik.system.DexFile(jar);
                Enumeration<String> e = df.entries();
                while (e.hasMoreElements()) {
                    String c = e.nextElement();
                    if (c.startsWith(PREFIX) || c.toLowerCase().contains(".byd")) {
                        found.add(c);
                        n++;
                    }
                }
            } catch (Throwable t) {
                err = t.getClass().getSimpleName();
            }
            if (n > 0 || jar.toLowerCase().contains("byd")) {
                sb.append(jar).append(" : ").append(n).append(err == null ? "" : " (" + err + ")").append('\n');
            }
        }
        kv(sb, "jars scanned", String.valueOf(jars.size()));
    }

    public static List<String> exec(String cmd) {
        List<String> out = new ArrayList<>();
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd});
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) out.add(line);
            r.close();
            p.waitFor();
        } catch (Throwable t) {
            out.add("exec failed: " + t);
        }
        return out;
    }

    private static void section(StringBuilder sb, String title) {
        sb.append("\n##### ").append(title).append('\n');
    }

    private static void kv(StringBuilder sb, String k, String v) {
        sb.append(k).append(": ").append(v).append('\n');
    }
}
