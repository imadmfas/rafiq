package com.bydassistantng.shell;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * تذكيرات الوصول — notes that pop up when the car reaches a place ("buy bread" at the bakery).
 * A reminder is tied to the place where the car is when it is saved; the shell checks it on
 * each location update and shows it once on arrival.
 */
public class ArrivalRemindersActivity extends ShellScreen {

    @Override protected String title() { return "تذكيرات الوصول"; }

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("arrival", Context.MODE_PRIVATE); }

    static JSONArray list(Context c) {
        try { return new JSONArray(p(c).getString("list", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static void save(Context c, JSONArray a) { p(c).edit().putString("list", a.toString()).apply(); }

    @Override
    protected void fill(LinearLayout body) {
        body.addView(Ui.text(this, "قف في المكان الذي تريد التذكير عنده، ثم أضف التذكير. سيظهر لك عند وصولك إلى هذا المكان مرة أخرى.", 14, Ui.MUTED, false));
        body.addView(gap(10));
        LinearLayout add = Ui.card(this);
        add.addView(Ui.navRow(this, "➕", "تذكير جديد هنا", "يُربط بموقع السيارة الحالي", this::addHere));
        Ui.addCard(body, add);

        JSONArray a = list(this);
        if (a.length() == 0) {
            body.addView(Ui.text(this, "لا توجد تذكيرات بعد.", 14, Ui.MUTED, false));
            return;
        }
        LinearLayout card = Ui.card(this);
        for (int i = 0; i < a.length(); i++) {
            final int idx = i;
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (i > 0) card.addView(Ui.divider(this));
            String sub = "نصف القطر " + o.optInt("r", 300) + " م" + (o.optBoolean("done") ? " · ظهر سابقًا" : "");
            card.addView(Ui.listRow(this, "🔔", o.optString("text"), sub, Ui.pill(this, "حذف", Ui.RED, () -> {
                JSONArray cur = list(this);
                JSONArray kept = new JSONArray();
                for (int j = 0; j < cur.length(); j++) if (j != idx) kept.put(cur.opt(j));
                save(this, kept);
                refill();
            })));
        }
        Ui.addCard(body, card);
    }

    private void addHere() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 7);
            return;
        }
        Location loc = lastLocation(this);
        if (loc == null) {
            android.widget.Toast.makeText(this, "لم يُحدَّد موقع السيارة بعد، انتظر قليلًا ثم أعد المحاولة", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        EditText e = new EditText(this);
        e.setHint("مثال: اشترِ الخبز");
        new AlertDialog.Builder(this).setTitle("نص التذكير").setView(e)
                .setPositiveButton("حفظ", (d, w) -> {
                    String t = e.getText().toString().trim();
                    if (t.isEmpty()) return;
                    try {
                        JSONArray a = list(this);
                        a.put(new JSONObject().put("text", t).put("lat", loc.getLatitude()).put("lon", loc.getLongitude())
                                .put("r", 300).put("done", true));
                        save(this, a);
                    } catch (Exception ignored) { }
                    refill();
                })
                .setNegativeButton("إلغاء", null).show();
    }

    static Location lastLocation(Context c) {
        try {
            LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            Location best = null;
            for (String prov : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(prov);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            return best;
        } catch (SecurityException e) {
            return null;
        }
    }

    /**
     * Called on each location update. A reminder saved here starts as already shown, so it fires only after the car
     * has left (more than twice its radius away) and come back.
     */
    static void check(Context c, Location loc) {
        JSONArray a = list(c);
        boolean changed = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            float[] d = new float[1];
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), o.optDouble("lat"), o.optDouble("lon"), d);
            int r = o.optInt("r", 300);
            try {
                if (d[0] > r * 2 && o.optBoolean("done")) { o.put("done", false); changed = true; }
                else if (d[0] <= r && !o.optBoolean("done")) {
                    o.put("done", true);
                    changed = true;
                    notify(c, o.optString("text"), i);
                }
            } catch (Exception ignored) { }
        }
        if (changed) save(c, a);
    }

    private static void notify(Context c, String text, int id) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        String ch = "arrival";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(new NotificationChannel(ch, "تذكيرات الوصول", NotificationManager.IMPORTANCE_HIGH));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(c, ch) : new Notification.Builder(c);
        b.setContentTitle("وصلت — تذكير").setContentText(text).setSmallIcon(android.R.drawable.ic_dialog_info).setAutoCancel(true);
        try { nm.notify(700 + id, b.build()); } catch (Exception ignored) { }
        android.widget.Toast.makeText(c, "🔔 " + text, android.widget.Toast.LENGTH_LONG).show();
    }
}
