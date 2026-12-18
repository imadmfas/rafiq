package com.bydassistantng.shell;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** الإحصائيات — overview, energy, driving and car status (gauges, 12 V battery, maintenance). */
public class StatsPage implements Page {

    private final ShellActivity a;
    private final LinearLayout root, body;
    private final TextView[] tabs = new TextView[4];
    private int tab = 0;
    private long lastBuild;

    StatsPage(ShellActivity a) {
        this.a = a;
        root = Ui.col(a);
        int p = Ui.dp(a, 12);
        root.setPadding(Ui.dp(a, 64), p, Ui.dp(a, 64), 0);
        root.addView(Ui.text(a, "الإحصائيات", 22, Ui.TEXT, true));

        LinearLayout bar = Ui.row(a);
        bar.setBackground(Ui.round(a, Ui.CARD, 14));
        int q = Ui.dp(a, 4);
        bar.setPadding(q, q, q, q);
        String[] names = {"نظرة عامة", "الطاقة", "القيادة", "حالة السيارة"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView t = Ui.text(a, names[i], 14, Ui.TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
            t.setOnClickListener(v -> { tab = idx; build(); });
            tabs[i] = t;
            bar.addView(t, Ui.weight(1));
        }
        LinearLayout.LayoutParams bl = Ui.lp(-1, -2);
        bl.topMargin = Ui.dp(a, 8);
        bl.bottomMargin = Ui.dp(a, 8);
        root.addView(bar, bl);

        ScrollView sv = new ScrollView(a);
        body = Ui.col(a);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
    }

    private String n(Double v, String fmt, String unit) {
        return v == null ? "—" : String.format(Locale.US, fmt, v) + (unit == null ? "" : " " + unit);
    }

    private void build() {
        lastBuild = System.currentTimeMillis();
        for (int i = 0; i < 4; i++) {
            tabs[i].setBackground(i == tab ? Ui.round(a, Ui.ACCENT, 10) : null);
            tabs[i].setTextColor(i == tab ? 0xFFFFFFFF : Ui.TEXT);
        }
        body.removeAllViews();
        CarData.Snapshot s = ShellActivity.latest;
        if (s == null) s = new CarData.Snapshot();
        switch (tab) {
            case 1: energy(s); break;
            case 2: driving(s); break;
            case 3: status(s); break;
            default: overview(s);
        }
    }

    private LinearLayout tiles(String[][] items) {
        LinearLayout r = Ui.row(a);
        for (int i = 0; i < items.length; i++) {
            LinearLayout t = Ui.col(a);
            t.setBackground(Ui.round(a, Ui.CARD, 14));
            int p = Ui.dp(a, 12);
            t.setPadding(p, p, p, p);
            t.addView(Ui.text(a, items[i][0], 12, Ui.MUTED, true));
            t.addView(Ui.text(a, items[i][1], 22, Ui.TEXT, true));
            LinearLayout.LayoutParams l = Ui.weight(1);
            if (i > 0) l.setMarginStart(Ui.dp(a, 8));
            r.addView(t, l);
        }
        LinearLayout wrap = Ui.col(a);
        wrap.addView(r);
        wrap.setPadding(0, 0, 0, Ui.dp(a, 10));
        return wrap;
    }

    private void overview(CarData.Snapshot s) {
        Double range = s.evRange != null ? s.evRange : s.fuelRange;
        body.addView(tiles(new String[][]{
                {"البطارية", n(s.soc, "%.0f", "%")},
                {"المدى", n(range, "%.0f", "كم")},
                {"العدّاد الكلّي", n(s.odo, "%.0f", "كم")},
                {"بطارية 12 فولت", n(s.lvVolt, "%.1f", "V")},
        }));
        body.addView(tiles(new String[][]{
                {"مسافة اليوم", String.format(Locale.US, "%.1f كم", StatsStore.todayKm(a))},
                {"زمن القيادة اليوم", minutes(StatsStore.todaySec(a))},
                {"أقصى سرعة اليوم", String.format(Locale.US, "%.0f كم/س", StatsStore.todayMax(a))},
                {"أفضل 0-100", StatsStore.best0to100(a) > 0 ? String.format(Locale.US, "%.1f ث", StatsStore.best0to100(a)) : "—"},
        }));
        if (!CarData.anyLive(s)) {
            LinearLayout c = Ui.card(a);
            c.addView(Ui.listRow(a, "ℹ️", "لا تصل بيانات السيارة بعد",
                    "افتح الإعدادات ← الاتصال ← «الوصول إلى بيانات السيارة» لمنح التطبيق الصلاحية. السرعة تُؤخذ من GPS حتى ذلك الحين.", null));
            Ui.addCard(body, c);
        }
    }

    private void energy(CarData.Snapshot s) {
        body.addView(tiles(new String[][]{
                {"نسبة الشحن", n(s.soc, "%.0f", "%")},
                {"المدى الكهربائي", n(s.evRange, "%.0f", "كم")},
                {"مدى الوقود", n(s.fuelRange, "%.0f", "كم")},
                {"الوقود", n(s.fuelPct, "%.0f", "%")},
        }));
        body.addView(tiles(new String[][]{
                {"القدرة الآن", n(s.powerKw, "%.0f", "kW")},
                {"ذروة القدرة", Double.isNaN(a.peakPower()) ? "—" : String.format(Locale.US, "%.0f kW", a.peakPower())},
                {"الاستهلاك اللحظي", n(s.instCons, "%.1f", "L/100km")},
        }));
        LinearLayout c = Ui.card(a);
        c.addView(Ui.listRow(a, "📈", "نسبة الشحن خلال آخر 7 أيام", null, null));
        List<double[]> socs = StatsStore.socs(a);
        if (socs.size() < 2) c.addView(pad(Ui.text(a, "تتجمع القراءات أثناء تشغيل التطبيق.", 13, Ui.MUTED, false)));
        else c.addView(new Chart(a, socs, 0, 100, "%"), Ui.lp(-1, Ui.dp(a, 160)));
        Ui.addCard(body, c);
    }

    private void driving(CarData.Snapshot s) {
        float sec = StatsStore.todaySec(a), km = StatsStore.todayKm(a);
        body.addView(tiles(new String[][]{
                {"مسافة اليوم", String.format(Locale.US, "%.1f كم", km)},
                {"متوسط السرعة", sec > 60 ? String.format(Locale.US, "%.0f كم/س", km / (sec / 3600f)) : "—"},
                {"زمن الحركة", minutes(sec)},
                {"أقصى سرعة اليوم", String.format(Locale.US, "%.0f كم/س", StatsStore.todayMax(a))},
        }));
        body.addView(tiles(new String[][]{
                {"آخر 0-100", StatsStore.last0to100(a) > 0 ? String.format(Locale.US, "%.1f ث", StatsStore.last0to100(a)) : "—"},
                {"أفضل 0-100", StatsStore.best0to100(a) > 0 ? String.format(Locale.US, "%.1f ث", StatsStore.best0to100(a)) : "—"},
                {"مسافة مسجّلة كلّيًا", String.format(Locale.US, "%.0f كم", StatsStore.allKm(a))},
                {"أعلى سرعة مسجّلة", String.format(Locale.US, "%.0f كم/س", StatsStore.allMax(a))},
        }));
        LinearLayout c = Ui.card(a);
        c.addView(Ui.listRow(a, "🏁", "قياس 0-100", "يبدأ القياس تلقائيًا عند الانطلاق من الوقوف، ويظهر في الشاشة الرئيسية.", null));
        Ui.addCard(body, c);
    }

    private void status(CarData.Snapshot s) {
        body.addView(tiles(new String[][]{
                {"دوران المحرك", n(s.rpm, "%.0f", "rpm")},
                {"الاستهلاك", n(s.instCons, "%.1f", "L/100km")},
                {"الناقل", s.gear == null ? "—" : s.gearLetter()},
                {"السرعة", n(s.speed, "%.0f", "كم/س")},
        }));

        // 12 V battery
        LinearLayout bat = Ui.card(a);
        bat.addView(Ui.listRow(a, "🔋", "بطارية 12 فولت", null, null));
        List<double[]> starts = StatsStore.voltages(a, "start");
        List<double[]> drives = StatsStore.voltages(a, "drive");
        double startV = starts.isEmpty() ? -1 : starts.get(starts.size() - 1)[1];
        double driveV = drives.isEmpty() ? -1 : drives.get(drives.size() - 1)[1];
        LinearLayout two = Ui.row(a);
        two.addView(miniTile("عند تشغيل السيارة", startV < 0 ? "—" : String.format(Locale.US, "%.1f V", startV)), Ui.weight(1));
        LinearLayout.LayoutParams l2 = Ui.weight(1);
        l2.setMarginStart(Ui.dp(a, 8));
        two.addView(miniTile("أثناء القيادة", driveV < 0 ? "—" : String.format(Locale.US, "%.1f V", driveV)), l2);
        bat.addView(pad(two));
        if (startV > 0) {
            String v = StatsStore.verdict(startV);
            TextView vt = Ui.text(a, "✓ " + v, 14, 0xFFFFFFFF, true);
            vt.setGravity(Gravity.CENTER);
            vt.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8));
            vt.setBackground(Ui.round(a, v.equals("سليمة") ? 0xFF15803D : (v.startsWith("تحتاج") ? 0xFFB45309 : 0xFFB91C1C), 10));
            bat.addView(pad(vt));
        }
        bat.addView(pad(Ui.text(a, "الجهد عند التشغيل، آخر 30 يومًا", 13, Ui.TEXT, true)));
        if (starts.size() >= 2) bat.addView(new Chart(a, starts, 11, 15, "V"), Ui.lp(-1, Ui.dp(a, 130)));
        else bat.addView(pad(Ui.text(a, "تُسجَّل قراءة عند كل تشغيل للتطبيق.", 13, Ui.MUTED, false)));
        Ui.addCard(body, bat);

        // maintenance
        LinearLayout m = Ui.card(a);
        m.addView(Ui.listRow(a, "🔧", "الصيانة", "اضغط «تمّت» بعد كل صيانة، و«✎» لتغيير المدة بين صيانتين", null));
        for (String[] item : StatsStore.MAINT) {
            m.addView(Ui.divider(a));
            LinearLayout actions = Ui.row(a);
            actions.addView(Ui.pill(a, "✓ تمّت", Ui.ACCENT, () -> {
                CarData.Snapshot now = ShellActivity.latest;
                StatsStore.markDone(a, item[0], now == null ? null : now.odo);
                build();
            }));
            TextView edit = Ui.pill(a, "✎", Ui.CARD2, () -> editInterval(item));
            edit.setTextColor(Ui.TEXT);
            LinearLayout.LayoutParams el = Ui.lp(-2, -2);
            el.setMarginStart(Ui.dp(a, 6));
            actions.addView(edit, el);
            m.addView(Ui.listRow(a, item[2], item[1], StatsStore.status(a, item), actions));
        }
        Ui.addCard(body, m);
    }

    private void editInterval(String[] item) {
        EditText e = new EditText(a);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(StatsStore.intervalDays(a, item)));
        new AlertDialog.Builder(a).setTitle(item[1] + " — كل كم يومًا؟").setView(e)
                .setPositiveButton("حفظ", (d, w) -> {
                    try { StatsStore.setIntervalDays(a, item[0], Integer.parseInt(e.getText().toString())); } catch (Exception ignored) { }
                    build();
                }).setNegativeButton("إلغاء", null).show();
    }

    private LinearLayout miniTile(String label, String value) {
        LinearLayout t = Ui.col(a);
        t.setBackground(Ui.round(a, Ui.CARD2, 12));
        int p = Ui.dp(a, 10);
        t.setPadding(p, p, p, p);
        t.addView(Ui.text(a, label, 12, Ui.MUTED, false));
        t.addView(Ui.text(a, value, 20, Ui.ACCENT, true));
        return t;
    }

    private View pad(View v) {
        LinearLayout w = Ui.col(a);
        int p = Ui.dp(a, 8);
        w.setPadding(p, p / 2, p, p / 2);
        w.addView(v, Ui.lp(-1, -2));
        return w;
    }

    private static String minutes(float sec) {
        int m = Math.round(sec / 60f);
        return m >= 60 ? (m / 60) + " س " + (m % 60) + " د" : m + " د";
    }

    @Override public View view() { return root; }

    @Override public void onShow() { build(); }

    @Override public void onCar(CarData.Snapshot s) {
        if (System.currentTimeMillis() - lastBuild > 5000 && tab != 3) build();
    }

    /** A small line chart of (time, value) points between lo and hi. */
    static class Chart extends View {
        private final List<double[]> pts;
        private final double lo, hi;
        private final String unit;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Chart(Context c, List<double[]> pts, double lo, double hi, String unit) {
            super(c);
            this.pts = pts; this.lo = lo; this.hi = hi; this.unit = unit;
        }

        @Override protected void onDraw(Canvas cv) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight(), left = 40 * d, right = w - 12 * d, top = 10 * d, bottom = h - 20 * d;
            double t0 = pts.get(0)[0], t1 = pts.get(pts.size() - 1)[0];
            if (t1 <= t0) t1 = t0 + 1;
            p.setColor(Ui.MUTED);
            p.setTextSize(10 * d);
            cv.drawText(String.format(Locale.US, "%.1f %s", hi, unit), 2 * d, top + 8 * d, p);
            cv.drawText(String.format(Locale.US, "%.1f %s", lo, unit), 2 * d, bottom, p);
            SimpleDateFormat f = new SimpleDateFormat("d/M", Locale.US);
            cv.drawText(f.format(new Date((long) t0)), left, h - 4 * d, p);
            String endLabel = f.format(new Date((long) t1));
            cv.drawText(endLabel, right - p.measureText(endLabel), h - 4 * d, p);
            p.setColor(Ui.LINE);
            p.setStrokeWidth(1 * d);
            cv.drawLine(left, bottom, right, bottom, p);
            Path path = new Path();
            for (int i = 0; i < pts.size(); i++) {
                float x = (float) (left + (right - left) * (pts.get(i)[0] - t0) / (t1 - t0));
                double v = Math.max(lo, Math.min(hi, pts.get(i)[1]));
                float y = (float) (bottom - (bottom - top) * (v - lo) / (hi - lo));
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.5f * d);
            p.setColor(Ui.ACCENT);
            cv.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        }
    }
}
