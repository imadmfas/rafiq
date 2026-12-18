package com.bydassistantng.features;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.DatePicker;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.GregorianCalendar;

/** التقويم الهجري — tabular Islamic (civil) Hijri date and a Gregorian→Hijri converter. */
public class HijriActivity extends Activity {

    private static final String[] HIJRI_MONTHS = {
            "محرّم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوّال", "ذو القعدة", "ذو الحجة"};
    private static final String[] WEEKDAYS = {
            "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};

    private TextView todayView, convResult;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 18, 28));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("التقويم الهجري");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        todayView = new TextView(this);
        todayView.setTextSize(22);
        todayView.setTextColor(Color.rgb(120, 220, 170));
        todayView.setGravity(Gravity.CENTER);
        todayView.setPadding(0, dp(16), 0, dp(16));
        root.addView(todayView);

        TextView lbl = new TextView(this);
        lbl.setText("تحويل تاريخ ميلادي:");
        lbl.setTextSize(16);
        lbl.setTextColor(Color.rgb(180, 200, 220));
        root.addView(lbl);

        DatePicker picker = new DatePicker(this);
        picker.setCalendarViewShown(false);
        root.addView(picker);

        convResult = new TextView(this);
        convResult.setTextSize(20);
        convResult.setTextColor(Color.WHITE);
        convResult.setGravity(Gravity.CENTER);
        convResult.setPadding(0, dp(12), 0, dp(12));
        root.addView(convResult);

        setContentView(root);

        Calendar now = Calendar.getInstance();
        int[] h = toHijri(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH));
        int dow = now.get(Calendar.DAY_OF_WEEK) - 1;
        todayView.setText("اليوم: " + WEEKDAYS[dow] + "\n" + h[2] + " " + HIJRI_MONTHS[h[1] - 1] + " " + h[0] + " هـ");

        picker.init(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH),
                (dp, y, m, d) -> convert(y, m + 1, d));
        convert(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH));
    }

    private void convert(int y, int m, int d) {
        int[] h = toHijri(y, m, d);
        convResult.setText(d + "/" + m + "/" + y + " م  =  " + h[2] + " " + HIJRI_MONTHS[h[1] - 1] + " " + h[0] + " هـ");
    }

    /** Gregorian → tabular Islamic (civil) Hijri. Returns {year, month(1-12), day}. */
    static int[] toHijri(int gy, int gm, int gd) {
        long jd = gregorianToJD(gy, gm, gd);
        long l = jd - 1948440L + 10632L;
        long n = (l - 1) / 10631L;
        l = l - 10631L * n + 354L;
        long j = ((10985L - l) / 5316L) * ((50L * l) / 17719L) + (l / 5670L) * ((43L * l) / 15238L);
        l = l - ((30L - j) / 15L) * ((17719L * j) / 50L) - (j / 16L) * ((15238L * j) / 43L) + 29L;
        int month = (int) ((24L * l) / 709L);
        int day = (int) (l - (709L * month) / 24L);
        int year = (int) (30L * n + j - 30L);
        return new int[]{year, month, day};
    }

    static long gregorianToJD(int y, int m, int d) {
        long a = (14 - m) / 12;
        long y2 = y + 4800 - a;
        long m2 = m + 12 * a - 3;
        return d + (153 * m2 + 2) / 5 + 365 * y2 + y2 / 4 - y2 / 100 + y2 / 400 - 32045;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
