package com.bydassistantng.features;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * مطابِق الأوامر الصوتية المحلّي — fully offline voice command matching (no Google,
 * no internet): records a short clip, extracts MFCC features, and compares against
 * the user's trained templates with DTW. This is the SmartBYD-style approach: the
 * user records each command once, then spoken audio is matched by similarity.
 */
public final class VoiceMatcher {
    private VoiceMatcher() {}

    public static final int SR = 16000;
    // label, climate view-id (short). One template per command, trained by the user.
    // {label, climate view-id, synonyms separated by | } — synonyms raise recognition accuracy a lot.
    public static final String[][] COMMANDS = {
            {"شغّل أو أطفئ المكيف", "front_ac_power_id", "شغل المكيف|شغّل المكيف|فتح المكيف|شغل التكييف|شغل التبريد|طفي المكيف|اطفئ المكيف|سكر المكيف|وقف المكيف|شغل الاي سي"},
            {"ارفع الحرارة", "main_arrow_plus_img", "زد الحرارة|ارفع الحرارة|زيد الحرارة|رفع الحرارة|سخن|دفي|زد التدفئة"},
            {"اخفض الحرارة", "main_arrow_minus_img", "نزل الحرارة|اخفض الحرارة|قلل الحرارة|تخفيض الحرارة|برد|زد البرودة"},
            {"ارفع حرارة الراكب", "deputy_arrow_plus_img", "زد حرارة الراكب|ارفع حرارة الراكب|دفي الراكب|حرارة الراكب اكثر"},
            {"اخفض حرارة الراكب", "deputy_arrow_minus_img", "نزل حرارة الراكب|اخفض حرارة الراكب|برد الراكب|حرارة الراكب اقل"},
            {"زد المروحة", "wind_max_id", "زد المروحة|ارفع المروحة|زيد الهواء|قوي المروحة|زد سرعة الهواء"},
            {"قلّل المروحة", "wind_min_id", "قلل المروحة|نزل المروحة|خفف الهواء|اضعف المروحة|قلل سرعة الهواء"},
            {"تبريد أقصى", "max_cooling_id", "تبريد اقصى|اقصى تبريد|تبريد كامل|برد بسرعة|تبريد سريع"},
            {"الضباب الأمامي", "front_defrost_id", "الضباب الامامي|ازالة ضباب امامي|الزجاج الامامي|ديفروست امامي"},
            {"الضباب الخلفي", "rear_defrost_id", "الضباب الخلفي|ازالة ضباب خلفي|الزجاج الخلفي|ديفروست خلفي"},
            {"تدوير الهواء", "cycle_mode_id", "تدوير الهواء|هواء داخلي|اعادة التدوير|تدوير داخلي"},
            {"هواء خارجي", "ventilation_id", "هواء خارجي|ادخال هواء|تهوية|هواء من برا"},
            {"الهواء للوجه", "wind_mode_face_id", "الهواء للوجه|هواء على الوجه|وجه"},
            {"الهواء للقدم", "wind_mode_foot_id", "الهواء للقدم|هواء على الرجل|قدم|ارجل"},
            {"الكمبرسور", "ac_compressor_id", "الكمبرسور|الكومبرسور|كمبروسر|ضاغط المكيف"},
    };

    public static String labelFor(String viewId) {
        for (String[] c : COMMANDS) if (c[1].equals(viewId)) return c[0];
        return viewId;
    }

    // ---------- recording ----------
    /** Peak amplitude (0..32767) of the most recent record() call — for diagnostics. */
    public static volatile int lastPeak = 0;
    /** Audio source actually used in the most recent record() call. */
    public static volatile String lastSource = "-";

    /** The capture config that actually produced sound (for diagnostics / reuse). */
    public static volatile String lastConfig = "-";
    private static int okSource = -1, okRate = 0, okCh = 0; // cached winning combo
    private static Context appCtx;

    /** Legacy entry (no audio-focus). Prefer {@link #record(Context,int)}. */
    public static short[] record(int ms) { return record(appCtx, ms); }

    /**
     * Record `ms` ms and return it as 16 kHz mono PCM.
     *
     * Car head units (BYD DiLink) hand the microphone to the system voice service and expose it
     * only at a specific sample-rate/channel, and apps get silence unless they hold audio focus.
     * So we grab transient audio focus, then probe source×rate×channel combinations, keep the one
     * that actually carries sound, cache it, and resample/downmix the result to 16 kHz mono.
     */
    public static short[] record(Context c, int ms) {
        if (c != null) appCtx = c.getApplicationContext();
        if (okRate == 0) loadCfg();          // restore a previously-working combo across launches
        Object focus = requestFocus();
        try {
            // 1) reuse a previously-working combo (no re-probing → no audio-driver stress)
            if (okRate > 0) {
                short[] pcm = captureCfg(okSource, okRate, okCh, ms);
                if (peakOf(pcm) >= 200) { setDiag(okSource, okRate, okCh, peakOf(pcm)); return trim(pcm); }
            }
            // 2) probe combos (mono only — stereo upsets some car audio HALs)
            int[] sources = { MediaRecorder.AudioSource.MIC,
                              MediaRecorder.AudioSource.VOICE_RECOGNITION,
                              MediaRecorder.AudioSource.DEFAULT };
            int[] rates = { 48000, 16000 };
            int[] chans = { AudioFormat.CHANNEL_IN_MONO };
            short[] best = new short[SR * ms / 1000]; int bestPeak = -1;
            int bS = MediaRecorder.AudioSource.MIC, bR = 0, bC = 0;
            for (int ch : chans) for (int rate : rates) for (int src : sources) {
                short[] probe = captureCfg(src, rate, ch, 250);
                int pk = peakOf(probe);
                if (pk > bestPeak) { bestPeak = pk; bS = src; bR = rate; bC = ch; }
                if (pk >= 700) { okSource = src; okRate = rate; okCh = ch; saveCfg();
                    short[] full = captureCfg(src, rate, ch, ms);
                    setDiag(src, rate, ch, peakOf(full)); return trim(full); }
            }
            // nothing crossed the bar — use the loudest combo we saw
            if (bR > 0) { okSource = bS; okRate = bR; okCh = bC; saveCfg();
                short[] full = captureCfg(bS, bR, bC, ms);
                setDiag(bS, bR, bC, peakOf(full)); return trim(full); }
            setDiag(bS, 0, 0, 0);
            return best;
        } finally {
            abandonFocus(focus);
        }
    }

    private static void loadCfg() {
        try {
            if (appCtx == null) return;
            SharedPreferences p = appCtx.getSharedPreferences("mic_cfg", Context.MODE_PRIVATE);
            int r = p.getInt("rate", 0);
            if (r > 0) { okSource = p.getInt("src", MediaRecorder.AudioSource.MIC); okRate = r; okCh = p.getInt("ch", AudioFormat.CHANNEL_IN_MONO); }
        } catch (Throwable ignored) {}
    }

    private static void saveCfg() {
        try {
            if (appCtx == null) return;
            appCtx.getSharedPreferences("mic_cfg", Context.MODE_PRIVATE).edit()
                    .putInt("src", okSource).putInt("rate", okRate).putInt("ch", okCh).apply();
        } catch (Throwable ignored) {}
    }

    private static void setDiag(int src, int rate, int ch, int peak) {
        lastPeak = Math.max(0, peak);
        lastSource = srcName(src);
        lastConfig = srcName(src) + "@" + (rate / 1000) + "k/" + (ch == AudioFormat.CHANNEL_IN_STEREO ? "st" : "mo");
    }

    private static int peakOf(short[] b) { int p = 0; for (short v : b) { int a = Math.abs(v); if (a > p) p = a; } return p; }

    private static String srcName(int s) {
        if (s == MediaRecorder.AudioSource.VOICE_RECOGNITION) return "VR";
        if (s == MediaRecorder.AudioSource.MIC) return "MIC";
        if (s == MediaRecorder.AudioSource.DEFAULT) return "DEF";
        if (s == MediaRecorder.AudioSource.VOICE_COMMUNICATION) return "VC";
        if (s == MediaRecorder.AudioSource.UNPROCESSED) return "UNP";
        return "?";
    }

    /** Capture at (source,rate,channel) then downmix+resample to 16 kHz mono. */
    private static short[] captureCfg(int source, int rate, int channel, int ms) {
        boolean stereo = channel == AudioFormat.CHANNEL_IN_STEREO;
        int chCount = stereo ? 2 : 1;
        int rawTotal = rate * ms / 1000 * chCount;
        short[] raw = new short[rawTotal];
        AudioRecord rec = null;
        int got = 0;
        try {
            int min = AudioRecord.getMinBufferSize(rate, channel, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) return new short[SR * ms / 1000];
            rec = new AudioRecord(source, rate, channel, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, rate));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) return new short[SR * ms / 1000];
            rec.startRecording();
            while (got < rawTotal) {
                int n = rec.read(raw, got, Math.min(4096, rawTotal - got));
                if (n <= 0) break;
                got += n;
            }
        } catch (Throwable t) {
            return new short[SR * ms / 1000];
        } finally {
            if (rec != null) { try { rec.stop(); } catch (Exception ignored) {} rec.release(); }
        }
        // downmix to mono
        int monoN = got / chCount;
        short[] mono = new short[monoN];
        if (stereo) for (int i = 0; i < monoN; i++) mono[i] = (short) ((raw[2*i] + raw[2*i+1]) / 2);
        else System.arraycopy(raw, 0, mono, 0, monoN);
        // resample to 16 kHz
        if (rate == SR) return mono;
        int outN = (int) ((long) monoN * SR / rate);
        short[] out = new short[outN];
        for (int i = 0; i < outN; i++) {
            double srcPos = (double) i * rate / SR;
            int i0 = (int) srcPos; int i1 = Math.min(i0 + 1, monoN - 1);
            double f = srcPos - i0;
            out[i] = (short) (mono[i0] * (1 - f) + mono[i1] * f);
        }
        return out;
    }

    // ---- transient audio focus: the car releases the mic from its own voice service to us ----
    private static Object requestFocus() {
        try {
            if (appCtx == null) return null;
            AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return null;
            if (Build.VERSION.SDK_INT >= 26) {
                AudioFocusRequest r = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .build();
                am.requestAudioFocus(r);
                return r;
            } else {
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE);
                return Boolean.TRUE;
            }
        } catch (Throwable t) { return null; }
    }

    private static void abandonFocus(Object f) {
        try {
            if (appCtx == null || f == null) return;
            AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= 26 && f instanceof AudioFocusRequest) am.abandonAudioFocusRequest((AudioFocusRequest) f);
            else am.abandonAudioFocus(null);
        } catch (Throwable ignored) {}
    }

    /** Keep the spoken (high-energy) region. */
    private static short[] trim(short[] pcm) {
        int frame = 400, hop = 160;
        int nf = Math.max(1, (pcm.length - frame) / hop);
        double[] e = new double[nf];
        double max = 1e-9;
        for (int i = 0; i < nf; i++) {
            double s = 0; int st = i * hop;
            for (int j = 0; j < frame; j++) { double v = pcm[st + j]; s += v * v; }
            e[i] = s; if (s > max) max = s;
        }
        double thr = max * 0.04;
        int lo = 0; while (lo < nf && e[lo] < thr) lo++;
        int hi = nf - 1; while (hi > lo && e[hi] < thr) hi--;
        if (hi <= lo) return pcm;
        int s = Math.max(0, lo * hop - hop), en = Math.min(pcm.length, hi * hop + frame + hop);
        short[] out = new short[en - s];
        System.arraycopy(pcm, s, out, 0, out.length);
        return out;
    }

    // ---------- MFCC ----------
    private static final int NFFT = 512, FRAME = 400, HOP = 160, NMEL = 26, NCEP = 13;

    public static float[][] mfcc(short[] pcm) {
        if (pcm.length < FRAME) return new float[0][];
        // pre-emphasis
        double[] x = new double[pcm.length];
        x[0] = pcm[0];
        for (int i = 1; i < pcm.length; i++) x[i] = pcm[i] - 0.97 * pcm[i - 1];
        int nframes = 1 + (x.length - FRAME) / HOP;
        if (nframes < 1) return new float[0][];
        double[][] mel = melFilters();
        double[] window = new double[FRAME];
        for (int i = 0; i < FRAME; i++) window[i] = 0.54 - 0.46 * Math.cos(2 * Math.PI * i / (FRAME - 1));
        float[][] out = new float[nframes][NCEP];
        double[] re = new double[NFFT], im = new double[NFFT];
        for (int f = 0; f < nframes; f++) {
            int st = f * HOP;
            java.util.Arrays.fill(re, 0); java.util.Arrays.fill(im, 0);
            for (int i = 0; i < FRAME; i++) re[i] = x[st + i] * window[i];
            fft(re, im);
            double[] pow = new double[NFFT / 2 + 1];
            for (int i = 0; i <= NFFT / 2; i++) pow[i] = (re[i] * re[i] + im[i] * im[i]) / NFFT;
            double[] logMel = new double[NMEL];
            for (int m = 0; m < NMEL; m++) {
                double s = 0;
                for (int i = 0; i <= NFFT / 2; i++) s += pow[i] * mel[m][i];
                logMel[m] = Math.log(s + 1e-10);
            }
            // DCT-II
            for (int k = 0; k < NCEP; k++) {
                double s = 0;
                for (int m = 0; m < NMEL; m++) s += logMel[m] * Math.cos(Math.PI * k * (m + 0.5) / NMEL);
                out[f][k] = (float) s;
            }
        }
        // cepstral mean normalization
        float[] mean = new float[NCEP];
        for (float[] fr : out) for (int k = 0; k < NCEP; k++) mean[k] += fr[k];
        for (int k = 0; k < NCEP; k++) mean[k] /= out.length;
        for (float[] fr : out) for (int k = 0; k < NCEP; k++) fr[k] -= mean[k];
        // append delta (velocity) features, weighted up, so consonant transitions that tell
        // apart near-identical commands (ارفع / اخفض, شغّل / أطفئ) weigh on the match
        int T = out.length;
        float[][] full = new float[T][NCEP * 2];
        for (int t = 0; t < T; t++) {
            int tm = Math.max(0, t - 1), tp = Math.min(T - 1, t + 1);
            for (int k = 0; k < NCEP; k++) {
                full[t][k] = out[t][k];
                full[t][NCEP + k] = (out[tp][k] - out[tm][k]) * (float) DELTA_W;
            }
        }
        return full;
    }
    private static final double DELTA_W = 2.0;   // weight on delta features
    private static final int ONSET = 45;         // ~0.45s: the leading verb that distinguishes a pair
    private static final double ONSET_W = 1.3;    // extra weight on the onset distance

    private static double[][] melFilters() {
        double lowMel = mel(0), highMel = mel(SR / 2.0);
        double[] pts = new double[NMEL + 2];
        for (int i = 0; i < pts.length; i++) pts[i] = invMel(lowMel + (highMel - lowMel) * i / (NMEL + 1));
        int[] bin = new int[pts.length];
        for (int i = 0; i < pts.length; i++) bin[i] = (int) Math.floor((NFFT + 1) * pts[i] / SR);
        double[][] fb = new double[NMEL][NFFT / 2 + 1];
        for (int m = 1; m <= NMEL; m++) {
            for (int k = bin[m - 1]; k < bin[m]; k++) if (k >= 0 && k <= NFFT / 2 && bin[m] != bin[m - 1]) fb[m - 1][k] = (double) (k - bin[m - 1]) / (bin[m] - bin[m - 1]);
            for (int k = bin[m]; k < bin[m + 1]; k++) if (k >= 0 && k <= NFFT / 2 && bin[m + 1] != bin[m]) fb[m - 1][k] = (double) (bin[m + 1] - k) / (bin[m + 1] - bin[m]);
        }
        return fb;
    }
    private static double mel(double f) { return 2595 * Math.log10(1 + f / 700); }
    private static double invMel(double m) { return 700 * (Math.pow(10, m / 2595) - 1); }

    /** In-place iterative radix-2 FFT (NFFT is a power of two). */
    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            double wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = i + k + len / 2;
                    double tr = re[b] * cr - im[b] * ci, ti = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - tr; im[b] = im[a] - ti;
                    re[a] += tr; im[a] += ti;
                    double ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr;
                }
            }
        }
    }

    // ---------- DTW ----------
    public static double dtw(float[][] a, float[][] b) {
        int n = a.length, m = b.length;
        if (n == 0 || m == 0) return Double.MAX_VALUE;
        double[] prev = new double[m + 1], cur = new double[m + 1];
        java.util.Arrays.fill(prev, Double.MAX_VALUE); prev[0] = 0;
        for (int i = 1; i <= n; i++) {
            cur[0] = Double.MAX_VALUE;
            for (int j = 1; j <= m; j++) {
                double d = dist(a[i - 1], b[j - 1]);
                double best = Math.min(prev[j], Math.min(cur[j - 1], prev[j - 1]));
                cur[j] = d + best;
            }
            double[] t = prev; prev = cur; cur = t;
        }
        return prev[m] / (n + m);
    }
    private static double dist(float[] a, float[] b) {
        double s = 0; for (int k = 0; k < a.length; k++) { double d = a[k] - b[k]; s += d * d; } return Math.sqrt(s);
    }

    // ---------- storage ----------
    /** First n frames (for onset-focused matching). */
    private static float[][] head(float[][] a, int n) {
        if (a.length <= n) return a;
        float[][] h = new float[n][]; System.arraycopy(a, 0, h, 0, n); return h;
    }
    // "voice2": feature dimension changed (static+delta), so old single-dim templates are ignored
    private static File dir(Context c) { File d = new File(c.getFilesDir(), "voice2"); if (!d.exists()) d.mkdirs(); return d; }
    private static File file(Context c, String key) { return new File(dir(c), key + ".mfc"); }

    private static final int MAX_TPL = 3;   // keep up to 3 voice samples per command for accuracy
    private static final int MAGIC = -12321; // marks the multi-template file format

    /** Add a training sample for a command (keeps the most recent {@value #MAX_TPL}). */
    public static void save(Context c, String key, float[][] feat) {
        java.util.List<float[][]> all = loadAll(c, key);
        all.add(feat);
        while (all.size() > MAX_TPL) all.remove(0);   // drop the oldest
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(file(c, key)))) {
            o.writeInt(MAGIC); o.writeInt(all.size());
            for (float[][] t : all) {
                o.writeInt(t.length); o.writeInt(t.length == 0 ? NCEP : t[0].length);
                for (float[] fr : t) for (float v : fr) o.writeFloat(v);
            }
        } catch (Exception ignored) { }
    }

    /** All training samples for a command (handles both the old single-template and new formats). */
    public static java.util.List<float[][]> loadAll(Context c, String key) {
        java.util.List<float[][]> out = new java.util.ArrayList<>();
        File f = file(c, key); if (!f.exists()) return out;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            int first = in.readInt();
            if (first == MAGIC) {
                int count = in.readInt();
                for (int k = 0; k < count; k++) out.add(readTpl(in, -1));
            } else {
                out.add(readTpl(in, first));   // legacy: first int was the frame count
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static float[][] readTpl(DataInputStream in, int nMaybe) throws Exception {
        int n = nMaybe >= 0 ? nMaybe : in.readInt();
        int d = in.readInt();
        float[][] t = new float[n][d];
        for (int i = 0; i < n; i++) for (int j = 0; j < d; j++) t[i][j] = in.readFloat();
        return t;
    }

    public static boolean isTrained(Context c, String key) { return file(c, key).exists(); }
    public static void clear(Context c, String key) { File f = file(c, key); if (f.exists()) f.delete(); }
    public static int trainedCount(Context c) { int n = 0; for (String[] cm : COMMANDS) if (isTrained(c, cm[1])) n++; return n; }

    // ---------- match ----------
    /** Returns {viewId, label, bestDist, secondDist} for the closest trained command, or null.
     *  Each command's distance is the minimum over all its training samples. */
    public static Object[] best(Context c, float[][] test) {
        String bestKey = null, bestLabel = null;
        double best = Double.MAX_VALUE, second = Double.MAX_VALUE;
        for (String[] cm : COMMANDS) {
            java.util.List<float[][]> tpls = loadAll(c, cm[1]);
            if (tpls.isEmpty()) continue;
            double d = Double.MAX_VALUE;
            float[][] tOn = head(test, ONSET);
            for (float[][] t : tpls) {
                double full = dtw(test, t);
                double on = dtw(tOn, head(t, ONSET));   // emphasise the leading verb
                d = Math.min(d, full + ONSET_W * on);
            }
            if (d < best) { second = best; best = d; bestKey = cm[1]; bestLabel = cm[0]; }
            else if (d < second) second = d;
        }
        if (bestKey == null) return null;
        return new Object[]{bestKey, bestLabel, best, second};
    }
}
