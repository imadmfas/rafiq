package com.bydassistantng.features;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Fully-offline speech recognition using whisper.cpp (native lib "bydwhisper").
 * The ggml model is bundled in assets/models and copied once to filesDir, then
 * loaded by the native layer. No Google services, no internet.
 *
 * Recognition is open transcription; {@link #matchCommand} maps the text to the
 * nearest climate command in {@link VoiceMatcher#COMMANDS}.
 */
public final class WhisperStt {
    public static final String MODEL_ASSET = "models/ggml-tiny-q8_0.bin";
    private static final String MODEL_FILE = "ggml-tiny-q8_0.bin";

    private static boolean libOk;
    static {
        try { System.loadLibrary("bydwhisper"); libOk = true; }
        catch (Throwable t) { libOk = false; }
    }

    private static native long nativeInit(String modelPath);
    private static native String nativeTranscribe(long ctx, float[] pcm, String lang, String prompt, int audioCtx);
    private static native void nativeFree(long ctx);
    private static native void nativeInstallCrashHandler(String path);

    /** Path where a native crash (signal) is recorded, for diagnostics. */
    public static java.io.File crashFile(Context c) { return new File(c.getFilesDir(), "whisper_crash.txt"); }

    private static boolean crashInstalled;
    public static synchronized void installCrash(Context c) {
        if (!libOk || crashInstalled) return;
        try { nativeInstallCrashHandler(crashFile(c).getAbsolutePath()); crashInstalled = true; }
        catch (Throwable ignored) {}
    }

    private static long ctx = 0;

    public static boolean available() { return libOk; }

    /** True once the native engine is loaded in memory. */
    public static synchronized boolean isReady() { return ctx != 0; }

    /** Copy the bundled model out of assets (once) and load it. Blocking; call off the UI thread. */
    public static synchronized boolean ensureLoaded(Context c) {
        if (!libOk) return false;
        if (ctx != 0) return true;
        try {
            // reclaim space from the previous (heavier) model, if any
            File old = new File(c.getFilesDir(), "ggml-base-q8_0.bin");
            if (old.exists()) old.delete();
            File model = new File(c.getFilesDir(), MODEL_FILE);
            long assetSize = assetSize(c, MODEL_ASSET);
            if (!model.exists() || (assetSize > 0 && model.length() != assetSize)) {
                copyAsset(c, MODEL_ASSET, model);
            }
            if (!model.exists() || model.length() < 1_000_000L) return false;
            ctx = nativeInit(model.getAbsolutePath());
            return ctx != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Vocabulary hint built from the command list — biases the small model toward these words. */
    private static String promptCache;
    private static String commandPrompt() {
        if (promptCache != null) return promptCache;
        StringBuilder b = new StringBuilder("أوامر التحكم بمكيف السيارة: ");
        for (String[] cm : VoiceMatcher.COMMANDS) b.append(cm[0]).append("، ");
        return promptCache = b.toString();
    }

    /** Recognise speech. lang: "ar", "en". Returns trimmed text ("" on failure). */
    public static synchronized String transcribe(short[] pcm, String lang) {
        if (ctx == 0 || pcm == null || pcm.length == 0) return "";
        float[] f = new float[pcm.length];
        for (int i = 0; i < pcm.length; i++) f[i] = pcm[i] / 32768f;
        // audio_ctx sized to the clip length (~1500 frames = 30 s) plus margin → much faster.
        int sec = Math.max(1, pcm.length / 16000);
        int actx = Math.min(1500, 64 + sec * 60);
        try { return nativeTranscribe(ctx, f, lang == null ? "ar" : lang, commandPrompt(), actx); }
        catch (Throwable t) { return ""; }
    }

    public static synchronized void release() {
        if (ctx != 0) { try { nativeFree(ctx); } catch (Throwable ignored) {} ctx = 0; }
    }

    // ---------------- command matching ----------------

    /** Returns {viewId, label, score 0..1} for the closest climate command, or null if none is close. */
    public static Object[] matchCommand(String recognized) {
        String r = normalize(recognized);
        if (r.isEmpty()) return null;
        String bestId = null, bestLabel = null;
        double best = 0, second = 0;
        for (String[] cm : VoiceMatcher.COMMANDS) {
            double s = similarity(r, normalize(cm[0]));
            if (cm.length > 2 && cm[2] != null) {        // also try each synonym; keep the best
                for (String syn : cm[2].split("\\|")) {
                    double ss = similarity(r, normalize(syn));
                    if (ss > s) s = ss;
                }
            }
            if (s > best) { second = best; best = s; bestId = cm[1]; bestLabel = cm[0]; }
            else if (s > second) second = s;
        }
        if (bestId == null || best < 0.34) return null;
        return new Object[]{bestId, bestLabel, best, second};
    }

    /** Arabic normalisation: strip diacritics/tatweel, unify alef/hamza/ya/ta-marbuta, collapse spaces. */
    public static String normalize(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x064B && c <= 0x0652) continue;      // tashkeel
            if (c == 0x0640) continue;                      // tatweel
            if (c == 0x0623 || c == 0x0625 || c == 0x0622) c = 0x0627; // أإآ -> ا
            else if (c == 0x0629) c = 0x0647;               // ة -> ه
            else if (c == 0x0649) c = 0x064A;               // ى -> ي
            else if (c == 0x0624) c = 0x0648;               // ؤ -> و
            else if (c == 0x0626) c = 0x064A;               // ئ -> ي
            b.append(c);
        }
        return b.toString().replaceAll("[^\\p{InArabic}a-zA-Z ]", " ")
                .replaceAll("\\s+", " ").trim().toLowerCase();
    }

    /** Blend of word-overlap and edit-distance similarity, 0..1. */
    private static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        // word overlap (recall over the command's words)
        String[] wa = a.split(" "), wb = b.split(" ");
        int hit = 0;
        for (String w : wb) {
            if (w.length() < 2) continue;
            for (String x : wa) if (editClose(w, x)) { hit++; break; }
        }
        double overlap = wb.length == 0 ? 0 : (double) hit / wb.length;
        // char-level ratio
        double lev = 1.0 - (double) levenshtein(a, b) / Math.max(a.length(), b.length());
        return 0.7 * overlap + 0.3 * Math.max(0, lev);
    }

    private static boolean editClose(String a, String b) {
        if (a.equals(b)) return true;
        int d = levenshtein(a, b);
        return d <= (Math.max(a.length(), b.length()) <= 4 ? 1 : 2);
    }

    private static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    // ---------------- assets ----------------

    private static long assetSize(Context c, String name) {
        try { return c.getAssets().openFd(name).getLength(); }
        catch (Throwable t) { return -1; }
    }

    private static void copyAsset(Context c, String name, File dst) throws Exception {
        AssetManager am = c.getAssets();
        File tmp = new File(dst.getAbsolutePath() + ".tmp");
        try (InputStream in = am.open(name); OutputStream out = new FileOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        if (dst.exists()) dst.delete();
        tmp.renameTo(dst);
    }

    private WhisperStt() {}
}
