package com.bydassistantng.shell;

import android.content.Context;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Live car readings for the home cluster, the statistics page and the floating data bar.
 * Each value is read from the car's own BYD device classes by reflection, trying the
 * method names different DiLink versions use. A value the car refuses or does not have
 * comes back as null, and the screen shows a dash. Nothing is ever written to the car here.
 */
public final class CarData {
    private CarData() {}

    private static final String P = "android.hardware.bydauto.";
    private static final Map<String, Object> DEVICES = new HashMap<>();
    private static final Map<String, Boolean> MISSING = new HashMap<>();

    public static final class Snapshot {
        public Double speed, soc, evRange, fuelRange, fuelPct, rpm, powerKw, lvVolt, odo, instCons, outTemp;
        public Integer gear; // 1 P, 2 R, 3 N, 4 D
        public String driveMode; // "eco", "normal", "sport"...
        public long at;

        public String gearLetter() {
            if (gear == null) return "";
            switch (gear) {
                case 1: return "P";
                case 2: return "R";
                case 3: return "N";
                case 4: return "D";
                default: return "";
            }
        }
    }

    /** The newest readings, from the helper (see CarFeed); on a car that lets the app read by itself, directly. Never waits. */
    public static Snapshot read(Context c) {
        Snapshot fed = CarFeed.latest(c);
        return fed != null ? fed : readDirect(c);
    }

    /** Which device classes could not be used and why, for the log. */
    public static String problems() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : PROBLEMS.entrySet()) b.append(b.length() == 0 ? "" : "; ").append(e.getKey()).append(": ").append(e.getValue());
        return b.length() == 0 ? null : b.toString();
    }

    private static final Map<String, String> PROBLEMS = new java.util.TreeMap<>();

    private static void problem(String what, Throwable t) {
        Throwable r = t;
        while (r.getCause() != null && r.getCause() != r) r = r.getCause();
        String m = r.getClass().getSimpleName() + (r.getMessage() == null ? "" : " " + r.getMessage());
        PROBLEMS.put(what, m.length() > 140 ? m.substring(0, 140) : m);
    }

    /** Reads the car's device classes in this process: the helper's, where the car allows it. */
    public static Snapshot readDirect(Context c) {
        Snapshot s = new Snapshot();
        s.at = System.currentTimeMillis();
        s.speed = range(num(c, "speed.BYDAutoSpeedDevice", "getCurrentSpeed"), 0, 300);
        s.soc = range(num(c, "statistic.BYDAutoStatisticDevice", "getElecPercentageValue", "getSOCBatteryPercentage"), 0, 100);
        if (s.soc == null) s.soc = range(num(c, "energy.BYDAutoEnergyDevice", "getElecPercentageValue", "getBatteryPercent"), 0, 100);
        s.evRange = range(num(c, "statistic.BYDAutoStatisticDevice", "getElecDrivingRangeValue"), 0, 1500);
        s.fuelRange = range(num(c, "statistic.BYDAutoStatisticDevice", "getFuelDrivingRangeValue", "getFuelMileageValue"), 0, 2000);
        s.fuelPct = range(num(c, "statistic.BYDAutoStatisticDevice", "getFuelPercentageValue"), 0, 100);
        s.odo = range(num(c, "statistic.BYDAutoStatisticDevice", "getTotalMileageValue"), 0, 2_000_000);
        s.instCons = range(num(c, "statistic.BYDAutoStatisticDevice", "getInstantFuelConValue", "getLastFuelConPHM"), 0, 60);
        s.rpm = range(num(c, "engine.BYDAutoEngineDevice", "getEngineSpeed"), 0, 8000); // 8191 is the car's "no reading"
        s.powerKw = range(num(c, "engine.BYDAutoEngineDevice", "getEnginePower", "getEnginePowerKw"), -400, 800);
        s.lvVolt = range(num(c, "bodywork.BYDAutoBodyworkDevice", "getBatteryVoltage", "getBatteryPowerVoltage",
                "getLowVoltageBatteryVoltage"), 6, 18);
        if (s.lvVolt == null) s.lvVolt = range(num(c, "power.BYDAutoPowerDevice", "getBatteryVoltage"), 6, 18);
        s.outTemp = range(num(c, "ac.BYDAutoAcDevice", "getTemprature", "getOutTemprature"), -50, 70);
        Double g = num(c, "gearbox.BYDAutoGearboxDevice", "getGearboxAutoModeType");
        if (g != null && g >= 1 && g <= 4) s.gear = g.intValue();
        return s;
    }

    /** Whether the car answered at least one reading (used by the self-check). */
    public static boolean anyLive(Snapshot s) {
        return s.speed != null || s.soc != null || s.gear != null || s.lvVolt != null || s.evRange != null;
    }

    private static Double range(Double v, double lo, double hi) {
        if (v == null || v.isNaN() || v < lo || v > hi) return null;
        return v;
    }

    private static Object device(Context c, String cls) {
        if (DEVICES.containsKey(cls)) return DEVICES.get(cls);
        Object dev = null;
        try {
            Class<?> k = Class.forName(P + cls);
            try {
                dev = k.getMethod("getInstance", Context.class).invoke(null, c.getApplicationContext());
            } catch (NoSuchMethodException e) {
                dev = k.getMethod("getInstance").invoke(null);
            }
        } catch (Throwable t) {
            problem(cls.substring(0, cls.indexOf('.')), t);
        }
        DEVICES.put(cls, dev);
        return dev;
    }

    private static Double num(Context c, String cls, String... methods) {
        Object dev = device(c, cls);
        if (dev == null) return null;
        for (String m : methods) {
            String key = cls + "#" + m;
            if (MISSING.containsKey(key)) continue;
            try {
                Method method = dev.getClass().getMethod(m);
                Object v = method.invoke(dev);
                if (v instanceof Number) return ((Number) v).doubleValue();
            } catch (NoSuchMethodException e) {
                MISSING.put(key, true);
            } catch (Throwable t) {
                problem(cls.substring(0, cls.indexOf('.')) + "." + m, t);
                // refused or failed this time: try the next name
            }
        }
        return null;
    }
}
