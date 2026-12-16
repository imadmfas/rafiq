package net.drimad.rafiq;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Diagnoses why the car permissions are denied and attempts to grant them
 * through the head unit's own adbd. Everything it does is appended to the
 * shared report so the result can be read back off the car.
 */
public class GrantActivity extends Activity {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView out;
    private Button run;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 22, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(14);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("منح صلاحيات السيارة");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("سيظهر على الشاشة سؤال «السماح بتصحيح أخطاء USB؟» — اضغط «سماح» وفعّل «الوثوق دائمًا». السيارة متوقفة.");
        note.setTextSize(16);
        note.setTextColor(Color.rgb(255, 200, 120));
        root.addView(note);

        run = button("ابدأ التشخيص والمنح");
        root.addView(run);

        ScrollView sv = new ScrollView(this);
        out = new TextView(this);
        out.setTextSize(13);
        out.setTypeface(Typeface.MONOSPACE);
        out.setTextColor(Color.rgb(210, 220, 225));
        out.setTextDirection(View.TEXT_DIRECTION_LTR);
        out.setGravity(Gravity.LEFT);
        out.setTextIsSelectable(true);
        sv.addView(out);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        run.setOnClickListener(v -> start());
    }

    private void start() {
        run.setEnabled(false);
        log("بدء التشخيص…\n");
        new Thread(this::work, "grant").start();
    }

    private void work() {
        StringBuilder rep = new StringBuilder("\n##### GRANT ATTEMPT\n");
        Context ctx = getApplicationContext();
        List<String> denied = deniedByd(ctx);
        rep.append("denied BYDAUTO permissions: ").append(denied.size()).append('\n');

        // Step 1 — protection levels (decisive for whether pm grant can work).
        rep.append("\n-- protection levels\n");
        int changeable = 0;
        for (String p : denied) {
            String lvl = protection(ctx, p);
            if (lvl.contains("dangerous") || lvl.contains("development")) changeable++;
            rep.append("  ").append(shortName(p)).append(": ").append(lvl).append('\n');
        }
        rep.append("changeable by pm grant (dangerous/development): ").append(changeable)
                .append(" of ").append(denied.size()).append('\n');
        post(rep.toString());

        // Step 2 — connect to the car's adbd.
        rep.append("\n-- adb connection\n");
        int[] ports = {5555};
        String[] hosts = {"127.0.0.1", "localhost"};
        Adb adb = null;
        Exception last = null;
        outer:
        for (String h : hosts) {
            for (int port : ports) {
                try {
                    rep.append("trying ").append(h).append(':').append(port).append(" …\n");
                    post(rep.toString());
                    adb = Adb.connect(ctx, h, port, 90000);
                    rep.append(adb.trace);
                    rep.append("connected via ").append(h).append(':').append(port).append('\n');
                    break outer;
                } catch (Exception e) {
                    last = e;
                    rep.append("  failed: ").append(e.getMessage()).append('\n');
                }
            }
        }
        if (adb == null) {
            rep.append("\ncould not reach the car's adb. Make sure wireless ADB is on in the car.\n");
            if (last != null) rep.append("last error: ").append(last).append('\n');
            finish(rep, ctx);
            return;
        }

        try {
            rep.append("\n-- shell identity\n");
            rep.append(adb.shell("id")).append('\n');

            // Step 3 — attempt grants.
            rep.append("-- pm grant results\n");
            int ok = 0;
            for (String p : denied) {
                String r = adb.shell("pm grant " + ctx.getPackageName() + " " + p + " 2>&1; echo RC=$?").trim();
                boolean success = r.contains("RC=0") && !r.toLowerCase().contains("exception")
                        && !r.toLowerCase().contains("not a changeable");
                if (success) ok++;
                rep.append("  ").append(shortName(p)).append(" -> ")
                        .append(r.replace('\n', ' ')).append('\n');
            }
            rep.append("grants reporting success: ").append(ok).append(" of ").append(denied.size()).append('\n');
            post(rep.toString());

            // Step 4 — re-check what is now granted.
            rep.append("\n-- re-check after grant\n");
            int grantedNow = grantedByd(ctx);
            rep.append("BYDAUTO granted now: ").append(grantedNow).append('\n');
            rep.append("(restart the app, then run the probe again to confirm the AC/windows instances load)\n");
        } catch (Exception e) {
            rep.append("error during grant: ").append(e).append('\n');
        } finally {
            adb.close();
        }
        finish(rep, ctx);
    }

    private void finish(StringBuilder rep, Context ctx) {
        synchronized (MainActivity.actionLog) {
            MainActivity.actionLog.append(rep);
        }
        post(rep.toString() + "\nانتهى. ارجع واضغط «أرسل التقرير» لإرساله إليّ.\n");
        ui.post(() -> run.setEnabled(true));
    }

    // ---- permission helpers ----

    private static List<String> deniedByd(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(
                    ctx.getPackageName(), PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions != null) {
                for (int i = 0; i < pi.requestedPermissions.length; i++) {
                    String p = pi.requestedPermissions[i];
                    boolean g = (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                    if (!g && p.contains("BYDAUTO")) out.add(p);
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static int grantedByd(Context ctx) {
        int n = 0;
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(
                    ctx.getPackageName(), PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions != null) {
                for (int i = 0; i < pi.requestedPermissions.length; i++) {
                    String p = pi.requestedPermissions[i];
                    boolean g = (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                    if (g && p.contains("BYDAUTO")) n++;
                }
            }
        } catch (Exception ignored) { }
        return n;
    }

    private static String protection(Context ctx, String perm) {
        try {
            PermissionInfo pi = ctx.getPackageManager().getPermissionInfo(perm, 0);
            int level = pi.protectionLevel;
            int base = level & PermissionInfo.PROTECTION_MASK_BASE;
            String s;
            switch (base) {
                case PermissionInfo.PROTECTION_NORMAL: s = "normal"; break;
                case PermissionInfo.PROTECTION_DANGEROUS: s = "dangerous"; break;
                case PermissionInfo.PROTECTION_SIGNATURE: s = "signature"; break;
                case 3: s = "signatureOrSystem"; break;
                default: s = "base=" + base;
            }
            if ((level & PermissionInfo.PROTECTION_FLAG_PRIVILEGED) != 0) s += "|privileged";
            if ((level & PermissionInfo.PROTECTION_FLAG_DEVELOPMENT) != 0) s += "|development";
            if ((level & PermissionInfo.PROTECTION_FLAG_SYSTEM) != 0) s += "|system";
            if ((level & PermissionInfo.PROTECTION_FLAG_PRE23) != 0) s += "|pre23";
            return s;
        } catch (PackageManager.NameNotFoundException e) {
            return "NOT DEFINED on this unit";
        } catch (Exception e) {
            return "error " + e;
        }
    }

    private static String shortName(String p) {
        int i = p.lastIndexOf('.');
        return i < 0 ? p : p.substring(i + 1);
    }

    // ---- ui ----

    private void post(String text) {
        String shown = text.length() > 60000 ? text.substring(text.length() - 60000) : text;
        ui.post(() -> out.setText(shown));
    }

    private void log(String s) {
        ui.post(() -> out.setText(s));
    }

    private Button button(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setTextSize(20);
        b.setAllCaps(false);
        b.setMinHeight(dp(64));
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
