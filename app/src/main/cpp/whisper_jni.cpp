// JNI bridge over whisper.cpp (MIT) for fully-offline speech recognition on the car head unit.
// Our own thin layer; whisper.cpp itself is fetched at build time and linked statically.
// Exposes three methods to com.bydassistantng.features.WhisperStt:
//   nativeInit(path)                -> long ctx (0 on failure)
//   nativeTranscribe(ctx, pcm, lang)-> String (recognised text, trimmed; "" on failure)
//   nativeFree(ctx)
#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>
#include <csignal>
#include <cstring>
#include <ctime>
#include <fcntl.h>
#include <unistd.h>
#include "whisper.h"

#define LOG_TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ---- crash capture: writes the signal name to a file so we can see WHY the app died ----
static char g_crashPath[512] = {0};

static void crashHandler(int sig) {
    const char *name = sig == SIGILL ? "SIGILL(instruction-not-supported)"
                     : sig == SIGSEGV ? "SIGSEGV(memory)"
                     : sig == SIGABRT ? "SIGABRT(abort/oom)"
                     : sig == SIGBUS  ? "SIGBUS(bus)"
                     : sig == SIGFPE  ? "SIGFPE(math)" : "SIG?";
    if (g_crashPath[0]) {
        int fd = open(g_crashPath, O_WRONLY | O_CREAT | O_TRUNC, 0600);
        if (fd >= 0) { write(fd, name, strlen(name)); close(fd); }
    }
    signal(sig, SIG_DFL);
    raise(sig);
}

extern "C"
JNIEXPORT void JNICALL
Java_com_bydassistantng_features_WhisperStt_nativeInstallCrashHandler(JNIEnv *env, jclass, jstring jpath) {
    const char *p = env->GetStringUTFChars(jpath, nullptr);
    strncpy(g_crashPath, p, sizeof(g_crashPath) - 1);
    env->ReleaseStringUTFChars(jpath, p);
    signal(SIGILL, crashHandler);
    signal(SIGSEGV, crashHandler);
    signal(SIGABRT, crashHandler);
    signal(SIGBUS, crashHandler);
    signal(SIGFPE, crashHandler);
}

extern "C"
JNIEXPORT jlong JNICALL
Java_com_bydassistantng_features_WhisperStt_nativeInit(JNIEnv *env, jclass, jstring jpath) {
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    if (ctx == nullptr) LOGE("init failed for %s", path);
    else LOGI("model loaded: %s", path);
    env->ReleaseStringUTFChars(jpath, path);
    return reinterpret_cast<jlong>(ctx);
}

extern "C"
JNIEXPORT jstring JNICALL
Java_com_bydassistantng_features_WhisperStt_nativeTranscribe(JNIEnv *env, jclass,
                                                             jlong ctxPtr, jfloatArray jpcm,
                                                             jstring jlang, jstring jprompt,
                                                             jint audioCtx) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctxPtr);
    if (ctx == nullptr) return env->NewStringUTF("");

    jsize n = env->GetArrayLength(jpcm);
    std::vector<float> pcm(n);
    env->GetFloatArrayRegion(jpcm, 0, n, pcm.data());

    const char *lang = env->GetStringUTFChars(jlang, nullptr);
    const char *prompt = jprompt ? env->GetStringUTFChars(jprompt, nullptr) : nullptr;

    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.language        = lang;         // "ar", "en", "fa" (used for Kurdish ckb model)
    p.detect_language = false;
    p.translate       = false;
    p.n_threads       = 4;
    p.no_timestamps   = true;
    p.single_segment  = true;
    p.print_realtime  = false;
    p.print_progress  = false;
    p.print_special   = false;
    p.print_timestamps= false;
    p.suppress_blank  = true;
    p.temperature     = 0.0f;
    // Decode exactly once: whisper's default retries the whole decode up to ~6 times at rising
    // temperatures when it dislikes the result — on a slow CPU that turns seconds into minutes.
    p.temperature_inc = 0.0f;
    p.greedy.best_of  = 1;
    p.entropy_thold   = 100.0f;   // never trigger the compression-ratio fallback
    p.logprob_thold   = -100.0f;  // never trigger the avg-logprob fallback
    p.no_speech_thold = 1.0f;     // never bail as "no speech"
    // Only process as much audio context as the clip needs (default is a full 30 s) — this is the
    // single biggest speed-up for short commands on a weak CPU.
    if (audioCtx > 0) p.audio_ctx = audioCtx;
    // Bias the decoder toward the climate-command vocabulary (helps the tiny model).
    if (prompt && prompt[0]) p.initial_prompt = prompt;

    std::string out;
    if (whisper_full(ctx, p, pcm.data(), (int) pcm.size()) == 0) {
        const int segs = whisper_full_n_segments(ctx);
        for (int i = 0; i < segs; i++) {
            const char *t = whisper_full_get_segment_text(ctx, i);
            if (t) out += t;
        }
    } else {
        LOGE("whisper_full failed");
    }
    env->ReleaseStringUTFChars(jlang, lang);
    if (prompt) env->ReleaseStringUTFChars(jprompt, prompt);

    // trim leading/trailing spaces
    size_t a = out.find_first_not_of(" \t\r\n");
    size_t b = out.find_last_not_of(" \t\r\n");
    std::string trimmed = (a == std::string::npos) ? "" : out.substr(a, b - a + 1);
    return env->NewStringUTF(trimmed.c_str());
}

extern "C"
JNIEXPORT void JNICALL
Java_com_bydassistantng_features_WhisperStt_nativeFree(JNIEnv *, jclass, jlong ctxPtr) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctxPtr);
    if (ctx) whisper_free(ctx);
}
