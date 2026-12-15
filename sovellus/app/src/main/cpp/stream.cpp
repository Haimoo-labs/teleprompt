#include <jni.h>
#include <cstdint>

// Vosk C API, libvosk.so from the pinned Android AAR.
extern "C" {
struct VoskModel;
struct VoskRecognizer;
VoskModel *vosk_model_new(const char *);
void vosk_model_free(VoskModel *);
VoskRecognizer *vosk_recognizer_new_grm(VoskModel *, float, const char *);
void vosk_recognizer_free(VoskRecognizer *);
void vosk_recognizer_reset(VoskRecognizer *);
int vosk_recognizer_accept_waveform_s(VoskRecognizer *, const short *, int);
const char *vosk_recognizer_result(VoskRecognizer *);
const char *vosk_recognizer_partial_result(VoskRecognizer *);
void vosk_set_log_level(int);

JNIEXPORT jlong JNICALL Java_fi_kameraprompti_English_open(JNIEnv *env, jobject, jstring dir, jstring grammar) {
    // Don't print the user's script into logcat.
    vosk_set_log_level(-1);
    auto path = env->GetStringUTFChars(dir, nullptr);
    if (!path) return 0;
    auto model = vosk_model_new(path);
    env->ReleaseStringUTFChars(dir, path);
    if (!model) return 0;
    auto words = env->GetStringUTFChars(grammar, nullptr);
    auto rec = words ? vosk_recognizer_new_grm(model, 16000, words) : nullptr;
    if (words) env->ReleaseStringUTFChars(grammar, words);
    vosk_model_free(model);
    return reinterpret_cast<jlong>(rec);
}

JNIEXPORT jstring JNICALL Java_fi_kameraprompti_English_feed(JNIEnv *env, jobject, jlong handle,
                                                           jshortArray pcm, jboolean reset) {
    auto rec = reinterpret_cast<VoskRecognizer *>(handle);
    if (reset) vosk_recognizer_reset(rec);
    auto samples = env->GetShortArrayElements(pcm, nullptr);
    if (!samples) return nullptr;
    int end = vosk_recognizer_accept_waveform_s(rec, samples, env->GetArrayLength(pcm));
    env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);
    if (end < 0) return nullptr;
    auto result = end ? vosk_recognizer_result(rec) : vosk_recognizer_partial_result(rec);
    return result ? env->NewStringUTF(result) : nullptr;
}

JNIEXPORT void JNICALL Java_fi_kameraprompti_English_close(JNIEnv *, jobject, jlong handle) {
    vosk_recognizer_free(reinterpret_cast<VoskRecognizer *>(handle));
}
}
