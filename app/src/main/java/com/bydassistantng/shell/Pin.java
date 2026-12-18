package com.bydassistantng.shell;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

/** The 4-digit PIN that guards the home screen, locked apps and the child lock. */
public final class Pin {
    private Pin() {}

    public static boolean isSet(Context c) { return Ui.prefs(c).getString("pin", "").length() == 4; }

    public static void ask(Activity a, String why, Runnable ok, Runnable cancelled) {
        if (!isSet(a)) { ok.run(); return; }
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setHint("••••");
        new AlertDialog.Builder(a).setTitle(why).setView(e).setCancelable(false)
                .setPositiveButton("فتح", (d, w) -> {
                    if (e.getText().toString().equals(Ui.prefs(a).getString("pin", ""))) ok.run();
                    else {
                        Toast.makeText(a, "الرمز غير صحيح", Toast.LENGTH_SHORT).show();
                        if (cancelled != null) cancelled.run();
                    }
                })
                .setNegativeButton("إلغاء", (d, w) -> { if (cancelled != null) cancelled.run(); })
                .show();
    }

    public static void change(Activity a, Runnable done) {
        Runnable setNew = () -> {
            EditText e = new EditText(a);
            e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            e.setHint("4 أرقام، أو اتركه فارغًا لإلغاء الرمز");
            new AlertDialog.Builder(a).setTitle("الرمز السري الجديد").setView(e)
                    .setPositiveButton("حفظ", (d, w) -> {
                        String s = e.getText().toString();
                        if (s.isEmpty()) {
                            Ui.prefs(a).edit().remove("pin").apply();
                            Toast.makeText(a, "أُلغي الرمز السري", Toast.LENGTH_SHORT).show();
                        } else if (s.length() == 4) {
                            Ui.prefs(a).edit().putString("pin", s).apply();
                            Toast.makeText(a, "حُفظ الرمز السري", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(a, "اختر 4 أرقام", Toast.LENGTH_SHORT).show();
                        }
                        if (done != null) done.run();
                    })
                    .setNegativeButton("إلغاء", null).show();
        };
        ask(a, "أدخل الرمز الحالي", setNew, null);
    }

    public static Set<String> lockedApps(Context c) {
        return new HashSet<>(Ui.prefs(c).getStringSet("locked_apps", new HashSet<>()));
    }

    public static void setLockedApps(Context c, Set<String> s) { Ui.prefs(c).edit().putStringSet("locked_apps", s).apply(); }
}
