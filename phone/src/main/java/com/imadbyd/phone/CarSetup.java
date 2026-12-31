package com.imadbyd.phone;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

/** What the cable is for: gives the car's app, once, what it cannot take by itself, checks that it took, and writes down what was seen. */
final class CarSetup {
    static final String[] APPS = {"com.bydassistantng.mosul.dev", "com.bydassistantng.mosul"};
    private static final String CLIMATE = "com.bydassistantng.features.ClimateAccessibilityService", WHEEL = "com.bydassistantng.service.WheelKeyService";
    private static final int WAIT = 20_000;

    /** The app is not on the car. */
    static final class NoApp extends IOException { NoApp() { super("no app"); } }

    boolean settings, logs, climate;
    final StringBuilder report = new StringBuilder();

    boolean done() { return settings && climate; }

    void run(Adb adb, boolean leaveOpen) throws IOException {
        String app = null;
        for (String a : APPS) if (app == null && adb.shell("pm path " + a, WAIT).contains("package:")) app = a;
        note("car", adb.shell("getprop ro.vehicle.type; getprop ro.build.version.release; getprop ro.product.model", WAIT));
        if (app == null) throw new NoApp();
        note("app", app + " " + adb.shell("dumpsys package " + app + " | grep -m1 versionName", WAIT));

        // The app is stopped by the system when READ_LOGS is given, so the services are switched on after it.
        note("grant", adb.shell("pm grant " + app + " android.permission.WRITE_SECURE_SETTINGS 2>&1; pm grant " + app + " android.permission.READ_LOGS 2>&1; "
                + "appops set " + app + " SYSTEM_ALERT_WINDOW allow 2>&1; dumpsys deviceidle whitelist +" + app + " 2>&1", WAIT));
        String given = adb.shell("dumpsys package " + app + " | grep -E 'WRITE_SECURE_SETTINGS|READ_LOGS'", WAIT);
        settings = given.matches("(?s).*WRITE_SECURE_SETTINGS: granted=true.*");
        logs = given.matches("(?s).*READ_LOGS: granted=true.*");
        note("given", given);

        // Whatever else is on the list stays on it.
        Set<String> on = new LinkedHashSet<>();
        for (String s : adb.shell("settings get secure enabled_accessibility_services", WAIT).trim().split(":")) {
            String c = s.trim();
            if (c.matches("[\\w.]+/[\\w.$]+") && !c.startsWith(app + "/")) on.add(c);
        }
        String others = join(on);
        // Taken off and put on again: the system starts a service when the list changes.
        adb.shell("settings put secure enabled_accessibility_services '" + others + "'", WAIT);
        on.add(app + "/" + WHEEL);
        on.add(app + "/" + CLIMATE);
        adb.shell("settings put secure enabled_accessibility_services '" + join(on) + "'; settings put secure accessibility_enabled 1", WAIT);
        adb.shell("monkey -p " + app + " -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 4", WAIT);
        String now = adb.shell("settings get secure enabled_accessibility_services; dumpsys accessibility | grep 'label=' | head -12", WAIT);
        climate = now.contains("ClimateAccessibilityService");
        note("services", now);

        // The car's own lines about speed, battery and gear, without its number plate or VIN: what the app will read there.
        Set<String> kinds = new LinkedHashSet<>();
        StringBuilder lines = new StringBuilder();
        for (String l : adb.shell("logcat -d -v brief | grep BYDAuto | tail -n 4000", 40_000).split("\n"))
            if (l.trim().length() > 0 && !l.matches("(?i).*(vin|plate|phone|account|location).*") && kinds.size() < 90 && kinds.add(l.replaceAll("\\( *\\d+\\)", "").replaceAll("-?\\d+(\\.\\d+)?", "#"))) lines.append(l.trim(), 0, Math.min(160, l.trim().length())).append('\n');
        note("log lines", lines.toString());

        if (leaveOpen) {
            String t;
            try { t = adb.service("tcpip:5555", 5_000); } catch (IOException e) { t = "the cable was let go, as expected"; }
            note("tcpip", t);
        }
    }

    private static String join(Set<String> all) {
        StringBuilder s = new StringBuilder();
        for (String x : all) s.append(s.length() > 0 ? ":" : "").append(x);
        return s.toString();
    }

    private void note(String what, String said) { report.append("## ").append(what).append('\n').append(said.trim()).append("\n\n"); }
}
