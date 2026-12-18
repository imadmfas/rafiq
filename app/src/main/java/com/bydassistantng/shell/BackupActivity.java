package com.bydassistantng.shell;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * النسخ الاحتياطي — saves the app's settings, maintenance, trips, reminders and prayer adjustments to a
 * file the user places (a USB stick or the car's storage), and restores them, also onto another car.
 */
public class BackupActivity extends ShellScreen {

    static final String[] FILES = {"shell", "shell_stats", "ui", "prayer", "maint", "trips", "arrival", "climate", "float_pos"};
    private static final int SAVE = 41, OPEN = 42;

    @Override protected String title() { return "النسخ الاحتياطي والاستعادة"; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getIntent().getBooleanExtra("restore", false)) pickRestore();
    }

    @Override
    protected void fill(LinearLayout body) {
        body.addView(Ui.text(this, "صل ذاكرة USB بالسيارة، ثم اختر مكان الحفظ أو ملف النسخة.", 14, Ui.MUTED, false));
        body.addView(gap(10));
        LinearLayout c = Ui.card(this);
        c.addView(Ui.navRow(this, "💾", "نسخ احتياطي الآن", "ملف واحد فيه كل الإعدادات", this::pickSave));
        c.addView(Ui.divider(this));
        c.addView(Ui.navRow(this, "♻️", "استعادة من ملف", "تستبدل الإعدادات الحالية", this::pickRestore));
        c.addView(Ui.divider(this));
        File auto = autoFile(this);
        c.addView(Ui.navRow(this, "🔁", "استعادة النسخة التلقائية",
                auto.exists() ? "آخر نسخة: " + new SimpleDateFormat("d/M/yyyy HH:mm", Locale.US).format(new Date(auto.lastModified())) : "لا توجد بعد",
                () -> {
                    if (!auto.exists()) return;
                    try (InputStream in = new java.io.FileInputStream(auto)) { restore(this, in); say("استُعيدت النسخة التلقائية"); }
                    catch (Exception e) { say("تعذّرت الاستعادة"); }
                }));
        Ui.addCard(body, c);
    }

    private void say(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show(); }

    private void pickSave() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "byd-mosul-backup-" + new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()) + ".json");
        try { startActivityForResult(i, SAVE); } catch (Exception e) { say("لا يوجد مدير ملفات في هذه الشاشة"); }
    }

    private void pickRestore() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try { startActivityForResult(i, OPEN); } catch (Exception e) { say("لا يوجد مدير ملفات في هذه الشاشة"); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        try {
            if (req == SAVE) {
                try (OutputStream out = getContentResolver().openOutputStream(u)) {
                    out.write(export(this).getBytes(StandardCharsets.UTF_8));
                }
                say("حُفظت النسخة الاحتياطية");
            } else if (req == OPEN) {
                try (InputStream in = getContentResolver().openInputStream(u)) { restore(this, in); }
                say("استُعيدت الإعدادات. أعد فتح التطبيق.");
            }
        } catch (Exception e) {
            say("تعذّرت العملية: " + e.getMessage());
        }
        refill();
    }

    static String export(Context c) throws Exception {
        JSONObject root = new JSONObject().put("app", "byd-mosul-plus").put("v", 1).put("at", System.currentTimeMillis());
        for (String f : FILES) {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, ?> e : c.getSharedPreferences(f, Context.MODE_PRIVATE).getAll().entrySet()) {
                Object v = e.getValue();
                JSONObject w = new JSONObject();
                if (v instanceof Boolean) w.put("b", v);
                else if (v instanceof Integer) w.put("i", v);
                else if (v instanceof Long) w.put("l", v);
                else if (v instanceof Float) w.put("f", ((Float) v).doubleValue());
                else if (v instanceof String) w.put("s", v);
                else if (v instanceof Set) w.put("set", new JSONArray((Set<?>) v));
                else continue;
                o.put(e.getKey(), w);
            }
            root.put(f, o);
        }
        return root.toString(1);
    }

    static void restore(Context c, InputStream in) throws Exception {
        StringBuilder b = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) b.append(line);
        JSONObject root = new JSONObject(b.toString());
        if (!"byd-mosul-plus".equals(root.optString("app"))) throw new IllegalArgumentException("ليس ملف نسخة لهذا التطبيق");
        for (String f : FILES) {
            JSONObject o = root.optJSONObject(f);
            if (o == null) continue;
            SharedPreferences.Editor e = c.getSharedPreferences(f, Context.MODE_PRIVATE).edit().clear();
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                JSONObject w = o.getJSONObject(k);
                if (w.has("b")) e.putBoolean(k, w.getBoolean("b"));
                else if (w.has("i")) e.putInt(k, w.getInt("i"));
                else if (w.has("l")) e.putLong(k, w.getLong("l"));
                else if (w.has("f")) e.putFloat(k, (float) w.getDouble("f"));
                else if (w.has("s")) e.putString(k, w.getString("s"));
                else if (w.has("set")) {
                    JSONArray a = w.getJSONArray("set");
                    java.util.HashSet<String> s = new java.util.HashSet<>();
                    for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
                    e.putStringSet(k, s);
                }
            }
            e.apply();
        }
    }

    static File autoFile(Context c) { return new File(c.getExternalFilesDir(null), "auto-backup.json"); }

    /** Writes the daily automatic copy to the car's storage (at most once a day). */
    static void autoBackup(Context c) {
        if (!Ui.prefs(c).getBoolean("auto_backup", true)) return;
        File f = autoFile(c);
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 20 * 3600_000L) return;
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(export(c).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }
}
