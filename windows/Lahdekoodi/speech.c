#include "whisper.h"
#ifdef _WIN32
#define EXPORT __declspec(dllexport)
#else
#define EXPORT __attribute__((visibility("default")))
#endif

// Keep all version-dependent C structs on the native side.
EXPORT struct whisper_context *tp_open(void *bytes, size_t length) {
    struct whisper_context_params p = whisper_context_default_params();
    p.use_gpu = false;
    p.flash_attn = false;
    return whisper_init_from_buffer_with_params(bytes, length, p);
}
EXPORT int tp_decode(struct whisper_context *ctx, const float *pcm, int length, int threads) {
    struct whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = threads;
    p.language = "fi";
    // Microphone chunks are at most five seconds long (20 ms per audio token).
    p.audio_ctx = 384;
    p.no_context = true;
    p.no_timestamps = true;
    p.single_segment = true;
    p.print_progress = p.print_realtime = p.print_timestamps = false;
    p.suppress_nst = true;
    p.temperature_inc = 0;
    p.greedy.best_of = 1;
    return whisper_full(ctx, p, pcm, length);
}
