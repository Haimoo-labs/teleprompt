#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <jni.h>

#include <string>

#include "whisper.h"

namespace {

size_t asset_read(void *context, void *output, size_t size) {
    size_t total = 0;
    while (total < size) {
        int count = AAsset_read(static_cast<AAsset *>(context), static_cast<char *>(output) + total, size - total);
        if (count <= 0) break;
        total += static_cast<size_t>(count);
    }
    return total;
}

bool asset_eof(void *context) {
    return AAsset_getRemainingLength64(static_cast<AAsset *>(context)) <= 0;
}

void asset_close(void *context) {
    AAsset_close(static_cast<AAsset *>(context));
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_fi_kameraprompti_Whisper_open(JNIEnv *env, jobject, jobject assets) {
    AAssetManager *manager = AAssetManager_fromJava(env, assets);
    AAsset *asset = AAssetManager_open(manager, "puhe.bin", AASSET_MODE_STREAMING);
    if (asset == nullptr) return 0;

    whisper_model_loader loader = {};
    loader.context = asset;
    loader.read = asset_read;
    loader.eof = asset_eof;
    loader.close = asset_close;

    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    return reinterpret_cast<jlong>(whisper_init_with_params(&loader, params));
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_fi_kameraprompti_Whisper_decode(JNIEnv *env, jobject, jlong handle, jfloatArray samples,
                                     jstring language, jint audio_context, jint threads) {
    auto *context = reinterpret_cast<whisper_context *>(handle);
    const char *code_chars = env->GetStringUTFChars(language, nullptr);
    const std::string code(code_chars);
    env->ReleaseStringUTFChars(language, code_chars);

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.language = code.c_str();
    params.detect_language = false;
    params.translate = false;
    params.no_context = true;
    params.single_segment = true;
    params.no_timestamps = true;
    params.print_special = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.suppress_blank = true;
    params.suppress_nst = true;
    params.greedy.best_of = 1;
    // Ei lämpötilavarapolkua: uudelleenyritykset moninkertaistavat viiveen.
    params.temperature = 0.0f;
    params.temperature_inc = 0.0f;
    params.max_tokens = 64;
    params.audio_ctx = audio_context;
    params.n_threads = threads;

    const jsize length = env->GetArrayLength(samples);
    jfloat *data = env->GetFloatArrayElements(samples, nullptr);
    const int status = whisper_full(context, params, data, length);
    env->ReleaseFloatArrayElements(samples, data, JNI_ABORT);
    if (status != 0) return nullptr;

    std::string text;
    for (int i = 0; i < whisper_full_n_segments(context); i++) {
        text += whisper_full_get_segment_text(context, i);
    }
    // Tavutaulukko, koska NewStringUTF ei hyväksy vajaita UTF-8-merkkejä.
    jbyteArray result = env->NewByteArray(static_cast<jsize>(text.size()));
    env->SetByteArrayRegion(result, 0, static_cast<jsize>(text.size()),
                            reinterpret_cast<const jbyte *>(text.data()));
    return result;
}
