package com.bydassistantng.features;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Locale;

/**
 * خدمة التحكّم بالمكيف — an Accessibility service that controls the car by operating
 * its OWN on-screen climate UI (the same sanctioned path SmartBYD uses): it can
 * capture the current screen's node tree to learn the controls, then tap a control
 * by its text/description or by screen coordinates. The user enables it themselves
 * in Accessibility settings; it does nothing until then and holds no car permission.
 */
public class ClimateAccessibilityService extends AccessibilityService {

    public static ClimateAccessibilityService instance;

    @Override public void onServiceConnected() { super.onServiceConnected(); instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }

    private long lastKeyMs;

    /** Capture the steering-wheel voice/mic key and start the AC voice command, like SmartBYD. */
    @Override public boolean onKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        int k = event.getKeyCode();
        // Diagnostic: remember the last hardware key we saw, so we can learn the steering button's code.
        try (java.io.FileWriter w = new java.io.FileWriter(new File(getFilesDir(), "last_key.txt"))) {
            w.write("keycode=" + k + " (" + KeyEvent.keyCodeToString(k) + ")");
        } catch (Throwable ignored) {}
        boolean voiceKey = k == 304                                // KEYCODE_AUTO_MEDIA_VOICE — this BYD's wheel voice button
                || k == KeyEvent.KEYCODE_VOICE_ASSIST              // 231
                || k == KeyEvent.KEYCODE_HEADSETHOOK              // 79
                || k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE         // 85
                || k == KeyEvent.KEYCODE_SEARCH;                  // 84
        if (!voiceKey) return false;
        long now = System.currentTimeMillis();
        if (now - lastKeyMs < 1500) return true;   // debounce repeats
        lastKeyMs = now;
        try {
            Intent i = new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_VOICE_NOW);
            startService(i);
        } catch (Throwable ignored) {}
        return true;  // consume so the system assistant doesn't also open
    }

    /** Dump the active window's interactive node tree to a file, for mapping the climate controls. */
    public String captureTree() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return null;
        StringBuilder sb = new StringBuilder();
        sb.append("# التقاط واجهة: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new java.util.Date())).append("\n");
        sb.append("# package: ").append(root.getPackageName()).append("\n\n");
        walk(root, 0, sb);
        try {
            File dir = getExternalFilesDir("capture");
            if (dir != null && !dir.exists()) dir.mkdirs();
            File f = new File(dir, "climate_" + System.currentTimeMillis() + ".txt");
            try (FileWriter w = new FileWriter(f)) { w.write(sb.toString()); }
            return f.getAbsolutePath();
        } catch (Exception ex) { return null; }
    }

    /** Dump EVERY node (even id-less, text-less ones) with class, clickable flag and bounds. */
    private void walkFull(AccessibilityNodeInfo n, int depth, StringBuilder sb) {
        if (n == null) return;
        CharSequence txt = n.getText(), desc = n.getContentDescription(), cls = n.getClassName();
        String id = n.getViewIdResourceName();
        Rect r = new Rect(); n.getBoundsInScreen(r);
        for (int i = 0; i < depth; i++) sb.append("  ");
        if (n.isClickable()) sb.append("[زر] ");
        String c = cls != null ? cls.toString() : "?";
        sb.append(c.substring(c.lastIndexOf('.') + 1));
        if (id != null) sb.append(" id=").append(id);
        if (txt != null && txt.length() > 0) sb.append(" نص=\"").append(txt).append("\"");
        if (desc != null && desc.length() > 0) sb.append(" وصف=\"").append(desc).append("\"");
        sb.append(" @[").append(r.left).append(",").append(r.top).append("-").append(r.right).append(",").append(r.bottom).append("]\n");
        for (int i = 0; i < n.getChildCount(); i++) walkFull(n.getChild(i), depth + 1, sb);
    }

    private void walk(AccessibilityNodeInfo n, int depth, StringBuilder sb) {
        if (n == null) return;
        CharSequence txt = n.getText(), desc = n.getContentDescription();
        String id = n.getViewIdResourceName();
        boolean clickable = n.isClickable();
        if ((txt != null && txt.length() > 0) || (desc != null && desc.length() > 0) || id != null || clickable) {
            Rect r = new Rect(); n.getBoundsInScreen(r);
            for (int i = 0; i < depth; i++) sb.append("  ");
            sb.append(clickable ? "[زر] " : "");
            if (txt != null && txt.length() > 0) sb.append("نص=\"").append(txt).append("\" ");
            if (desc != null && desc.length() > 0) sb.append("وصف=\"").append(desc).append("\" ");
            if (id != null) sb.append("id=").append(id).append(" ");
            sb.append("@[").append(r.centerX()).append(",").append(r.centerY()).append("]\n");
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), depth + 1, sb);
    }

    /** Find a clickable node whose text or description contains the label and click it. */
    public boolean tapByText(String label) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        AccessibilityNodeInfo hit = findByText(root, label);
        if (hit == null) return false;
        AccessibilityNodeInfo clickable = hit;
        while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
        if (clickable != null) return clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        Rect r = new Rect(); hit.getBoundsInScreen(r);
        return tapAt(r.centerX(), r.centerY());
    }

    private AccessibilityNodeInfo findByText(AccessibilityNodeInfo n, String label) {
        if (n == null) return null;
        CharSequence t = n.getText(), d = n.getContentDescription();
        if ((t != null && t.toString().contains(label)) || (d != null && d.toString().contains(label))) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo r = findByText(n.getChild(i), label);
            if (r != null) return r;
        }
        return null;
    }

    /** Roots of every window the service can see (active app + overlays/popups such as the
     *  climate quick-panel), so controls can be tapped wherever they live. */
    private java.util.List<AccessibilityNodeInfo> allRoots() {
        java.util.List<AccessibilityNodeInfo> roots = new java.util.ArrayList<>();
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> ws = getWindows();
            if (ws != null) for (android.view.accessibility.AccessibilityWindowInfo w : ws) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null) roots.add(r);
            }
        } catch (Throwable ignored) {}
        AccessibilityNodeInfo active = getRootInActiveWindow();
        if (active != null && !roots.contains(active)) roots.add(active);
        return roots;
    }

    /** Find a node by its resource id across ALL windows and tap it. Searching every window lets
     *  us hit the climate quick-panel overlay without bringing the full climate app to the front. */
    public boolean tapByViewId(String viewId) {
        for (AccessibilityNodeInfo root : allRoots()) {
            java.util.List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByViewId(viewId);
            if (list == null || list.isEmpty()) continue;
            AccessibilityNodeInfo n = list.get(0);
            AccessibilityNodeInfo c = n;
            while (c != null && !c.isClickable()) c = c.getParent();
            if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            Rect r = new Rect(); n.getBoundsInScreen(r);
            if (r.width() != 0 || r.height() != 0) return tapAt(r.centerX(), r.centerY());
        }
        return false;
    }

    /** True if any visible window (app or popup) contains this view id — i.e. the control is tappable now. */
    public boolean viewIdPresent(String viewId) {
        for (AccessibilityNodeInfo root : allRoots()) {
            java.util.List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByViewId(viewId);
            if (list != null && !list.isEmpty()) return true;
        }
        return false;
    }

    /** Dump EVERY window (app + overlays) with its package and clickable ids — reveals the climate
     *  quick-panel so we can target it. Bring up the panel (press a physical AC/temp button) first. */
    public String captureAllWindows() {
        StringBuilder sb = new StringBuilder();
        sb.append("# التقاط كل النوافذ: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new java.util.Date())).append("\n\n");
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> ws = getWindows();
            if (ws == null || ws.isEmpty()) sb.append("(لا نوافذ)\n");
            else for (android.view.accessibility.AccessibilityWindowInfo w : ws) {
                AccessibilityNodeInfo r = w.getRoot();
                sb.append("=== نافذة: type=").append(w.getType()).append(" layer=").append(w.getLayer())
                  .append(" package=").append(r != null ? r.getPackageName() : "-").append(" ===\n");
                if (r != null) walkFull(r, 1, sb);   // every node (class + bounds), to catch id-less arrows
                sb.append("\n");
            }
        } catch (Throwable t) { sb.append("خطأ: ").append(t).append("\n"); }
        try {
            File dir = getExternalFilesDir("capture");
            if (dir != null && !dir.exists()) dir.mkdirs();
            File f = new File(dir, "windows_" + System.currentTimeMillis() + ".txt");
            try (FileWriter wr = new FileWriter(f)) { wr.write(sb.toString()); }
            return f.getAbsolutePath();
        } catch (Exception ex) { return null; }
    }

    /** Text shown in the nav-bar temperature button ("OFF" or e.g. "30"). Public for feedback. */
    public String readNavTemp(String side) { return navTempText(side); }
    private String navTempText(String side) {
        // Recursive walk across every window — the same approach captureAllWindows uses successfully.
        // findAccessibilityNodeInfosByViewId can return empty on other-app windows, so don't rely on it.
        String id = "com.android.systemui:id/" + side + "_temperature_text";
        for (AccessibilityNodeInfo root : allRoots()) {
            String t = findTextByViewId(root, id);
            if (t != null) return t;
        }
        return null;
    }
    private String findTextByViewId(AccessibilityNodeInfo n, String id) {
        if (n == null) return null;
        if (id.equals(n.getViewIdResourceName()) && n.getText() != null) return n.getText().toString();
        for (int i = 0; i < n.getChildCount(); i++) {
            String r = findTextByViewId(n.getChild(i), id);
            if (r != null) return r;
        }
        return null;
    }

    /** Diagnostic (worker thread, run on Waze where nav-temp is readable): tap a series of candidate
     *  x-positions for the temperature-UP arrow and read the resulting temperature after each, to find
     *  the x that actually moves it. Writes the results to capture/ac_log.txt. */
    /** READ-ONLY probe: is a local ADB port open on this head unit, and are direct-control classes
     *  present? Opens a TCP socket (sends nothing) and checks class existence by reflection. Changes
     *  nothing on the car. Writes results to capture/ac_log.txt. */
    public String probeDirectChannel() {
        StringBuilder sb = new StringBuilder();
        sb.append("# فحص قناة التحكم المباشر " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date()) + "\n");
        int[] ports = {5555, 5037, 5565, 5559, 5556};
        for (int p : ports) {
            long t0 = System.currentTimeMillis();
            String res;
            java.net.Socket sock = new java.net.Socket();
            try {
                sock.connect(new java.net.InetSocketAddress("127.0.0.1", p), 1200);
                res = "مفتوح (open)";
            } catch (Exception e) {
                res = "مغلق/لا استجابة: " + e.getClass().getSimpleName();
            } finally { try { sock.close(); } catch (Exception ignored) {} }
            sb.append("127.0.0.1:" + p + "  " + res + "  (" + (System.currentTimeMillis() - t0) + "ms)\n");
        }
        String[] classes = {
            "android.car.Car", "android.car.hardware.property.CarPropertyManager",
            "android.bydauto.BYDAutoManager", "com.byd.auto.BYDAutoListenerProxy",
            "android.bydauto.aircondition.BYDAutoAirConditionManager", "com.byd.BYDAutoDevice"
        };
        for (String c : classes) {
            boolean has; try { Class.forName(c); has = true; } catch (Throwable t) { has = false; }
            sb.append("class " + c + " = " + has + "\n");
        }
        try {
            File dir = getExternalFilesDir("capture");
            if (dir != null && !dir.exists()) dir.mkdirs();
            if (dir != null) try (FileWriter w = new FileWriter(new File(dir, "ac_log.txt"), true)) { w.write(sb.toString()); }
        } catch (Exception ignored) {}
        return sb.toString();
    }

    public String sweepTempArrow() {
        int[] xs = {250, 262, 274, 286, 298, 310, 322, 334, 346, 358};   // fine hunt for the RAISE arrow
        int[] ys = {600};
        StringBuilder sb = new StringBuilder();
        sb.append("# فحص سهم الحرارة " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new java.util.Date()) + "\n");
        for (int y : ys) {
            for (int x : xs) {
                tapByViewId("com.android.systemui:id/left_temperature_layout");   // summon bar
                sleep(550);
                String before = navTempText("left");
                boolean t = tapAt(x, y);
                sleep(650);
                String after = navTempText("left");
                sb.append("x=" + x + " y=" + y + " tapped=" + t + "  " + before + " → " + after + "\n");
                sleep(300);
            }
        }
        try {
            File dir = getExternalFilesDir("capture");
            if (dir != null && !dir.exists()) dir.mkdirs();
            if (dir != null) try (FileWriter w = new FileWriter(new File(dir, "ac_log.txt"), true)) { w.write(sb.toString()); }
        } catch (Exception ignored) {}
        return sb.toString();
    }

    /** Diagnostic (runs on a worker thread): summon the climate quick-bar, make sure the AC is ON so
     *  the temperature stepper is shown, then capture every window — reveals the temp +/- controls. */
    public String probeNavTemp(String side) {
        tapByViewId("com.android.systemui:id/" + side + "_temperature_layout");   // summon the bar
        sleep(700);
        String t = navTempText(side);
        if (t == null || t.trim().isEmpty() || t.toUpperCase().contains("OFF")) {
            tapByViewId("android:id/ac_bar_ac_state_layout_id");                   // turn AC on
            sleep(1300);
            tapByViewId("com.android.systemui:id/" + side + "_temperature_layout"); // re-summon (now with temp)
            sleep(700);
        }
        return captureAllWindows();
    }
    private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

    /** Package name of the active window (to know if the climate screen is in front). */
    public String activePackage() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        return root != null && root.getPackageName() != null ? root.getPackageName().toString() : null;
    }

    /** Tap at absolute screen coordinates via a dispatched gesture. */
    public boolean tapAt(int x, int y) {
        Path p = new Path(); p.moveTo(x, y);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build();
        return dispatchGesture(g, null, null);
    }
}
