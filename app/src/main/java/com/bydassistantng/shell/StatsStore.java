package com.bydassistantng.shell;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * What the statistics page shows over time, kept on the car only: the 12-volt battery's
 * voltage (at start-up and while driving, last 30 days), daily driving totals and the
 * maintenance items with when each was last done.
 */
public final class StatsStore {
    private StatsStore() {}

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("shell_stats", Context.MODE_PRIVATE); }

    private static final long DAY = 24L * 3600_000L;

    // ---------- 12 V battery ----------

    /** Records a voltage reading; kind is "start" or "drive". At most one reading every 20 minutes per kind. */
    public static void logVoltage(Context c, double volts, String kind) {
        SharedPreferences sp = p(c);
        long now = System.currentTimeMillis();
        long last = sp.getLong("lv_last_" + kind, 0);
        if (now - last < 20 * 60_000L) return;
        try {
            JSONArray a = new JSONArray(sp.getString("lv", "[]"));
            JSONArray kept = new JSONArray();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (now - o.getLong("t") < 30 * DAY) kept.put(o);
            }
            kept.put(new JSONObject().put("t", now).put("v", volts).put("k", kind));
            sp.edit().putString("lv", kept.toString()).putLong("lv_last_" + kind, now).apply();
        } catch (Exception ignored) {
        }
    }

    public static List<double[]> voltages(Context c, String kind) {
        List<double[]> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("lv", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (kind == null || kind.equals(o.optString("k"))) out.add(new double[]{o.getLong("t"), o.getDouble("v")});
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** A plain verdict on the 12 V battery from its latest start-up voltage. */
    public static String verdict(double startVolts) {
        if (startVolts >= 12.4) return "سليمة";
        if (startVolts >= 12.0) return "تحتاج متابعة";
        return "ضعيفة — افحصها";
    }

    // ---------- driving ----------

    private static String dayKey() {
        Calendar k = Calendar.getInstance();
        return k.get(Calendar.YEAR) + "-" + k.get(Calendar.DAY_OF_YEAR);
    }

    /** Adds distance (km) and seconds moving to today's totals and remembers the top speed. */
    public static void addDriving(Context c, double km, double seconds, double speed) {
        SharedPreferences sp = p(c);
        String d = dayKey();
        if (!d.equals(sp.getString("day", ""))) {
            sp.edit().putString("day", d).putFloat("day_km", 0).putFloat("day_sec", 0).putFloat("day_max", 0).apply();
        }
        float max = Math.max(sp.getFloat("day_max", 0), (float) speed);
        sp.edit()
                .putFloat("day_km", sp.getFloat("day_km", 0) + (float) km)
                .putFloat("day_sec", sp.getFloat("day_sec", 0) + (float) seconds)
                .putFloat("day_max", max)
                .putFloat("all_km", sp.getFloat("all_km", 0) + (float) km)
                .putFloat("all_max", Math.max(sp.getFloat("all_max", 0), (float) speed))
                .apply();
    }

    public static float todayKm(Context c) { return dayKey().equals(p(c).getString("day", "")) ? p(c).getFloat("day_km", 0) : 0; }
    public static float todaySec(Context c) { return dayKey().equals(p(c).getString("day", "")) ? p(c).getFloat("day_sec", 0) : 0; }
    public static float todayMax(Context c) { return dayKey().equals(p(c).getString("day", "")) ? p(c).getFloat("day_max", 0) : 0; }
    public static float allKm(Context c) { return p(c).getFloat("all_km", 0); }
    public static float allMax(Context c) { return p(c).getFloat("all_max", 0); }

    public static void setBest0to100(Context c, double sec) {
        float best = p(c).getFloat("best_0_100", 0);
        if (best == 0 || sec < best) p(c).edit().putFloat("best_0_100", (float) sec).apply();
        p(c).edit().putFloat("last_0_100", (float) sec).apply();
    }
    public static float best0to100(Context c) { return p(c).getFloat("best_0_100", 0); }
    public static float last0to100(Context c) { return p(c).getFloat("last_0_100", 0); }

    // ---------- energy ----------

    public static void logSoc(Context c, double soc) {
        SharedPreferences sp = p(c);
        long now = System.currentTimeMillis();
        if (now - sp.getLong("soc_last", 0) < 10 * 60_000L) return;
        try {
            JSONArray a = new JSONArray(sp.getString("soc", "[]"));
            JSONArray kept = new JSONArray();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (now - o.getLong("t") < 7 * DAY) kept.put(o);
            }
            kept.put(new JSONObject().put("t", now).put("v", soc));
            sp.edit().putString("soc", kept.toString()).putLong("soc_last", now).apply();
        } catch (Exception ignored) {
        }
    }

    public static List<double[]> socs(Context c) {
        List<double[]> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("soc", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new double[]{o.getLong("t"), o.getDouble("v")});
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ---------- maintenance ----------

    public static final String[][] MAINT = {
            {"oil", "زيت المحرك", "🛢️", "10000", "365"},
            {"tyres", "تدوير الإطارات", "🛞", "10000", "180"},
            {"cabin", "فلتر هواء المقصورة", "🌬️", "20000", "365"},
            {"brake", "زيت الفرامل", "🛑", "40000", "730"},
            {"ac", "صيانة المكيف", "❄️", "0", "365"},
            {"air", "فلتر هواء المحرك", "🌀", "20000", "365"},
            {"coolant", "سائل التبريد", "🌡️", "60000", "1095"},
    };

    public static long lastDone(Context c, String id) { return p(c).getLong("m_" + id, 0); }
    public static double lastDoneKm(Context c, String id) { return p(c).getFloat("mkm_" + id, -1); }

    public static void markDone(Context c, String id, Double odo) {
        SharedPreferences.Editor e = p(c).edit().putLong("m_" + id, System.currentTimeMillis());
        if (odo != null) e.putFloat("mkm_" + id, odo.floatValue());
        e.apply();
    }

    public static int intervalDays(Context c, String[] item) { return p(c).getInt("mi_" + item[0], Integer.parseInt(item[4])); }
    public static void setIntervalDays(Context c, String id, int days) { p(c).edit().putInt("mi_" + id, days).apply(); }

    /** A short status line for a maintenance item. */
    public static String status(Context c, String[] item) {
        long last = lastDone(c, item[0]);
        if (last == 0) return "حدّد آخر صيانة";
        long days = (System.currentTimeMillis() - last) / DAY;
        int every = intervalDays(c, item);
        long left = every - days;
        if (left < 0) return "متأخرة " + (-left) + " يومًا";
        return "قبل " + days + " يومًا · المتبقي " + left + " يومًا";
    }
}
