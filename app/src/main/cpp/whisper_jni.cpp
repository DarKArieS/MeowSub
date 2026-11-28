// JNI bridge to whisper.cpp for com.nekroz.meowsub.data.transcribe.WhisperNative.

#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <exception>
#include <string>
#include <unistd.h>

#include "ggml-backend.h"
#include "whisper.h"

#define TAG "MeowWhisper"

namespace {

// Set by abort(), checked by whisper.cpp before each graph computation. One transcription
// runs at a time (the Kotlin side serialises them), so a single flag is enough.
std::atomic<bool> g_abort{false};

// Silences whisper.cpp's error log during the deliberately aborted priming call.
std::atomic<bool> g_quiet{false};

size_t read_file(void *ctx, void *out, size_t n) { return fread(out, 1, n, static_cast<FILE *>(ctx)); }
bool eof_file(void *ctx) { return feof(static_cast<FILE *>(ctx)) != 0; }
void close_file(void *ctx) { fclose(static_cast<FILE *>(ctx)); }

// Name of the accelerator the last load() put the model on ("" = CPU only).
std::string g_accelerator;

void log_to_logcat(ggml_log_level level, const char *text, void *) {
    // whisper.cpp's info logs are chatty (one line per tensor); keep warnings and errors, and
    // the few info lines that tell which backend is in use.
    if (g_quiet) return;
    if (level == GGML_LOG_LEVEL_WARN) __android_log_write(ANDROID_LOG_WARN, TAG, text);
    else if (level == GGML_LOG_LEVEL_ERROR) __android_log_write(ANDROID_LOG_ERROR, TAG, text);
    else if (level == GGML_LOG_LEVEL_INFO &&
             (strncmp(text, "ggml-hex:", 9) == 0 || strncmp(text, "whisper_backend_init", 20) == 0 ||
              strncmp(text, "whisper_print_timings", 21) == 0)) {
        __android_log_write(ANDROID_LOG_INFO, TAG, text);
    }
}

/** The first GPU-type device ggml has (the Hexagon NPU registers as one), or null. */
ggml_backend_dev_t find_accelerator() {
    for (size_t i = 0; i < ggml_backend_dev_count(); ++i) {
        ggml_backend_dev_t dev = ggml_backend_dev_get(i);
        const auto type = ggml_backend_dev_type(dev);
        if (type == GGML_BACKEND_DEVICE_TYPE_GPU || type == GGML_BACKEND_DEVICE_TYPE_IGPU) return dev;
    }
    return nullptr;
}

whisper_context *init_from_fd(int fd, bool flash_attn, bool use_gpu) {
    FILE *file = fdopen(fd, "rb");
    if (file == nullptr) {
        close(fd);
        return nullptr;
    }
    setvbuf(file, nullptr, _IOFBF, 1 << 20);
    whisper_model_loader loader = {file, read_file, eof_file, close_file}; // closed by whisper
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = use_gpu;
    // Without flash attention whisper.cpp stores V transposed, a copy the Hexagon NPU can't run.
    params.flash_attn = flash_attn || use_gpu;
    return whisper_init_with_params(&loader, params);
}

std::string to_string(JNIEnv *env, jstring s) {
    if (s == nullptr) return {};
    const char *chars = env->GetStringUTFChars(s, nullptr);
    std::string out(chars);
    env->ReleaseStringUTFChars(s, chars);
    return out;
}

} // namespace

extern "C" {

/**
 * Where the Hexagon DSP loader looks for libggml-htp-v*.so: [dir] first, then the system's DSP
 * library folders. Must be called before the first load(), which initialises ggml's backends.
 */
JNIEXPORT void JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_setDspLibraryPath(JNIEnv *env, jobject, jstring dir) {
    const std::string path = to_string(env, dir) +
            ";/odm/lib/rfsa/adsp;/vendor/lib/rfsa/adsp;/vendor/dsp/cdsp;/system/lib/rfsa/adsp;/system/vendor/lib/rfsa/adsp;/dsp";
    setenv("ADSP_LIBRARY_PATH", path.c_str(), 1);
}

/**
 * Loads a ggml model from [fd], which this call takes over and closes, on the NPU/GPU when
 * [use_gpu] and one is available, else (or if that fails) on the CPU. Returns 0 on failure.
 */
JNIEXPORT jlong JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_load(JNIEnv *, jobject, jint fd, jboolean flash_attn, jboolean use_gpu) {
    whisper_log_set(log_to_logcat, nullptr);
    g_accelerator.clear();
    ggml_backend_dev_t accel = use_gpu ? find_accelerator() : nullptr;
    if (accel != nullptr) {
        // Kept to reload on the CPU: the accelerator's backend throws if it can't start.
        const int retry_fd = dup(fd);
        whisper_context *ctx = nullptr;
        try {
            ctx = init_from_fd(fd, flash_attn, true);
        } catch (const std::exception &e) {
            __android_log_print(ANDROID_LOG_ERROR, TAG, "%s failed, using the CPU: %s", ggml_backend_dev_name(accel), e.what());
        }
        if (ctx != nullptr) {
            if (retry_fd >= 0) close(retry_fd);
            g_accelerator = ggml_backend_dev_name(accel);
            return reinterpret_cast<jlong>(ctx);
        }
        if (retry_fd < 0 || lseek(retry_fd, 0, SEEK_SET) != 0) {
            if (retry_fd >= 0) close(retry_fd);
            return 0;
        }
        fd = retry_fd;
    }
    try {
        return reinterpret_cast<jlong>(init_from_fd(fd, flash_attn, false));
    } catch (const std::exception &e) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "whisper_init failed: %s", e.what());
        return 0;
    }
}

/** The accelerator the last successful load() uses, e.g. "HTP0", or "" for the CPU. */
JNIEXPORT jstring JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_accelerator(JNIEnv *env, jobject) {
    return env->NewStringUTF(g_accelerator.c_str());
}

JNIEXPORT void JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_free(JNIEnv *, jobject, jlong ctx) {
    whisper_free(reinterpret_cast<whisper_context *>(ctx));
}

JNIEXPORT void JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_resetAbort(JNIEnv *, jobject) {
    g_abort = false;
}

JNIEXPORT void JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_abort(JNIEnv *, jobject) {
    g_abort = true;
}

/**
 * Transcribes 16 kHz mono [samples] as one segment. Returns the text as UTF-8 bytes (decoded on
 * the Kotlin side, which tolerates any invalid sequence), or null when aborted or failed.
 */
JNIEXPORT jbyteArray JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_transcribe(
        JNIEnv *env, jobject, jlong ctx_ptr, jfloatArray samples, jint threads, jstring language,
        jint beam_size, jstring prompt, jint audio_ctx) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctx_ptr);
    const std::string lang = to_string(env, language);
    const std::string initial_prompt = to_string(env, prompt);

    whisper_full_params p = whisper_full_default_params(
            beam_size > 1 ? WHISPER_SAMPLING_BEAM_SEARCH : WHISPER_SAMPLING_GREEDY);
    p.n_threads = threads;
    p.language = lang.c_str();
    p.translate = false;
    p.no_context = true;
    // Timestamp tokens let the decoder end where the speech ends; without them it tends to
    // repeat the sentence until the token limit, above all with a shortened audio_ctx.
    p.no_timestamps = false;
    p.single_segment = true;
    p.print_special = false;
    p.print_progress = false;
    p.print_realtime = false;
    p.print_timestamps = false;
    p.audio_ctx = audio_ctx;
    p.initial_prompt = initial_prompt.empty() ? nullptr : initial_prompt.c_str();
    if (beam_size > 1) p.beam_search.beam_size = beam_size;
    p.abort_callback = [](void *) { return g_abort.load(); };

    const jsize n = env->GetArrayLength(samples);
    jfloat *data = env->GetFloatArrayElements(samples, nullptr);
    whisper_reset_timings(ctx); // per-line breakdown, logged below

    if ((lang.empty() || lang == "auto") && audio_ctx > 0) {
        // whisper.cpp detects the language *before* applying audio_ctx, with the size left over
        // from the previous call (the full 30 s window on the first one: ~8x slower). A call
        // with a fixed language that aborts right before encoding puts the size in place
        // (encoder_begin_callback: abort_callback is only checked once the encoder has run).
        whisper_full_params prime = p;
        prime.language = "en";
        prime.encoder_begin_callback = [](whisper_context *, whisper_state *, void *) { return false; };
        g_quiet = true;
        whisper_full(ctx, prime, data, n); // fails by design
        g_quiet = false;
    }
    const int rc = whisper_full(ctx, p, data, n);
    if (rc == 0) whisper_print_timings(ctx);
    env->ReleaseFloatArrayElements(samples, data, JNI_ABORT);
    if (rc != 0) {
        if (!g_abort) __android_log_print(ANDROID_LOG_ERROR, TAG, "whisper_full failed: %d", rc);
        return nullptr;
    }

    std::string text;
    const int segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < segments; ++i) text += whisper_full_get_segment_text(ctx, i);
    jbyteArray out = env->NewByteArray(static_cast<jsize>(text.size()));
    env->SetByteArrayRegion(out, 0, static_cast<jsize>(text.size()), reinterpret_cast<const jbyte *>(text.data()));
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_nekroz_meowsub_data_transcribe_WhisperNative_systemInfo(JNIEnv *env, jobject) {
    return env->NewStringUTF(whisper_print_system_info());
}

} // extern "C"
