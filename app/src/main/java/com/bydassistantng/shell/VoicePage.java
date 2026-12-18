package com.bydassistantng.shell;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;

/**
 * الصوت — teach the assistant your voice (15 commands per language, recorded on the car), how
 * commands are recognised, the wake word, and the microphone options.
 */
public class VoicePage implements Page {

    static final String[] LANGS = {"ar", "ku", "en"};
    static final String[] LANG_NAMES = {"العربية", "كوردي", "English"};
    static final String[][] COMMANDS = {
            {"شغّل المكيف", "طفّي المكيف", "برّد السيارة", "افتح الشباك", "سكّر الشباك", "افتح فتحة السقف", "سكّر فتحة السقف",
                    "شغّل الراديو", "الأغنية التالية", "علّي الصوت", "نزّل الصوت", "وضع رياضي", "وضع اقتصادي", "خذني للبيت", "كم الشحن"},
            {"کولەر هەڵبکە", "کولەر بکوژێنەوە", "ئۆتۆمبێلەکە سارد بکەوە", "پەنجەرە بکەوە", "پەنجەرە دابخە", "سەقف بکەوە", "سەقف دابخە",
                    "ڕادیۆ هەڵبکە", "گۆرانی دواتر", "دەنگ بەرز بکەوە", "دەنگ نزم بکەوە", "دۆخی وەرزشی", "دۆخی ئابووری", "بمبە بۆ ماڵەوە", "پاتری چەندە"},
            {"Turn on the AC", "Turn off the AC", "Cool the car", "Open the window", "Close the window", "Open the sunroof", "Close the sunroof",
                    "Play the radio", "Next song", "Volume up", "Volume down", "Sport mode", "Eco mode", "Take me home", "Battery level"},
    };

    private final ShellActivity a;
    private final ScrollView scroll;
    private final LinearLayout body;
    private int lang = 0;
    private int cmd = 0;
    private volatile boolean recording;
    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaPlayer player;

    VoicePage(ShellActivity a) {
        this.a = a;
        scroll = new ScrollView(a);
        body = Ui.col(a);
        int p = Ui.dp(a, 12);
        body.setPadding(Ui.dp(a, 64), p, Ui.dp(a, 64), p);
        scroll.addView(body);
    }

    @Override public View view() { return scroll; }

    @Override public void onShow() { cmd = firstMissing(lang); build(); }

    @Override public void onHide() { if (player != null) { player.release(); player = null; } }

    static File dir(android.content.Context c, String lang) {
        File d = new File(c.getFilesDir(), "voice/" + lang);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static File file(android.content.Context c, String lang, int i) { return new File(dir(c, lang), i + ".wav"); }

    private int done(int l) {
        int n = 0;
        for (int i = 0; i < 15; i++) if (file(a, LANGS[l], i).exists()) n++;
        return n;
    }

    private int firstMissing(int l) {
        for (int i = 0; i < 15; i++) if (!file(a, LANGS[l], i).exists()) return i;
        return 0;
    }

    private void build() {
        body.removeAllViews();
        body.addView(Ui.text(a, "التدريب", 22, Ui.TEXT, true));

        // ---- training card ----
        LinearLayout train = Ui.card(a);
        int total = done(0) + done(1) + done(2);
        train.addView(Ui.listRow(a, "✨", "علّم الذكاء الاصطناعي صوتك", total == 0 ? "لم يتعلّم بعد" : "تعلّم " + total + " تسجيلًا", null));
        LinearLayout steps = Ui.row(a);
        String[] st = {"اقرأ الأوامر", "يتعلّم صوتك", "قل أي أمر"};
        for (int i = 0; i < 3; i++) {
            TextView t = Ui.text(a, (i + 1) + "\n" + st[i], 12, i == 0 || total > 0 && i == 1 ? Ui.ACCENT : Ui.MUTED, true);
            t.setGravity(Gravity.CENTER);
            steps.addView(t, Ui.weight(1));
        }
        train.addView(steps);
        LinearLayout langs = Ui.row(a);
        langs.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
        for (int l = 0; l < 3; l++) {
            final int li = l;
            TextView t = Ui.text(a, LANG_NAMES[l] + "\n" + done(l) + "/15" + (done(l) == 15 ? " ✓" : ""), 13, l == lang ? 0xFFFFFFFF : Ui.TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8));
            t.setBackground(l == lang ? Ui.round(a, Ui.ACCENT, 12) : Ui.round(a, Ui.CARD2, 12));
            t.setOnClickListener(v -> { lang = li; cmd = firstMissing(li); build(); });
            LinearLayout.LayoutParams lp = Ui.weight(1);
            lp.setMargins(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
            langs.addView(t, lp);
        }
        train.addView(langs);

        LinearLayout say = Ui.col(a);
        say.setGravity(Gravity.CENTER);
        say.setBackground(Ui.round(a, Ui.CARD2, 14));
        int p = Ui.dp(a, 14);
        say.setPadding(p, p, p, p);
        say.addView(center(Ui.text(a, "قل:", 13, Ui.MUTED, false)));
        say.addView(center(Ui.text(a, COMMANDS[lang][cmd], 22, Ui.TEXT, true)));
        LinearLayout actions = Ui.row(a);
        actions.setGravity(Gravity.CENTER);
        actions.setPadding(0, Ui.dp(a, 10), 0, 0);
        TextView rec = Ui.pill(a, recording ? "● يسجّل…" : "🎤 سجّل (ثانيتان)", recording ? Ui.RED : Ui.ACCENT, this::record);
        actions.addView(rec);
        if (file(a, LANGS[lang], cmd).exists()) {
            TextView play = Ui.pill(a, "▶ استمع", Ui.CARD, () -> play(file(a, LANGS[lang], cmd)));
            play.setTextColor(Ui.TEXT);
            LinearLayout.LayoutParams pl = Ui.lp(-2, -2);
            pl.setMarginStart(Ui.dp(a, 8));
            actions.addView(play, pl);
        }
        TextView next = Ui.pill(a, "التالي ‹", Ui.CARD, () -> { cmd = (cmd + 1) % 15; build(); });
        next.setTextColor(Ui.TEXT);
        LinearLayout.LayoutParams nl = Ui.lp(-2, -2);
        nl.setMarginStart(Ui.dp(a, 8));
        actions.addView(next, nl);
        say.addView(actions);
        say.addView(center(Ui.text(a, "الأمر " + (cmd + 1) + " من 15", 12, Ui.MUTED, false)));
        LinearLayout.LayoutParams sl = Ui.lp(-1, -2);
        sl.setMargins(Ui.dp(a, 6), 0, Ui.dp(a, 6), Ui.dp(a, 6));
        train.addView(say, sl);
        Ui.addCard(body, train);

        // ---- recognition ----
        body.addView(Ui.section(a, "طريقة فهم الأوامر"));
        GridLayout g = new GridLayout(a);
        g.setColumnCount(2);
        g.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        String[][] modes = {
                {"ai", "✨", "الذكاء الاصطناعي", "يعرف صوتك ويفهم كل الأوامر، يحتاج إنترنت"},
                {"smart", "🧠", "التعرّف الذكي", "لا يحتاج تدريبًا، يستغرق ثانية أو اثنتين"},
                {"mine", "🎙️", "تسجيلاتي", "يطابق صوتك مع تسجيلاتك، فوري ودون إنترنت"},
                {"both", "∞", "كلاهما", "تسجيلاتك تجيب فورًا، والذكاء الاصطناعي يتولّى الباقي"},
        };
        String cur = Ui.prefs(a).getString("recog_mode", "both");
        int cw = (a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 128)) / 2 - Ui.dp(a, 10);
        for (String[] m : modes) {
            LinearLayout c = Ui.col(a);
            boolean on = m[0].equals(cur);
            c.setBackground(on ? Ui.stroke(a, Ui.CARD, Ui.ACCENT, 14) : Ui.round(a, Ui.CARD, 14));
            c.setPadding(p, p, p, p);
            c.addView(Ui.text(a, m[1] + "  " + m[2] + (on ? "  ●" : ""), 15, Ui.TEXT, true));
            c.addView(Ui.text(a, m[3], 12, Ui.MUTED, false));
            c.setOnClickListener(v -> { Ui.prefs(a).edit().putString("recog_mode", m[0]).apply(); build(); });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cw;
            lp.setMargins(Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5), Ui.dp(a, 5));
            g.addView(c, lp);
        }
        body.addView(g);

        LinearLayout more = Ui.card(a);
        more.addView(Ui.switchRow(a, "🧠", "يتذكّر أوامرك", "يحفظ الأوامر التي تقولها كثيرًا ليفهمها أسرع", "remember_cmds", true, null));
        more.addView(Ui.divider(a));
        more.addView(Ui.block(a, "🌐", "اللغة", "اللغة التي تسمع بها كل الطرق. «تلقائي» يتبع لغة التطبيق",
                Ui.segmented(a, "voice_lang", "auto", new String[]{"auto", "ar", "ku", "en"}, new String[]{"تلقائي", "عربي", "كردي", "إنجليزي"}, null)));
        Ui.addCard(body, more);

        // ---- wake word ----
        body.addView(Ui.section(a, "طرق بدء الاستماع"));
        LinearLayout wake = Ui.card(a);
        Switch ws = new Switch(a);
        ws.setChecked(Ui.prefs(a).getBoolean("wake_on", false));
        Ui.tint(ws);
        ws.setOnCheckedChangeListener((b, on) -> Ui.prefs(a).edit().putBoolean("wake_on", on).apply());
        wake.addView(Ui.listRow(a, "👋", "كلمة التنبيه «مرحبا BYD»", "قلها في أي وقت ليبدأ الاستماع", ws));
        String[][] words = {{"العربية", "مرحبا بي واي دي"}, {"كوردي", "سڵاو بی وای دی"}, {"English", "Hello BYD"}};
        for (String[] w : words) { wake.addView(Ui.divider(a)); wake.addView(Ui.listRow(a, "🗣️", w[0], w[1], null)); }
        wake.addView(Ui.divider(a));
        wake.addView(Ui.block(a, "🎚️", "حساسية كلمة التنبيه", "صارمة: أقل استجابات خاطئة. مرنة: تلتقط الكلمة من بعيد",
                Ui.segmented(a, "wake_sens", "normal", new String[]{"strict", "normal", "loose"}, new String[]{"صارمة", "عادية", "مرنة"}, null)));
        wake.addView(Ui.block(a, "⏳", "مدة انتظار أمرك", "كم ينتظر بعد كلمة التنبيه",
                Ui.segmented(a, "wake_wait", "8", new String[]{"5", "8", "10", "15"}, new String[]{"5 ث", "8 ث", "10 ث", "15 ث"}, null)));
        Ui.addCard(body, wake);

        // ---- microphone ----
        body.addView(Ui.section(a, "الميكروفون"));
        LinearLayout mic = Ui.card(a);
        mic.addView(Ui.switchRow(a, "🎤", "زر المايك العام", "يعمل من أي شاشة", "mic_global", true, null));
        mic.addView(Ui.switchRow(a, "⏸", "أوقف الموسيقى والأصوات مؤقتًا أثناء كلامي", null, "mic_duck", true, null));
        mic.addView(Ui.switchRow(a, "🧏", "استجب لصوتي فقط", "مأخوذ من تسجيلات تدريبك؛ يتجاهل أصوات الركاب والراديو", "mic_my_voice", false, null));
        mic.addView(Ui.switchRow(a, "🔇", "تقليل الضوضاء", "يزيل صوت الهواء والطريق والمكيف قبل أن يسمعه الذكاء الاصطناعي", "mic_noise", true, null));
        mic.addView(Ui.switchRow(a, "💺", "مقعد السائق فقط", "يحتاج ميكروفونين في السيارة", "mic_driver", false, null));
        mic.addView(Ui.switchRow(a, "🚗", "تتبّع السيارة", "عند السرعة أو فتح النافذة يرفع حساسية الميكروفون", "mic_follow_car", false, null));
        mic.addView(Ui.switchRow(a, "✨", "إزالة الضوضاء بالذكاء الاصطناعي", "شبكة صغيرة على الجهاز تزيل المطر والمساحات والهواء", "mic_ai_noise", false, null));
        Ui.addCard(body, mic);

        // ---- my recordings ----
        body.addView(Ui.section(a, "تسجيلاتي"));
        LinearLayout list = Ui.card(a);
        int shown = 0;
        for (int l = 0; l < 3; l++) {
            for (int i = 0; i < 15; i++) {
                File f = file(a, LANGS[l], i);
                if (!f.exists()) continue;
                if (shown++ > 0) list.addView(Ui.divider(a));
                LinearLayout acts = Ui.row(a);
                acts.addView(Ui.pill(a, "▶", Ui.ACCENT, () -> play(f)));
                TextView del = Ui.pill(a, "حذف", Ui.RED, () -> { if (f.delete()) build(); });
                LinearLayout.LayoutParams dl = Ui.lp(-2, -2);
                dl.setMarginStart(Ui.dp(a, 6));
                acts.addView(del, dl);
                list.addView(Ui.listRow(a, "🎙️", COMMANDS[l][i], LANG_NAMES[l], acts));
            }
        }
        if (shown == 0) list.addView(Ui.listRow(a, "ℹ️", "لا توجد تسجيلات بعد", "سجّل الأوامر من بطاقة التدريب في الأعلى", null));
        Ui.addCard(body, list);
    }

    private View center(TextView t) { t.setGravity(Gravity.CENTER); return t; }

    private void record() {
        if (recording) return;
        if (a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 11);
            return;
        }
        recording = true;
        build();
        File out = file(a, LANGS[lang], cmd);
        new Thread(() -> {
            boolean ok = recordWav(out, 2200);
            h.post(() -> {
                recording = false;
                if (ok) cmd = firstMissing(lang) == cmd ? (cmd + 1) % 15 : firstMissing(lang);
                else a.say("تعذّر التسجيل");
                build();
            });
        }).start();
    }

    /** Records 16 kHz mono PCM for ms milliseconds into a WAV file. */
    static boolean recordWav(File out, int ms) {
        int rate = 16000;
        int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord r = null;
        try {
            r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, rate));
            int bytes = rate * 2 * ms / 1000;
            byte[] pcm = new byte[bytes];
            r.startRecording();
            int got = 0;
            while (got < bytes) {
                int n = r.read(pcm, got, Math.min(4096, bytes - got));
                if (n <= 0) break;
                got += n;
            }
            r.stop();
            try (FileOutputStream fo = new FileOutputStream(out)) {
                fo.write(new byte[44]);
                fo.write(pcm, 0, got);
            }
            try (RandomAccessFile raf = new RandomAccessFile(out, "rw")) {
                raf.seek(0);
                raf.writeBytes("RIFF");
                raf.writeInt(Integer.reverseBytes(36 + got));
                raf.writeBytes("WAVEfmt ");
                raf.writeInt(Integer.reverseBytes(16));
                raf.writeShort(Short.reverseBytes((short) 1));
                raf.writeShort(Short.reverseBytes((short) 1));
                raf.writeInt(Integer.reverseBytes(rate));
                raf.writeInt(Integer.reverseBytes(rate * 2));
                raf.writeShort(Short.reverseBytes((short) 2));
                raf.writeShort(Short.reverseBytes((short) 16));
                raf.writeBytes("data");
                raf.writeInt(Integer.reverseBytes(got));
            }
            return got > 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (r != null) r.release();
        }
    }

    private void play(File f) {
        try {
            if (player != null) player.release();
            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());
            player.prepare();
            player.start();
        } catch (Exception e) {
            a.say("تعذّر التشغيل");
        }
    }
}
