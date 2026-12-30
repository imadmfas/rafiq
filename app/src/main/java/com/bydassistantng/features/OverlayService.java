package com.bydassistantng.features;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * الأزرار العائمة للتحكّم بالمكيف — a draggable, collapsible panel that floats over
 * the car's climate screen (com.byd.airconditioning) and operates its real
 * controls through the accessibility service, using the captured view ids.
 */
public class OverlayService extends Service {

    private static final String AC_PKG = "com.byd.airconditioning";
    // label, view-id (from the captured climate UI)
    private static final String[][] CONTROLS = {
            {"الطاقة", "front_ac_power_id"},
            {"حرارة السائق ▲", "main_arrow_plus_img"},
            {"حرارة السائق ▼", "main_arrow_minus_img"},
            {"حرارة الراكب ▲", "deputy_arrow_plus_img"},
            {"حرارة الراكب ▼", "deputy_arrow_minus_img"},
            {"المروحة ▲", "wind_max_id"},
            {"المروحة ▼", "wind_min_id"},
            {"تبريد أقصى", "max_cooling_id"},
            {"الكمبرسور", "ac_compressor_id"},
            {"تدوير الهواء", "cycle_mode_id"},
            {"هواء خارجي", "ventilation_id"},
            {"الهواء للوجه", "wind_mode_face_id"},
            {"الهواء للقدم", "wind_mode_foot_id"},
            {"ضباب أمامي", "front_defrost_id"},
            {"ضباب خلفي", "rear_defrost_id"},
    };

    private WindowManager wm;
    private View panel;
    private boolean whisperWarmed = false;
    private View grid;
    private boolean collapsed;

    @Override public IBinder onBind(Intent i) { return null; }

    public static final String ACTION_VOICE_NOW = "com.bydassistantng.VOICE_NOW";

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundSafe();
        // Whisper proved unusable on DiLink 2 (40–97 s per command, looping hallucinations), so move
        // everyone to Android's built-in SpeechRecognizer — the fast path SmartBYD itself uses.
        android.content.SharedPreferences sp = getSharedPreferences("byd", MODE_PRIVATE);
        if (!sp.getBoolean("engine_reset_v47", false)) {
            sp.edit().putString("voice_engine", "speech").putBoolean("engine_reset_v47", true).apply();
        }
        if (panel == null) showPanel();
        if (!whisperWarmed && "whisper".equals(sp.getString("voice_engine", "speech"))) {
            whisperWarmed = true;
            new Thread(() -> { WhisperStt.installCrash(this); WhisperStt.ensureLoaded(this); }).start();
        }
        if (intent != null && ACTION_VOICE_NOW.equals(intent.getAction())) {
            // Triggered by the steering-wheel voice/mic key (via the accessibility service).
            if (useWhisper(this) || VoiceMatcher.trainedCount(this) >= 2) startVoiceOffline();
            else Toast.makeText(this, "درّب الأوامر الصوتية أولًا", Toast.LENGTH_LONG).show();
        }
        return START_STICKY;
    }

    private void startForegroundSafe() {
        String ch = "overlay";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(ch, "التحكّم بالمكيف العائم", NotificationManager.IMPORTANCE_MIN));
        }
        Notification n = new Notification.Builder(this, ch)
                .setContentTitle("أزرار المكيف العائمة تعمل")
                .setSmallIcon(android.R.drawable.ic_menu_manage).build();
        try { startForeground(51, n); } catch (Exception ignored) { }
    }

    private void showPanel() {
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xEE12202E);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(6); box.setPadding(pad, pad, pad, pad);

        // header: title + collapse + close (drag handle)
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("❄ المكيف"); title.setTextColor(Color.WHITE); title.setTextSize(15);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        Button collapseBtn = mini("▾");
        Button closeBtn = mini("✖");
        header.addView(collapseBtn); header.addView(closeBtn);
        box.addView(header);

        // controls grid
        GridLayout g = new GridLayout(this);
        g.setColumnCount(2);
        g.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        for (String[] ctl : CONTROLS) g.addView(ctlBtn(ctl[0], ctl[1]));
        grid = g;
        box.addView(g);

        // voice command button
        Button voice = ctlBtnColor("🎤 أمر صوتي", null, 0xFF3A2E5A);
        voice.setOnClickListener(v -> startVoice());
        box.addView(voice);

        // capture row
        Button cap = ctlBtnColor("التقاط الواجهة", null, 0xFF1E5A46);
        cap.setOnClickListener(v -> capture());
        box.addView(cap);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                dp(240), WindowManager.LayoutParams.WRAP_CONTENT,
                type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(16); lp.y = dp(90);
        makeDraggable(header, box, lp);
        collapseBtn.setOnClickListener(v -> {
            collapsed = !collapsed;
            grid.setVisibility(collapsed ? View.GONE : View.VISIBLE);
            cap.setVisibility(collapsed ? View.GONE : View.VISIBLE);
            collapseBtn.setText(collapsed ? "▸" : "▾");
        });
        closeBtn.setOnClickListener(v -> stopSelf());
        panel = box;
        try { wm.addView(box, lp); } catch (Exception e) { Toast.makeText(this, "تعذّر عرض الأزرار", Toast.LENGTH_LONG).show(); stopSelf(); }
    }

    private Button ctlBtn(String label, String viewId) { return ctlBtnColor(label, viewId, 0xFF24405A); }

    private Button ctlBtnColor(String label, final String viewId, int color) {
        Button b = new Button(this);
        b.setText(label); b.setTextColor(Color.WHITE); b.setAllCaps(false); b.setTextSize(13);
        b.setBackgroundColor(color);
        b.setPadding(dp(4), dp(8), dp(4), dp(8));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = dp(112); lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        b.setLayoutParams(lp);
        if (viewId != null) b.setOnClickListener(v -> tapId(viewId));
        return b;
    }

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());

    // --- System climate quick-bar (overlays any screen; summoned from the nav-bar temperature) ---
    private static final String AC_STATE_ID  = "android:id/ac_bar_ac_state_layout_id";
    private static final String AC_DEFROST_ID= "android:id/ac_bar_defrost_layout_id";
    private static final String AC_WINDMODE_ID="android:id/ac_bar_wind_mode_layout_id";
    private static final String NAV_TEMP_L   = "com.android.systemui:id/left_temperature_layout";
    private static final String NAV_TEMP_R   = "com.android.systemui:id/right_temperature_layout";
    // Coordinates of the id-less stepper arrows inside the quick-bar (bar container y-centre ≈ 600).
    private static final int BAR_Y = 600;
    // Verified by on-car coordinate sweep: x=240 lowers the temperature; raise is just right of the value.
    private static final int TEMP_DOWN_X = 240, TEMP_UP_X = 315;   // left stepper  < 30 >
    private static final int FAN_DOWN_X  = 890, FAN_UP_X  = 1130;  // right stepper < 3❄ >

    /** Map a command's old climate-app view id to a quick-bar action, or null if the bar can't do it. */
    private String barAction(String shortId) {
        switch (shortId) {
            case "front_ac_power_id": return "AC";
            case "main_arrow_plus_img": return "TEMP_UP";
            case "main_arrow_minus_img": return "TEMP_DOWN";
            case "deputy_arrow_plus_img": return "TEMP_UP_R";
            case "deputy_arrow_minus_img": return "TEMP_DOWN_R";
            case "wind_max_id": return "FAN_UP";
            case "wind_min_id": return "FAN_DOWN";
            case "front_defrost_id": case "rear_defrost_id": return "DEFROST";
            default: return null;   // max cooling, recirc, face/foot, compressor → climate app
        }
    }

    private void tapId(final String shortId) {
        final ClimateAccessibilityService s = ClimateAccessibilityService.instance;
        if (s == null) { Toast.makeText(this, "فعّل خدمة الوصول أولًا", Toast.LENGTH_LONG).show(); return; }
        String action = barAction(shortId);
        if (action != null) { execViaBar(s, action); return; }   // control from any screen via the quick-bar
        // Controls the quick-bar lacks: open the climate app and tap there (fallback).
        if (s.tapByViewId(AC_PKG + ":id/" + shortId)) return;
        openClimate();
        waitAndTap(s, shortId, 0);
    }

    /** Recognise one command with Android's built-in SpeechRecognizer (what SmartBYD uses): fast,
     *  handles Iraqi Arabic, works offline when the language pack is present. Runs on the main thread. */
    private void startVoiceSpeech() {
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            aclog("SPEECH غير متاح على هذه السيارة");
            Toast.makeText(this, "تعرّف أندرويد غير متاح هنا — بدّل المحرّك من الإعدادات", Toast.LENGTH_LONG).show();
            return;
        }
        final android.speech.SpeechRecognizer sr = android.speech.SpeechRecognizer.createSpeechRecognizer(this);
        final long t0 = System.currentTimeMillis();
        android.content.Intent i = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar");
        i.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(android.speech.RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        sr.setRecognitionListener(new android.speech.RecognitionListener() {
            public void onResults(android.os.Bundle b) {
                finishSpeech(sr, b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION), System.currentTimeMillis() - t0);
            }
            public void onError(int e) {
                aclog("SPEECH error=" + e + " dt=" + (System.currentTimeMillis() - t0));
                Toast.makeText(OverlayService.this, "لم أسمع بوضوح (خطأ " + e + ")", Toast.LENGTH_SHORT).show();
                try { sr.destroy(); } catch (Exception ignored) {}
            }
            public void onReadyForSpeech(android.os.Bundle p) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float v) {}
            public void onBufferReceived(byte[] x) {}
            public void onEndOfSpeech() {}
            public void onPartialResults(android.os.Bundle p) {}
            public void onEvent(int t, android.os.Bundle p) {}
        });
        Toast.makeText(this, "🎤 قل الأمر الآن…", Toast.LENGTH_SHORT).show();
        try { sr.startListening(i); } catch (Exception ex) {
            aclog("SPEECH startListening فشل: " + ex);
            Toast.makeText(this, "تعذّر بدء التعرّف", Toast.LENGTH_SHORT).show(); try { sr.destroy(); } catch (Exception ignored) {}
        }
    }

    private void finishSpeech(android.speech.SpeechRecognizer sr, java.util.ArrayList<String> hits, long dt) {
        Object[] r = null; String heard = "";
        if (hits != null) for (String h : hits) {
            if (heard.isEmpty()) heard = h;
            Object[] m = WhisperStt.matchCommand(h);
            if (m != null) { r = m; heard = h; break; }
        }
        aclog("SPEECH سمع=\"" + heard + "\" dt=" + dt + " → " + (r == null ? "لا مطابقة" : r[1] + " [" + r[0] + "]"));
        if (r == null) {
            Toast.makeText(this, "سمعت: «" + heard + "» — لم يطابق أمرًا (" + dt + "ms)", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "سمعت: «" + heard + "» ← " + r[1] + " (" + dt + "ms)", Toast.LENGTH_LONG).show();
            tapId((String) r[0]);
        }
        try { sr.destroy(); } catch (Exception ignored) {}
    }

    /** Execute an AC action through the system quick-bar, which overlays the current screen.
     *  Our own floating panel sits on the left, over the temperature stepper, so we hide it for the
     *  duration of the action — otherwise a left-side (temperature) tap lands on our panel. */
    private void execViaBar(final ClimateAccessibilityService s, final String action) {
        final boolean passenger = action.endsWith("_R");
        final String side = passenger ? "right" : "left";
        if (panel != null) panel.setVisibility(android.view.View.GONE);
        s.tapByViewId(passenger ? NAV_TEMP_R : NAV_TEMP_L);   // summon the quick-bar over the current app
        handler.postDelayed(() -> doBarTap(s, action, side), 450);
        handler.postDelayed(() -> { if (panel != null) panel.setVisibility(android.view.View.VISIBLE); }, 1600);
    }

    private void doBarTap(final ClimateAccessibilityService s, final String action, final String side) {
        final boolean isTemp = action.startsWith("TEMP");
        final String before = isTemp ? s.readNavTemp(side) : null;
        boolean tapped;
        switch (action) {
            case "AC":        tapped = s.tapByViewId(AC_STATE_ID); break;
            case "DEFROST":   tapped = s.tapByViewId(AC_DEFROST_ID); break;
            case "TEMP_UP": case "TEMP_UP_R":   tapped = s.tapAt(TEMP_UP_X, BAR_Y); break;
            case "TEMP_DOWN": case "TEMP_DOWN_R": tapped = s.tapAt(TEMP_DOWN_X, BAR_Y); break;
            case "FAN_UP":    tapped = s.tapAt(FAN_UP_X, BAR_Y); break;
            case "FAN_DOWN":  tapped = s.tapAt(FAN_DOWN_X, BAR_Y); break;
            default: tapped = false;
        }
        aclog("  bar action=" + action + " tapped=" + tapped);
        if (!tapped) { Toast.makeText(this, "تعذّر إيجاد الشريط — أعد المحاولة", Toast.LENGTH_SHORT).show(); return; }
        if (isTemp) {
            handler.postDelayed(() -> {
                String now = s.readNavTemp(side);
                aclog("  temp " + side + ": " + before + " → " + now);
                Toast.makeText(this, "الحرارة: " + before + " ← " + now, Toast.LENGTH_LONG).show();
            }, 500);
        }
    }

    /** Poll for the climate screen to come to the front (up to ~3 s), then tap; retry opening if slow. */
    private void waitAndTap(final ClimateAccessibilityService s, final String shortId, final int tries) {
        String pkg = s.activePackage();
        if (pkg != null && pkg.contains("airconditioning")) {
            handler.postDelayed(() -> doTap(s, shortId), 250);   // small settle for the node tree
            return;
        }
        if (tries >= 20) {   // ~3 s with no climate screen
            Toast.makeText(this, "تعذّر فتح شاشة المكيف", Toast.LENGTH_SHORT).show();
            return;
        }
        if (tries == 6) openClimate();   // nudge again if it didn't come up
        handler.postDelayed(() -> waitAndTap(s, shortId, tries + 1), 150);
    }

    private void doTap(ClimateAccessibilityService s, String shortId) {
        boolean ok = s.tapByViewId(AC_PKG + ":id/" + shortId);
        if (!ok) Toast.makeText(this, "تعذّر الضغط على الزرّ — تأكّد أن شاشة المكيف ظاهرة", Toast.LENGTH_SHORT).show();
    }

    /** Best-effort launch of the car's climate app so its UI comes to the front. */
    private boolean openClimate() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(AC_PKG);
            if (i == null) {
                i = new Intent(Intent.ACTION_MAIN);
                i.setPackage(AC_PKG);
                i.addCategory(Intent.CATEGORY_LAUNCHER);
                java.util.List<android.content.pm.ResolveInfo> r = getPackageManager().queryIntentActivities(i, 0);
                if (r != null && !r.isEmpty()) {
                    android.content.pm.ActivityInfo a = r.get(0).activityInfo;
                    i = new Intent(Intent.ACTION_MAIN);
                    i.setClassName(a.packageName, a.name);
                } else i = null;
            }
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) { return false; }
    }

    private android.speech.SpeechRecognizer recognizer;

    /** Listen for an Arabic AC command and execute it by tapping the matching control. */
    private void startVoice() {
        if (ClimateAccessibilityService.instance == null) { Toast.makeText(this, "فعّل خدمة الوصول أولًا", Toast.LENGTH_LONG).show(); return; }
        // Prefer offline recognition (Whisper STT, or the trained matcher) — works without internet.
        if (useWhisper(this) || VoiceMatcher.trainedCount(this) >= 2) { startVoiceOffline(); return; }
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "درّب الأوامر الصوتية أولًا من «تدريب الأوامر الصوتية»", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            if (recognizer == null) recognizer = android.speech.SpeechRecognizer.createSpeechRecognizer(this);
            android.content.Intent i = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ar");
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            recognizer.setRecognitionListener(new android.speech.RecognitionListener() {
                public void onReadyForSpeech(android.os.Bundle b) { Toast.makeText(OverlayService.this, "تكلّم الآن…", Toast.LENGTH_SHORT).show(); }
                public void onResults(android.os.Bundle b) {
                    java.util.ArrayList<String> r = b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
                    if (r != null && !r.isEmpty()) handleCommand(r.get(0));
                    else Toast.makeText(OverlayService.this, "لم أفهم الأمر", Toast.LENGTH_SHORT).show();
                }
                public void onError(int e) { Toast.makeText(OverlayService.this, "تعذّر الاستماع (" + e + ")", Toast.LENGTH_SHORT).show(); }
                public void onBeginningOfSpeech() { } public void onEndOfSpeech() { }
                public void onRmsChanged(float v) { } public void onBufferReceived(byte[] x) { }
                public void onPartialResults(android.os.Bundle b) { } public void onEvent(int i, android.os.Bundle b) { }
            });
            recognizer.startListening(i);
        } catch (Exception e) { Toast.makeText(this, "تعذّر تشغيل التعرّف الصوتي", Toast.LENGTH_SHORT).show(); }
    }

    /** Offline: record, match against trained templates, and tap the best command. */
    /** Which recognition engine the voice button uses: "whisper" (real STT, default) or "match". */
    public static boolean useWhisper(Context c) {
        return !"match".equals(c.getSharedPreferences("byd", MODE_PRIVATE).getString("voice_engine", "whisper"));
    }

    private void startVoiceOffline() {
        // Android's built-in recogniser (fast, Iraqi Arabic, like SmartBYD) is the default engine.
        String engine = getSharedPreferences("byd", MODE_PRIVATE).getString("voice_engine", "speech");
        if ("speech".equals(engine)) { startVoiceSpeech(); return; }
        final boolean whisper = "whisper".equals(engine);
        Toast.makeText(this, "🎤 قل الأمر الآن…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            short[] pcm = VoiceMatcher.record(this, whisper ? 2200 : 1600);
            final int peak = VoiceMatcher.lastPeak;
            if (whisper) {
                final long t0 = System.currentTimeMillis();
                final boolean ready = WhisperStt.ensureLoaded(this);
                final String text = ready ? WhisperStt.transcribe(pcm, "ar") : "";
                final long dt = System.currentTimeMillis() - t0;
                final Object[] r = (text == null || text.isEmpty()) ? null : WhisperStt.matchCommand(text);
                handler.post(() -> {
                    if (peak < 400) { Toast.makeText(this, "المايكروفون لم يلتقط صوتًا (مستوى " + peak + ")", Toast.LENGTH_LONG).show(); return; }
                    if (!ready) { Toast.makeText(this, "محرّك Whisper غير جاهز", Toast.LENGTH_LONG).show(); return; }
                    if (text == null || text.isEmpty()) { Toast.makeText(this, "لم أسمع كلامًا واضحًا (" + dt + "ms)", Toast.LENGTH_LONG).show(); return; }
                    aclog("WHISPER سمع=\"" + text + "\" dt=" + dt + " → " + (r == null ? "لا مطابقة" : r[1] + " [" + r[0] + "]"));
                    if (r == null) { Toast.makeText(this, "سمعت: «" + text + "» — لم يطابق أمرًا (" + dt + "ms)", Toast.LENGTH_LONG).show(); return; }
                    Toast.makeText(this, "سمعت: «" + text + "» ← " + r[1] + " (" + dt + "ms)", Toast.LENGTH_LONG).show();
                    tapId((String) r[0]);
                });
                return;
            }
            float[][] feat = VoiceMatcher.mfcc(pcm);
            final Object[] r = feat.length < 4 ? null : VoiceMatcher.best(this, feat);
            handler.post(() -> {
                if (peak < 400) {
                    Toast.makeText(this, "المايكروفون لم يلتقط صوتًا (مستوى " + peak + " / " + VoiceMatcher.lastConfig
                            + ") — تحدّث بصوت أعلى أو قرّب المايك", Toast.LENGTH_LONG).show();
                    return;
                }
                aclog("MATCH peak=" + peak + " → " + (r == null ? "لا مطابقة" : r[1] + " [" + r[0] + "]"));
                if (r == null) { Toast.makeText(this, "لا توجد أوامر مدرَّبة — درّبها أولًا", Toast.LENGTH_SHORT).show(); return; }
                Toast.makeText(this, "تنفيذ: " + r[1], Toast.LENGTH_SHORT).show();
                tapId((String) r[0]);
            });
        }).start();
    }

    /** Map a spoken Arabic phrase to a climate control and execute it. */
    private void handleCommand(String text) {
        String t = text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا");
        String id = null; String label = text;
        boolean up = t.contains("ارفع") || t.contains("زد") || t.contains("زيد") || t.contains("اعلى") || t.contains("كثر");
        boolean down = t.contains("خفض") || t.contains("نزل") || t.contains("قلل") || t.contains("اقل") || t.contains("انقص");
        if (t.contains("مروحه") || t.contains("مروحة") || t.contains("هوا") && (t.contains("قوه") || t.contains("سرعه"))) {
            id = up ? "wind_max_id" : down ? "wind_min_id" : "wind_max_id";
        } else if (t.contains("حراره") || t.contains("حرارة") || t.contains("درجه") || t.contains("درجة") || t.contains("برد") && !t.contains("اقصى")) {
            if (t.contains("راكب")) id = up ? "deputy_arrow_plus_img" : "deputy_arrow_minus_img";
            else id = up ? "main_arrow_plus_img" : down ? "main_arrow_minus_img" : "main_arrow_plus_img";
        } else if ((t.contains("تبريد") && (t.contains("اقصى") || t.contains("اقصا") || t.contains("ماكس"))) || t.contains("ماكس")) {
            id = "max_cooling_id";
        } else if (t.contains("ضباب") || t.contains("تذويب") || t.contains("دفروست")) {
            id = t.contains("خلف") ? "rear_defrost_id" : "front_defrost_id";
        } else if (t.contains("تدوير") || t.contains("داخلي")) { id = "cycle_mode_id"; }
        else if (t.contains("خارجي") || t.contains("هوا نقي") || t.contains("تهويه")) { id = "ventilation_id"; }
        else if (t.contains("وجه")) { id = "wind_mode_face_id"; }
        else if (t.contains("قدم") || t.contains("رجل") || t.contains("ارجل")) { id = "wind_mode_foot_id"; }
        else if (t.contains("كمبرسور") || t.contains("ضاغط")) { id = "ac_compressor_id"; }
        else if (t.contains("مكيف") || t.contains("تكييف")) { id = "ac_key_layout_id"; }

        if (id == null) { Toast.makeText(this, "لم أتعرّف على أمر مكيف في: " + label, Toast.LENGTH_LONG).show(); return; }
        Toast.makeText(this, "تنفيذ: " + label, Toast.LENGTH_SHORT).show();
        tapId(id);
    }

    /** Append a diagnostic line to capture/ac_log.txt — the tester sends it so we see exactly
     *  what was recognised and executed, instead of reading tiny toasts off a video. */
    void aclog(String line) {
        try {
            java.io.File dir = getExternalFilesDir("capture");
            if (dir != null && !dir.exists()) dir.mkdirs();
            if (dir == null) return;
            java.io.File f = new java.io.File(dir, "ac_log.txt");
            try (java.io.FileWriter w = new java.io.FileWriter(f, true)) {
                w.write(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date()) + "  " + line + "\n");
            }
        } catch (Exception ignored) {}
    }

    private void capture() {
        ClimateAccessibilityService s = ClimateAccessibilityService.instance;
        if (s == null) { Toast.makeText(this, "فعّل خدمة الوصول أولًا", Toast.LENGTH_LONG).show(); return; }
        String path = s.captureAllWindows();   // dump every window (reveals the climate quick-panel)
        Toast.makeText(this, path != null ? "حُفظ التقاط كل النوافذ" : "تعذّر الالتقاط", Toast.LENGTH_LONG).show();
    }

    private Button mini(String s) {
        Button b = new Button(this);
        b.setText(s); b.setTextColor(Color.WHITE); b.setBackgroundColor(0x33FFFFFF);
        b.setPadding(dp(8), dp(2), dp(8), dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(3), 0, dp(3), 0); b.setLayoutParams(lp);
        return b;
    }

    private void makeDraggable(View handle, View root, WindowManager.LayoutParams lp) {
        handle.setOnTouchListener(new View.OnTouchListener() {
            int ix, iy; float tx, ty;
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN: ix = lp.x; iy = lp.y; tx = e.getRawX(); ty = e.getRawY(); return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = ix + (int) (e.getRawX() - tx); lp.y = iy + (int) (e.getRawY() - ty);
                        try { wm.updateViewLayout(root, lp); } catch (Exception ignored) { } return true;
                }
                return false;
            }
        });
    }

    @Override public void onDestroy() {
        super.onDestroy();
        if (panel != null && wm != null) { try { wm.removeView(panel); } catch (Exception ignored) { } panel = null; }
        if (recognizer != null) { try { recognizer.destroy(); } catch (Exception ignored) { } recognizer = null; }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
