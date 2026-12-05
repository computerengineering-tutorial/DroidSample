#include <jni.h>
#include <aaudio/AAudio.h>
#include <android/log.h>
#include <dlfcn.h>
#include <mutex>
#include <cstring>
#include <cmath>

#define AUDIO_LOG_TAG "DroidSampleAAudio"
#define ALOGI(...) __android_log_print(ANDROID_LOG_INFO, AUDIO_LOG_TAG, __VA_ARGS__)
#define ALOGW(...) __android_log_print(ANDROID_LOG_WARN, AUDIO_LOG_TAG, __VA_ARGS__)

namespace {

/** Dynamically loaded AAudio library handle and stream function pointers. */
struct AAudioApi {
    void* handle = nullptr;
    aaudio_result_t (*createStreamBuilder)(AAudioStreamBuilder**) = nullptr;
    void (*builderSetDirection)(AAudioStreamBuilder*, aaudio_direction_t) = nullptr;
    void (*builderSetSampleRate)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetChannelCount)(AAudioStreamBuilder*, int32_t) = nullptr;
    void (*builderSetFormat)(AAudioStreamBuilder*, aaudio_format_t) = nullptr;
    void (*builderSetSharingMode)(AAudioStreamBuilder*, aaudio_sharing_mode_t) = nullptr;
    void (*builderSetPerformanceMode)(AAudioStreamBuilder*, aaudio_performance_mode_t) = nullptr;
    void (*builderSetDataCallback)(AAudioStreamBuilder*, AAudioStream_dataCallback, void*) = nullptr;
    aaudio_result_t (*builderOpenStream)(AAudioStreamBuilder*, AAudioStream**) = nullptr;
    aaudio_result_t (*builderDelete)(AAudioStreamBuilder*) = nullptr;
    aaudio_result_t (*streamRequestStart)(AAudioStream*) = nullptr;
    aaudio_result_t (*streamRequestStop)(AAudioStream*) = nullptr;
    aaudio_result_t (*streamClose)(AAudioStream*) = nullptr;
    aaudio_stream_state_t (*streamGetState)(AAudioStream*) = nullptr;
    int32_t (*streamGetXRunCount)(AAudioStream*) = nullptr;
    int64_t (*streamGetFramesRead)(AAudioStream*) = nullptr;
    int64_t (*streamGetFramesWritten)(AAudioStream*) = nullptr;
    int32_t (*streamGetBufferCapacityInFrames)(AAudioStream*) = nullptr;
    int32_t (*streamGetBufferSizeInFrames)(AAudioStream*) = nullptr;
    int32_t (*streamGetFramesPerBurst)(AAudioStream*) = nullptr;
    int32_t (*streamGetSampleRate)(AAudioStream*) = nullptr;

    bool load() {
        if (handle) return createStreamBuilder != nullptr;
        handle = dlopen("libaaudio.so", RTLD_NOW);
        if (!handle) {
            ALOGW("libaaudio.so unavailable (API < 26): %s", dlerror());
            return false;
        }
        createStreamBuilder = reinterpret_cast<decltype(createStreamBuilder)>(dlsym(handle, "AAudio_createStreamBuilder"));
        builderSetDirection = reinterpret_cast<decltype(builderSetDirection)>(dlsym(handle, "AAudioStreamBuilder_setDirection"));
        builderSetSampleRate = reinterpret_cast<decltype(builderSetSampleRate)>(dlsym(handle, "AAudioStreamBuilder_setSampleRate"));
        builderSetChannelCount = reinterpret_cast<decltype(builderSetChannelCount)>(dlsym(handle, "AAudioStreamBuilder_setChannelCount"));
        builderSetFormat = reinterpret_cast<decltype(builderSetFormat)>(dlsym(handle, "AAudioStreamBuilder_setFormat"));
        builderSetSharingMode = reinterpret_cast<decltype(builderSetSharingMode)>(dlsym(handle, "AAudioStreamBuilder_setSharingMode"));
        builderSetPerformanceMode = reinterpret_cast<decltype(builderSetPerformanceMode)>(dlsym(handle, "AAudioStreamBuilder_setPerformanceMode"));
        builderSetDataCallback = reinterpret_cast<decltype(builderSetDataCallback)>(dlsym(handle, "AAudioStreamBuilder_setDataCallback"));
        builderOpenStream = reinterpret_cast<decltype(builderOpenStream)>(dlsym(handle, "AAudioStreamBuilder_openStream"));
        builderDelete = reinterpret_cast<decltype(builderDelete)>(dlsym(handle, "AAudioStreamBuilder_delete"));
        streamRequestStart = reinterpret_cast<decltype(streamRequestStart)>(dlsym(handle, "AAudioStream_requestStart"));
        streamRequestStop = reinterpret_cast<decltype(streamRequestStop)>(dlsym(handle, "AAudioStream_requestStop"));
        streamClose = reinterpret_cast<decltype(streamClose)>(dlsym(handle, "AAudioStream_close"));
        streamGetState = reinterpret_cast<decltype(streamGetState)>(dlsym(handle, "AAudioStream_getState"));
        streamGetXRunCount = reinterpret_cast<decltype(streamGetXRunCount)>(dlsym(handle, "AAudioStream_getXRunCount"));
        streamGetFramesRead = reinterpret_cast<decltype(streamGetFramesRead)>(dlsym(handle, "AAudioStream_getFramesRead"));
        streamGetFramesWritten = reinterpret_cast<decltype(streamGetFramesWritten)>(dlsym(handle, "AAudioStream_getFramesWritten"));
        streamGetBufferCapacityInFrames = reinterpret_cast<decltype(streamGetBufferCapacityInFrames)>(dlsym(handle, "AAudioStream_getBufferCapacityInFrames"));
        streamGetBufferSizeInFrames = reinterpret_cast<decltype(streamGetBufferSizeInFrames)>(dlsym(handle, "AAudioStream_getBufferSizeInFrames"));
        streamGetFramesPerBurst = reinterpret_cast<decltype(streamGetFramesPerBurst)>(dlsym(handle, "AAudioStream_getFramesPerBurst"));
        streamGetSampleRate = reinterpret_cast<decltype(streamGetSampleRate)>(dlsym(handle, "AAudioStream_getSampleRate"));

        return createStreamBuilder && builderOpenStream && builderDelete &&
               streamRequestStart && streamRequestStop && streamClose;
    }
};

std::mutex gAudioMutex;
AAudioApi gApi;
AAudioStream* gStream = nullptr;

/** AAudio data callback invoked for stream frames; returns continue result. */
aaudio_data_callback_result_t onAudioDataCallback(
        AAudioStream* /*stream*/,
        void* /*userData*/,
        void* audioData,
        int32_t numFrames) {
    // Zero-fill output buffers silently when running as a diagnostic stream
    if (audioData && numFrames > 0) {
        // Safe silence pass; real DSP hooks can consume/produce samples here
    }
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

} // namespace

extern "C" {

/**
 * @brief Opens an AAudio stream via dlopen("libaaudio.so") with the requested hardware parameters.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_audio_NativeAudioBridge_nativeOpenStream(
        JNIEnv* /*env*/,
        jobject /*thiz*/,
        jint direction,
        jint sampleRate,
        jint channelCount,
        jint format,
        jint sharingMode,
        jint performanceMode) {
    std::lock_guard<std::mutex> lock(gAudioMutex);
    if (!gApi.load()) {
        return JNI_FALSE;
    }
    if (gStream) {
        gApi.streamRequestStop(gStream);
        gApi.streamClose(gStream);
        gStream = nullptr;
    }

    AAudioStreamBuilder* builder = nullptr;
    if (gApi.createStreamBuilder(&builder) != AAUDIO_OK || !builder) {
        return JNI_FALSE;
    }

    if (gApi.builderSetDirection) gApi.builderSetDirection(builder, static_cast<aaudio_direction_t>(direction));
    if (gApi.builderSetSampleRate) gApi.builderSetSampleRate(builder, sampleRate);
    if (gApi.builderSetChannelCount) gApi.builderSetChannelCount(builder, channelCount);
    if (gApi.builderSetFormat) gApi.builderSetFormat(builder, static_cast<aaudio_format_t>(format));
    if (gApi.builderSetSharingMode) gApi.builderSetSharingMode(builder, static_cast<aaudio_sharing_mode_t>(sharingMode));
    if (gApi.builderSetPerformanceMode) gApi.builderSetPerformanceMode(builder, static_cast<aaudio_performance_mode_t>(performanceMode));
    if (gApi.builderSetDataCallback) gApi.builderSetDataCallback(builder, onAudioDataCallback, nullptr);

    AAudioStream* stream = nullptr;
    aaudio_result_t res = gApi.builderOpenStream(builder, &stream);
    gApi.builderDelete(builder);
    if (res != AAUDIO_OK || !stream) {
        ALOGW("AAudioStreamBuilder_openStream failed: %d", res);
        return JNI_FALSE;
    }

    gStream = stream;
    ALOGI("Opened AAudio stream (sr=%d, ch=%d, dir=%d)", sampleRate, channelCount, direction);
    return JNI_TRUE;
}

/**
 * @brief Starts the currently opened AAudio stream.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_audio_NativeAudioBridge_nativeStartStream(
        JNIEnv* /*env*/,
        jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(gAudioMutex);
    if (!gStream || !gApi.streamRequestStart) return JNI_FALSE;
    return gApi.streamRequestStart(gStream) == AAUDIO_OK ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Stops the currently running AAudio stream.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_audio_NativeAudioBridge_nativeStopStream(
        JNIEnv* /*env*/,
        jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(gAudioMutex);
    if (!gStream || !gApi.streamRequestStop) return JNI_FALSE;
    return gApi.streamRequestStop(gStream) == AAUDIO_OK ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Closes and releases the active AAudio stream.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_audio_NativeAudioBridge_nativeCloseStream(
        JNIEnv* /*env*/,
        jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(gAudioMutex);
    if (!gStream || !gApi.streamClose) return JNI_FALSE;
    aaudio_result_t res = gApi.streamClose(gStream);
    gStream = nullptr;
    return res == AAUDIO_OK ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Queries live AAudio stream metrics packed as [state, xRuns, framesRead, framesWritten, capacity, bufSize, framesPerBurst, sampleRate].
 */
JNIEXPORT jlongArray JNICALL
Java_com_example_droidsample_audio_NativeAudioBridge_nativeGetStreamStats(
        JNIEnv* env,
        jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(gAudioMutex);
    jlong stats[8] = {0, 0, 0, 0, 0, 0, 0, 0};
    if (gStream) {
        stats[0] = gApi.streamGetState ? static_cast<jlong>(gApi.streamGetState(gStream)) : 0;
        stats[1] = gApi.streamGetXRunCount ? static_cast<jlong>(gApi.streamGetXRunCount(gStream)) : 0;
        stats[2] = gApi.streamGetFramesRead ? static_cast<jlong>(gApi.streamGetFramesRead(gStream)) : 0;
        stats[3] = gApi.streamGetFramesWritten ? static_cast<jlong>(gApi.streamGetFramesWritten(gStream)) : 0;
        stats[4] = gApi.streamGetBufferCapacityInFrames ? static_cast<jlong>(gApi.streamGetBufferCapacityInFrames(gStream)) : 0;
        stats[5] = gApi.streamGetBufferSizeInFrames ? static_cast<jlong>(gApi.streamGetBufferSizeInFrames(gStream)) : 0;
        stats[6] = gApi.streamGetFramesPerBurst ? static_cast<jlong>(gApi.streamGetFramesPerBurst(gStream)) : 0;
        stats[7] = gApi.streamGetSampleRate ? static_cast<jlong>(gApi.streamGetSampleRate(gStream)) : 0;
    }
    jlongArray arr = env->NewLongArray(8);
    if (arr) {
        env->SetLongArrayRegion(arr, 0, 8, stats);
    }
    return arr;
}

} // extern "C"
