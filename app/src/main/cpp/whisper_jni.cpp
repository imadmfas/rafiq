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
#include "whisper.h"

#define LOG_TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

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
                                                             jstring jlang) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctxPtr);
    if (ctx == nullptr) return env->NewStringUTF("");

    jsize n = env->GetArrayLength(jpcm);
    std::vector<float> pcm(n);
    env->GetFloatArrayRegion(jpcm, 0, n, pcm.data());

    const char *lang = env->GetStringUTFChars(jlang, nullptr);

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
