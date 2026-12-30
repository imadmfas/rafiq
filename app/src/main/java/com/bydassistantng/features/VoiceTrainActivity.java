package com.bydassistantng.features;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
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
import android.widget.Toast;

/**
 * تدريب الأوامر الصوتية — record each AC command once in your own voice; the app
 * matches future speech against these templates locally (no internet, no Google).
 */
public class VoiceTrainActivity extends Activity {

    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout list;
    private TextView header;
    private volatile boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 61);
        render();
    }

    private void render() {
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackground(UiTheme.contentBg(this));
        int pad = UiTheme.dp(this, 14);
        root.setPadding(pad, pad, pad, pad);
        sv.addView(root);

        TextView title = new TextView(this);
        title.setText("تدريب الأوامر الصوتية");
        title.setTextColor(Color.WHITE); title.setTextSize(23); title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("سجّل كل أمر مرّة بصوتك في مكان هادئ. يعمل التعرّف بعدها دون إنترنت. يكفي تدريب الأوامر التي تريد استعمالها.");
        hint.setTextColor(Color.rgb(180,200,220)); hint.setTextSize(13);
        hint.setPadding(0, UiTheme.dp(this,4), 0, UiTheme.dp(this,8));
        root.addView(hint);

        header = new TextView(this);
        header.setTextColor(Color.rgb(120,220,170)); header.setTextSize(15);
        header.setText("المدرَّب: " + VoiceMatcher.trainedCount(this) + " من " + VoiceMatcher.COMMANDS.length);
        root.addView(header);

        // Engine switch cycles: Android speech recogniser → Whisper → fast matcher.
        final android.content.SharedPreferences sp = getSharedPreferences("byd", MODE_PRIVATE);
        final Button engine = new Button(this);
        engine.setTextColor(Color.WHITE);
        final Runnable paint = () -> {
            String e = sp.getString("voice_engine", "speech");
            String label; int col;
            if ("match".equals(e)) { label = "المحرّك: مطابقة سريعة (تحتاج تدريبًا)"; col = Color.rgb(58, 46, 90); }
            else if ("whisper".equals(e)) { label = "المحرّك: Whisper (بطيء على هذه السيارة)"; col = Color.rgb(70, 55, 30); }
            else { label = "المحرّك: تعرّف أندرويد (سريع، مُوصى به)"; col = Color.rgb(30, 70, 55); }
            engine.setText(label + " — اضغط للتبديل");
            engine.setBackgroundColor(col);
        };
        paint.run();
        engine.setOnClickListener(v -> {
            String e = sp.getString("voice_engine", "speech");
            String next = "speech".equals(e) ? "whisper" : "whisper".equals(e) ? "match" : "speech";
            sp.edit().putString("voice_engine", next).apply();
            paint.run();
        });
        root.addView(engine);

        TextView engineHint = new TextView(this);
        engineHint.setTextColor(Color.rgb(180,200,220)); engineHint.setTextSize(12);
        engineHint.setText("Whisper يحوّل كلامك إلى نصّ ثم ينفّذ الأمر، بلا تدريب وبلا إنترنت — جرّبه وقارن سرعته ودقّته.");
        root.addView(engineHint);

        // If the previous attempt crashed, show exactly where and why (survives the app restart).
        try {
            java.io.File st = new java.io.File(getFilesDir(), "whisper_stage.txt");
            java.io.File cr = WhisperStt.crashFile(this);
            if (st.exists()) {
                String stage = readSmall(st);
                String sig = cr.exists() ? readSmall(cr) : "";
                if (!stage.isEmpty() && !stage.equals("done")) {
                    TextView warn = new TextView(this);
                    warn.setTextColor(Color.rgb(255,170,90)); warn.setTextSize(14);
                    warn.setText("⚠️ آخر محاولة توقّفت عند: " + stage + (sig.isEmpty() ? "" : "\nالسبب: " + sig));
                    root.addView(warn);
                }
                st.delete(); if (cr.exists()) cr.delete();
            }
            java.io.File lk = new java.io.File(getFilesDir(), "last_key.txt");
            if (lk.exists()) {
                String key = readSmall(lk);
                if (!key.isEmpty()) {
                    TextView kv = new TextView(this);
                    kv.setTextColor(Color.rgb(140,180,255)); kv.setTextSize(13);
                    kv.setText("آخر زرّ مقود: " + key);
                    root.addView(kv);
                }
            }
        } catch (Throwable ignored) {}

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        list.setPadding(0, UiTheme.dp(this,8), 0, 0);
        root.addView(list);
        for (String[] cm : VoiceMatcher.COMMANDS) list.addView(row(cm[0], cm[1]));

        Button test = new Button(this);
        test.setText("🎤 اختبار المطابقة");
        test.setTextColor(Color.WHITE); test.setBackgroundColor(Color.rgb(58, 46, 90));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.setMargins(0, UiTheme.dp(this,12), 0, 0); test.setLayoutParams(tlp);
        test.setOnClickListener(v -> runTest());
        root.addView(test);

        Button wtest = new Button(this);
        wtest.setText("🧠 اختبار Whisper (تعرّف ذكي دون إنترنت)");
        wtest.setTextColor(Color.WHITE); wtest.setBackgroundColor(Color.rgb(40, 70, 60));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
        wlp.setMargins(0, UiTheme.dp(this,10), 0, 0); wtest.setLayoutParams(wlp);
        wtest.setOnClickListener(v -> runWhisperTest());
        root.addView(wtest);

        Button probe = new Button(this);
        probe.setText("🔍 فحص سهم رفع الحرارة (على الخرائط)");
        probe.setTextColor(Color.WHITE); probe.setBackgroundColor(Color.rgb(70, 55, 30));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.setMargins(0, UiTheme.dp(this,10), 0, 0); probe.setLayoutParams(plp);
        probe.setOnClickListener(v -> {
            ClimateAccessibilityService s = ClimateAccessibilityService.instance;
            if (s == null) { Toast.makeText(this, "فعّل خدمة الوصول أولًا", Toast.LENGTH_LONG).show(); return; }
            Toast.makeText(this, "اخفض الحرارة لرقم متوسط، افتح الخرائط الآن — يبدأ بعد 6 ثوانٍ", Toast.LENGTH_LONG).show();
            new Thread(() -> {
                try { Thread.sleep(6000); } catch (InterruptedException ignored) {}
                s.sweepTempArrow();
                runOnUiThread(() -> Toast.makeText(this, "انتهى الفحص — أرسل ac_log.txt", Toast.LENGTH_LONG).show());
            }).start();
        });
        root.addView(probe);

        setContentView(sv);
    }

    private View row(final String label, final String key) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(UiTheme.tileBg(this, 0xFF2E3A4A));
        int m = UiTheme.dp(this, 10); r.setPadding(m, m, m, m);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, 0, 0, UiTheme.dp(this,8)); r.setLayoutParams(rlp);

        boolean trained = VoiceMatcher.isTrained(this, key);
        TextView t = new TextView(this);
        t.setText((trained ? "✓ " : "") + label);
        t.setTextColor(trained ? Color.rgb(120,220,170) : Color.WHITE); t.setTextSize(16);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));

        Button recBtn = small(trained ? "إعادة" : "تسجيل", 0xFF1E5A46);
        recBtn.setOnClickListener(v -> recordFor(label, key, t, recBtn));
        r.addView(recBtn);
        if (trained) {
            Button del = small("مسح", 0xFF5A2E2E);
            del.setOnClickListener(v -> { VoiceMatcher.clear(this, key); render(); });
            r.addView(del);
        }
        return r;
    }

    private void recordFor(String label, String key, TextView status, Button btn) {
        if (busy) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 61); return;
        }
        busy = true; btn.setEnabled(false);
        status.setText("استعد…");
        h.postDelayed(() -> {
            status.setText("🔴 سجّل الآن: «" + label + "»");
            new Thread(() -> {
                short[] pcm = VoiceMatcher.record(this,1600);
                int peak = VoiceMatcher.lastPeak;
                float[][] feat = VoiceMatcher.mfcc(pcm);
                if (peak < 400 || feat.length < 4) {
                    h.post(() -> { status.setText("✗ لم يُلتقط صوت (مستوى " + peak + " / " + VoiceMatcher.lastConfig + ") — أعد بصوت أعلى");
                        busy = false; btn.setEnabled(true); }); return;
                }
                VoiceMatcher.save(this, key, feat);
                h.post(() -> { busy = false; render(); });
            }).start();
        }, 500);
    }

    private void runTest() {
        if (busy) return;
        if (VoiceMatcher.trainedCount(this) < 2) { Toast.makeText(this, "درّب أمرين على الأقل أوّلًا", Toast.LENGTH_SHORT).show(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 61); return;
        }
        busy = true;
        header.setText("🔴 قل أمرًا الآن…");
        new Thread(() -> {
            short[] pcm = VoiceMatcher.record(this,1600);
            int peak = VoiceMatcher.lastPeak; String src = VoiceMatcher.lastSource;
            float[][] feat = VoiceMatcher.mfcc(pcm);
            Object[] r = feat.length < 4 ? null : VoiceMatcher.best(this, feat);
            h.post(() -> {
                busy = false;
                if (peak < 400) header.setText("لا صوت (مستوى " + peak + " / " + src + ") — المايك لم يلتقط");
                else if (r == null) header.setText("لا أوامر مدرَّبة");
                else {
                    double best = (double) r[2], second = (double) r[3];
                    boolean ok = second == Double.MAX_VALUE || best < 0.93 * second;
                    header.setText((ok ? "تطابق: " : "الأقرب: ") + r[1]
                            + String.format("  [%.1f / %.1f] صوت %d/%s", best, second, peak, src));
                }
            });
        }).start();
    }

    private void runWhisperTest() {
        if (busy) return;
        if (!WhisperStt.available()) { header.setText("محرّك Whisper غير متوفّر في هذه النسخة"); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 61); return;
        }
        busy = true;
        WhisperStt.installCrash(this);
        header.setText("① جارٍ تحميل النموذج (مرّة واحدة قد تطول)…");
        new Thread(() -> {
            long t0 = System.currentTimeMillis();
            stage("1-تحميل النموذج");
            boolean ready = WhisperStt.ensureLoaded(this);
            if (!ready) { stage("done"); h.post(() -> { busy = false; header.setText("تعذّر تحميل نموذج Whisper"); }); return; }
            long tLoad = System.currentTimeMillis() - t0;
            h.post(() -> header.setText("② 🔴 قل أمرًا الآن… (تحميل " + tLoad + "ms)"));
            long t1 = System.currentTimeMillis();
            stage("2-التقاط الصوت");
            short[] pcm = VoiceMatcher.record(this,3000);
            long tRec = System.currentTimeMillis() - t1;
            final int peak = VoiceMatcher.lastPeak; final String cfg = VoiceMatcher.lastConfig;
            if (peak < 400) { stage("done"); h.post(() -> { busy = false;
                header.setText("لا صوت (مستوى " + peak + " / " + cfg + ") — التقاط " + tRec + "ms"); }); return; }
            h.post(() -> header.setText("③ جارٍ التحليل… (التقاط " + tRec + "ms، صوت " + peak + ")"));
            long t2 = System.currentTimeMillis();
            stage("3-تحليل Whisper");
            String text = WhisperStt.transcribe(pcm, "ar");
            long tStt = System.currentTimeMillis() - t2;
            stage("done");
            Object[] m = WhisperStt.matchCommand(text);
            h.post(() -> {
                busy = false;
                String line = "سمعت: «" + (text.isEmpty() ? "—" : text) + "»";
                if (m != null) line += "\nالأمر: " + m[1] + String.format("  (%.2f)", (double) m[2]);
                else line += "\n(لا أمر مطابق)";
                line += "\nصوت " + peak + " / " + cfg + " · تحليل " + tStt + "ms";
                header.setText(line);
            });
        }).start();
    }

    private static String readSmall(java.io.File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[(int) Math.min(f.length(), 256)];
            int n = in.read(b); return n <= 0 ? "" : new String(b, 0, n, "UTF-8").trim();
        } catch (Throwable t) { return ""; }
    }

    private void stage(String s) {
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "whisper_stage.txt"))) {
            o.write(s.getBytes("UTF-8")); o.flush(); o.getFD().sync();
        } catch (Throwable ignored) {}
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] res) {
        if (rc == 61 && (res.length == 0 || res[0] != PackageManager.PERMISSION_GRANTED))
            Toast.makeText(this, "يلزم إذن الميكروفون للتدريب", Toast.LENGTH_LONG).show();
    }

    private Button small(String s, int color) {
        Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setBackgroundColor(color);
        b.setTextSize(13); b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(UiTheme.dp(this,4), 0, 0, 0); b.setLayoutParams(lp);
        return b;
    }
}
