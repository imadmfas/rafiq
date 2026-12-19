package com.bydassistantng.features;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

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
    public static final String[][] COMMANDS = {
            {"شغّل أو أطفئ المكيف", "ac_key_layout_id"},
            {"ارفع الحرارة", "main_arrow_plus_img"},
            {"اخفض الحرارة", "main_arrow_minus_img"},
            {"ارفع حرارة الراكب", "deputy_arrow_plus_img"},
            {"اخفض حرارة الراكب", "deputy_arrow_minus_img"},
            {"زد المروحة", "wind_max_id"},
            {"قلّل المروحة", "wind_min_id"},
            {"تبريد أقصى", "max_cooling_id"},
            {"الضباب الأمامي", "front_defrost_id"},
            {"الضباب الخلفي", "rear_defrost_id"},
            {"تدوير الهواء", "cycle_mode_id"},
            {"هواء خارجي", "ventilation_id"},
            {"الهواء للوجه", "wind_mode_face_id"},
            {"الهواء للقدم", "wind_mode_foot_id"},
            {"الكمبرسور", "ac_compressor_id"},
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

    /** Record `ms` milliseconds of mono 16k PCM (blocking; call off the UI thread).
     *  Some Chinese head units return silence on VOICE_RECOGNITION, so we probe
     *  several sources and keep the first that actually captures sound. */
    public static short[] record(int ms) {
        int total = SR * ms / 1000;
        int[] sources = {
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC,
                MediaRecorder.AudioSource.DEFAULT,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        };
        String[] names = {"VOICE_RECOGNITION", "MIC", "DEFAULT", "VOICE_COMM"};
        short[] bestBuf = new short[total];
        int bestPeak = -1; String bestName = "-";
        for (int si = 0; si < sources.length; si++) {
            short[] buf = capture(sources[si], total);
            int peak = 0;
            for (short v : buf) { int a = Math.abs(v); if (a > peak) peak = a; }
            if (peak > bestPeak) { bestPeak = peak; bestBuf = buf; bestName = names[si]; }
            if (peak >= 1200) break; // clear speech captured — good enough
        }
        lastPeak = Math.max(0, bestPeak);
        lastSource = bestName;
        return trim(bestBuf);
    }

    private static short[] capture(int source, int total) {
        short[] buf = new short[total];
        AudioRecord rec = null;
        try {
            int min = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord(source, SR, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, SR));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) return buf;
            rec.startRecording();
            int off = 0;
            while (off < total) {
                int n = rec.read(buf, off, Math.min(2048, total - off));
                if (n <= 0) break;
                off += n;
            }
        } catch (Exception ignored) {
        } finally {
            if (rec != null) { try { rec.stop(); } catch (Exception ignored) {} rec.release(); }
        }
        return buf;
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
        return out;
    }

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
    private static File dir(Context c) { File d = new File(c.getFilesDir(), "voice"); if (!d.exists()) d.mkdirs(); return d; }
    private static File file(Context c, String key) { return new File(dir(c), key + ".mfc"); }

    public static void save(Context c, String key, float[][] feat) {
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(file(c, key)))) {
            o.writeInt(feat.length); o.writeInt(feat.length == 0 ? NCEP : feat[0].length);
            for (float[] fr : feat) for (float v : fr) o.writeFloat(v);
        } catch (Exception ignored) { }
    }
    public static float[][] load(Context c, String key) {
        File f = file(c, key); if (!f.exists()) return null;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            int n = in.readInt(), d = in.readInt();
            float[][] out = new float[n][d];
            for (int i = 0; i < n; i++) for (int j = 0; j < d; j++) out[i][j] = in.readFloat();
            return out;
        } catch (Exception e) { return null; }
    }
    public static boolean isTrained(Context c, String key) { return file(c, key).exists(); }
    public static void clear(Context c, String key) { File f = file(c, key); if (f.exists()) f.delete(); }
    public static int trainedCount(Context c) { int n = 0; for (String[] cm : COMMANDS) if (isTrained(c, cm[1])) n++; return n; }

    // ---------- match ----------
    /** Returns {viewId, label, bestDist, secondDist} for the closest trained command, or null. */
    public static Object[] best(Context c, float[][] test) {
        String bestKey = null, bestLabel = null;
        double best = Double.MAX_VALUE, second = Double.MAX_VALUE;
        for (String[] cm : COMMANDS) {
            float[][] t = load(c, cm[1]);
            if (t == null) continue;
            double d = dtw(test, t);
            if (d < best) { second = best; best = d; bestKey = cm[1]; bestLabel = cm[0]; }
            else if (d < second) second = d;
        }
        if (bestKey == null) return null;
        return new Object[]{bestKey, bestLabel, best, second};
    }
}
