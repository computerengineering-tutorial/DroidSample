#include <jni.h>
#include <string>
#include <vector>
#include "camera_engine.h"

static JavaVM* gJvm = nullptr;

/**
 * @brief Caches the global JavaVM pointer when the native library is loaded.
 * @param vm Pointer to the JavaVM instance.
 * @param reserved Reserved pointer (unused).
 * @return Required JNI version (JNI_VERSION_1_6).
 */
jint JNI_OnLoad(JavaVM* vm, void* reserved) {
    gJvm = vm;
    return JNI_VERSION_1_6;
}

extern "C" {

/**
 * @brief Ensures the global JavaVM pointer is initialized from the calling JNIEnv.
 * @return JNI_TRUE.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeInit(JNIEnv* env, jobject thiz) {
    if (!gJvm) {
        env->GetJavaVM(&gJvm);
    }
    return JNI_TRUE;
}

/**
 * @brief Allocates and initializes a native CameraEngine, wiring availability callbacks back to Kotlin.
 * @return Native pointer handle to the created CameraEngine, or 0 on failure.
 */
JNIEXPORT jlong JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeCreateEngine(JNIEnv* env, jobject thiz) {
    if (!gJvm) {
        env->GetJavaVM(&gJvm);
    }

    auto* engine = new CameraEngine();

    // Wire device availability listener back to Kotlin
    jobject weakThiz = env->NewWeakGlobalRef(thiz);
    engine->SetAvailabilityCallback([weakThiz](const std::string& cameraId, bool available) {
        if (!gJvm) return;
        JNIEnv* callbackEnv = nullptr;
        bool attached = false;
        jint res = gJvm->GetEnv(reinterpret_cast<void**>(&callbackEnv), JNI_VERSION_1_6);
        if (res == JNI_EDETACHED) {
            if (gJvm->AttachCurrentThread(&callbackEnv, nullptr) != JNI_OK) {
                return;
            }
            attached = true;
        } else if (res != JNI_OK || !callbackEnv) {
            return;
        }

        jobject localThiz = callbackEnv->NewLocalRef(weakThiz);
        if (localThiz) {
            jclass clazz = callbackEnv->GetObjectClass(localThiz);
            jmethodID mid = callbackEnv->GetMethodID(clazz, "onNativeCameraAvailability", "(Ljava/lang/String;Z)V");
            if (mid) {
                jstring jId = callbackEnv->NewStringUTF(cameraId.c_str());
                callbackEnv->CallVoidMethod(localThiz, mid, jId, available ? JNI_TRUE : JNI_FALSE);
                callbackEnv->DeleteLocalRef(jId);
            }
            callbackEnv->DeleteLocalRef(clazz);
            callbackEnv->DeleteLocalRef(localThiz);
        }

        if (attached) {
            gJvm->DetachCurrentThread();
        }
    });

    if (!engine->Initialize()) {
        delete engine;
        return 0L;
    }
    return reinterpret_cast<jlong>(engine);
}

/**
 * @brief Shuts down and destroys the native CameraEngine associated with the given handle.
 * @param handle Native CameraEngine pointer handle.
 */
JNIEXPORT void JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeDestroyEngine(JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (engine) {
        engine->SetAvailabilityCallback(nullptr);
        engine->Shutdown();
        delete engine;
    }
}

/**
 * @brief Returns the list of available camera IDs as a Java String array.
 * @param handle Native CameraEngine pointer handle.
 * @return Java String array of camera IDs.
 */
JNIEXPORT jobjectArray JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeGetCameraIdList(JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) {
        return env->NewObjectArray(0, env->FindClass("java/lang/String"), nullptr);
    }

    std::vector<std::string> ids = engine->GetCameraIdList();
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray array = env->NewObjectArray(ids.size(), stringClass, nullptr);

    for (size_t i = 0; i < ids.size(); ++i) {
        jstring str = env->NewStringUTF(ids[i].c_str());
        env->SetObjectArrayElement(array, i, str);
        env->DeleteLocalRef(str);
    }
    return array;
}

/**
 * @brief Queries NDK camera characteristics for a camera ID and populates fields on a Java holder object.
 * @param handle Native CameraEngine pointer handle.
 * @param jCameraId Target camera ID string.
 * @param jHolder Java metadata holder object whose fields are populated.
 * @return JNI_TRUE if characteristics were populated, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativePopulateCharacteristics(
        JNIEnv* env, jobject thiz, jlong handle, jstring jCameraId, jobject jHolder) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine || !jCameraId || !jHolder) return JNI_FALSE;

    const char* cCameraId = env->GetStringUTFChars(jCameraId, nullptr);
    NativeCameraMetadataInfo info;
    bool success = engine->GetCameraCharacteristics(cCameraId, info);
    env->ReleaseStringUTFChars(jCameraId, cCameraId);

    if (!success) return JNI_FALSE;

    jclass holderClass = env->GetObjectClass(jHolder);

    // Standard characteristics
    jfieldID fFacing = env->GetFieldID(holderClass, "facing", "I");
    if (fFacing) env->SetIntField(jHolder, fFacing, info.facing);

    jfieldID fHw = env->GetFieldID(holderClass, "hardwareLevel", "I");
    if (fHw) env->SetIntField(jHolder, fHw, info.hardwareLevel);

    jfieldID fOrient = env->GetFieldID(holderClass, "sensorOrientation", "I");
    if (fOrient) env->SetIntField(jHolder, fOrient, info.sensorOrientation);

    jfieldID fFlash = env->GetFieldID(holderClass, "hasFlash", "Z");
    if (fFlash) env->SetBooleanField(jHolder, fFlash, info.hasFlash ? JNI_TRUE : JNI_FALSE);

    jfieldID fMinIso = env->GetFieldID(holderClass, "minIso", "I");
    if (fMinIso) env->SetIntField(jHolder, fMinIso, info.minIso);

    jfieldID fMaxIso = env->GetFieldID(holderClass, "maxIso", "I");
    if (fMaxIso) env->SetIntField(jHolder, fMaxIso, info.maxIso);

    jfieldID fMinExp = env->GetFieldID(holderClass, "minExposureNs", "J");
    if (fMinExp) env->SetLongField(jHolder, fMinExp, info.minExposureTimeNs);

    jfieldID fMaxExp = env->GetFieldID(holderClass, "maxExposureNs", "J");
    if (fMaxExp) env->SetLongField(jHolder, fMaxExp, info.maxExposureTimeNs);

    jfieldID fMinFd = env->GetFieldID(holderClass, "minFocusDistance", "F");
    if (fMinFd) env->SetFloatField(jHolder, fMinFd, info.minFocusDistance);

    jfieldID fMaxZoom = env->GetFieldID(holderClass, "maxDigitalZoom", "F");
    if (fMaxZoom) env->SetFloatField(jHolder, fMaxZoom, info.maxDigitalZoom);

    jfieldID fOis = env->GetFieldID(holderClass, "supportsOis", "Z");
    if (fOis) env->SetBooleanField(jHolder, fOis, info.supportsOis ? JNI_TRUE : JNI_FALSE);

    // Preview sizes flat array: [w1, h1, w2, h2, ...]
    std::vector<jint> previewRes;
    for (size_t i = 0; i < info.supportedPreviewWidths.size(); ++i) {
        previewRes.push_back(info.supportedPreviewWidths[i]);
        previewRes.push_back(info.supportedPreviewHeights[i]);
    }
    jintArray jPreviewArr = env->NewIntArray(previewRes.size());
    if (jPreviewArr) {
        env->SetIntArrayRegion(jPreviewArr, 0, previewRes.size(), previewRes.data());
        jfieldID fPreviewRes = env->GetFieldID(holderClass, "previewResolutions", "[I");
        if (fPreviewRes) env->SetObjectField(jHolder, fPreviewRes, jPreviewArr);
        env->DeleteLocalRef(jPreviewArr);
    }

    // JPEG sizes flat array: [w1, h1, w2, h2, ...]
    std::vector<jint> jpegRes;
    for (size_t i = 0; i < info.supportedJpegWidths.size(); ++i) {
        jpegRes.push_back(info.supportedJpegWidths[i]);
        jpegRes.push_back(info.supportedJpegHeights[i]);
    }
    jintArray jJpegArr = env->NewIntArray(jpegRes.size());
    if (jJpegArr) {
        env->SetIntArrayRegion(jJpegArr, 0, jpegRes.size(), jpegRes.data());
        jfieldID fJpegRes = env->GetFieldID(holderClass, "jpegResolutions", "[I");
        if (fJpegRes) env->SetObjectField(jHolder, fJpegRes, jJpegArr);
        env->DeleteLocalRef(jJpegArr);
    }

    // AF Modes
    jintArray jAfArr = env->NewIntArray(info.supportedAfModes.size());
    if (jAfArr) {
        env->SetIntArrayRegion(jAfArr, 0, info.supportedAfModes.size(), info.supportedAfModes.data());
        jfieldID fAf = env->GetFieldID(holderClass, "supportedAfModes", "[I");
        if (fAf) env->SetObjectField(jHolder, fAf, jAfArr);
        env->DeleteLocalRef(jAfArr);
    }

    // AE Modes
    jintArray jAeArr = env->NewIntArray(info.supportedAeModes.size());
    if (jAeArr) {
        env->SetIntArrayRegion(jAeArr, 0, info.supportedAeModes.size(), info.supportedAeModes.data());
        jfieldID fAe = env->GetFieldID(holderClass, "supportedAeModes", "[I");
        if (fAe) env->SetObjectField(jHolder, fAe, jAeArr);
        env->DeleteLocalRef(jAeArr);
    }

    // AWB Modes
    jintArray jAwbArr = env->NewIntArray(info.supportedAwbModes.size());
    if (jAwbArr) {
        env->SetIntArrayRegion(jAwbArr, 0, info.supportedAwbModes.size(), info.supportedAwbModes.data());
        jfieldID fAwb = env->GetFieldID(holderClass, "supportedAwbModes", "[I");
        if (fAwb) env->SetObjectField(jHolder, fAwb, jAwbArr);
        env->DeleteLocalRef(jAwbArr);
    }

    // Extended Characteristics:
    // 1. Lens Intrinsic Calibration (5 floats: fx, fy, cx, cy, s)
    if (!info.lensIntrinsicCalibration.empty()) {
        jfloatArray jIntrinsics = env->NewFloatArray(info.lensIntrinsicCalibration.size());
        if (jIntrinsics) {
            env->SetFloatArrayRegion(jIntrinsics, 0, info.lensIntrinsicCalibration.size(), info.lensIntrinsicCalibration.data());
            jfieldID fIntrinsics = env->GetFieldID(holderClass, "lensIntrinsicCalibration", "[F");
            if (fIntrinsics) env->SetObjectField(jHolder, fIntrinsics, jIntrinsics);
            env->DeleteLocalRef(jIntrinsics);
        }
    }

    // 2. Lens Distortion (5 floats: k1, k2, k3, p1, p2)
    if (!info.lensDistortion.empty()) {
        jfloatArray jDistortion = env->NewFloatArray(info.lensDistortion.size());
        if (jDistortion) {
            env->SetFloatArrayRegion(jDistortion, 0, info.lensDistortion.size(), info.lensDistortion.data());
            jfieldID fDistortion = env->GetFieldID(holderClass, "lensDistortion", "[F");
            if (fDistortion) env->SetObjectField(jHolder, fDistortion, jDistortion);
            env->DeleteLocalRef(jDistortion);
        }
    }

    // 3. Sensor Info Physical Size (width_mm, height_mm)
    jfieldID fPhysW = env->GetFieldID(holderClass, "sensorPhysicalWidthMm", "F");
    if (fPhysW) env->SetFloatField(jHolder, fPhysW, info.sensorPhysicalWidthMm);

    jfieldID fPhysH = env->GetFieldID(holderClass, "sensorPhysicalHeightMm", "F");
    if (fPhysH) env->SetFloatField(jHolder, fPhysH, info.sensorPhysicalHeightMm);

    // 4. Sensor Info Pixel Array Size (width, height)
    jfieldID fPxW = env->GetFieldID(holderClass, "pixelArrayWidth", "I");
    if (fPxW) env->SetIntField(jHolder, fPxW, info.pixelArrayWidth);

    jfieldID fPxH = env->GetFieldID(holderClass, "pixelArrayHeight", "I");
    if (fPxH) env->SetIntField(jHolder, fPxH, info.pixelArrayHeight);

    // 5. Logical Multi-Camera Physical IDs
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray jPhysIds = env->NewObjectArray(info.physicalCameraIds.size(), stringClass, nullptr);
    if (jPhysIds) {
        for (size_t i = 0; i < info.physicalCameraIds.size(); ++i) {
            jstring s = env->NewStringUTF(info.physicalCameraIds[i].c_str());
            env->SetObjectArrayElement(jPhysIds, i, s);
            env->DeleteLocalRef(s);
        }
        jfieldID fPhysIds = env->GetFieldID(holderClass, "physicalCameraIds", "[Ljava/lang/String;");
        if (fPhysIds) env->SetObjectField(jHolder, fPhysIds, jPhysIds);
        env->DeleteLocalRef(jPhysIds);
    }

    return JNI_TRUE;
}

/**
 * @brief Opens the specified camera device on the native CameraEngine.
 * @param handle Native CameraEngine pointer handle.
 * @param jCameraId Target camera ID string.
 * @return JNI_TRUE if opened successfully, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeOpenCamera(
        JNIEnv* env, jobject thiz, jlong handle, jstring jCameraId) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine || !jCameraId) return JNI_FALSE;

    const char* cCameraId = env->GetStringUTFChars(jCameraId, nullptr);
    bool result = engine->OpenCamera(cCameraId);
    env->ReleaseStringUTFChars(jCameraId, cCameraId);
    return result ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Converts a Java Surface into an ANativeWindow and sets it as the preview surface.
 * @param handle Native CameraEngine pointer handle.
 * @param jSurface Android Surface object for preview output.
 * @param width Preview width in pixels.
 * @param height Preview height in pixels.
 * @return JNI_TRUE if the preview surface was configured, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeSetPreviewSurface(
        JNIEnv* env, jobject thiz, jlong handle, jobject jSurface, jint width, jint height) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;

    ANativeWindow* window = nullptr;
    if (jSurface) {
        window = ANativeWindow_fromSurface(env, jSurface);
        if (!window) {
            return JNI_FALSE;
        }
    }
    return engine->SetPreviewSurface(window, width, height) ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Creates a native capture session with preview, YUV analysis, and still capture dimensions.
 * @param handle Native CameraEngine pointer handle.
 * @param previewW Preview width in pixels.
 * @param previewH Preview height in pixels.
 * @param capW Still capture width in pixels.
 * @param capH Still capture height in pixels.
 * @return JNI_TRUE if the session was created, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeCreateSession(
        JNIEnv* env, jobject thiz, jlong handle, jint previewW, jint previewH, jint capW, jint capH) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->CreateCaptureSession(previewW, previewH, capW, capH) ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Starts the repeating preview capture stream on the native CameraEngine.
 * @param handle Native CameraEngine pointer handle.
 * @return JNI_TRUE if streaming started, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeStartStreaming(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->StartStreaming() ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Stops the repeating preview capture stream on the native CameraEngine.
 * @param handle Native CameraEngine pointer handle.
 * @return JNI_TRUE if stopped, JNI_FALSE if handle is invalid.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeStopStreaming(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->StopStreaming() ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Forwards 3A, exposure, focus, zoom, stabilization, and ISP control settings to CameraEngine::UpdateControls.
 * @param handle Native CameraEngine pointer handle.
 * @return JNI_TRUE if controls were updated, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeUpdateControls(
        JNIEnv* env, jobject thiz, jlong handle,
        jint aeMode, jint afMode, jint awbMode, jint flashMode,
        jint iso, jlong exposureTimeNs, jfloat focusDistance,
        jint exposureComp, jfloat zoomRatio, jboolean ois,
        jint colorEffect, jboolean videoStabilization,
        jint noiseReductionMode, jint edgeMode, jint faceDetectMode) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;

    NativeControlSettings settings;
    settings.aeMode = aeMode;
    settings.afMode = afMode;
    settings.awbMode = awbMode;
    settings.flashMode = flashMode;
    settings.iso = iso;
    settings.exposureTimeNs = exposureTimeNs;
    settings.focusDistance = focusDistance;
    settings.exposureCompensation = exposureComp;
    settings.zoomRatio = zoomRatio;
    settings.oisEnabled = (ois == JNI_TRUE);
    settings.colorEffect = colorEffect;
    settings.videoStabilization = (videoStabilization == JNI_TRUE);
    settings.noiseReductionMode = noiseReductionMode;
    settings.edgeMode = edgeMode;
    settings.faceDetectMode = faceDetectMode;

    return engine->UpdateControls(settings) ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Triggers or cancels an autofocus scan on the native CameraEngine.
 * @param handle Native CameraEngine pointer handle.
 * @param cancel JNI_TRUE to cancel AF, JNI_FALSE to start AF.
 * @return JNI_TRUE if the trigger succeeded, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeTriggerAf(
        JNIEnv* env, jobject thiz, jlong handle, jboolean cancel) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->TriggerAf(cancel == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Submits a still capture request on the native CameraEngine.
 * @param handle Native CameraEngine pointer handle.
 * @return JNI_TRUE if the still capture was submitted, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeCaptureStill(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->CaptureStill() ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Enables or disables torch mode for the given camera ID.
 * @param handle Native CameraEngine pointer handle.
 * @param jCameraId Target camera ID string.
 * @param enabled JNI_TRUE to enable torch, JNI_FALSE to disable.
 * @return JNI_TRUE if torch mode was updated, JNI_FALSE otherwise.
 */
JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeSetTorchMode(
        JNIEnv* env, jobject thiz, jlong handle, jstring jCameraId, jboolean enabled) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine || !jCameraId) return JNI_FALSE;

    const char* cCameraId = env->GetStringUTFChars(jCameraId, nullptr);
    bool result = engine->SetTorchMode(cCameraId, enabled == JNI_TRUE);
    env->ReleaseStringUTFChars(jCameraId, cCameraId);
    return result ? JNI_TRUE : JNI_FALSE;
}

/**
 * @brief Copies the latest captured JPEG image bytes into a new Java byte array.
 * @param handle Native CameraEngine pointer handle.
 * @return Java byte array containing JPEG data, or nullptr if unavailable.
 */
JNIEXPORT jbyteArray JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeGetLatestCapturedImage(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return nullptr;

    std::vector<uint8_t> bytes = engine->GetLatestCapturedImage();
    if (bytes.empty()) return nullptr;

    jbyteArray array = env->NewByteArray(bytes.size());
    if (array) {
        env->SetByteArrayRegion(array, 0, bytes.size(), reinterpret_cast<const jbyte*>(bytes.data()));
    }
    return array;
}

/**
 * @brief Returns capture statistics (frameCount, fps, lastTimestampNs, droppedFrames, exposureNs, iso) as a 6-element double array.
 * @param handle Native CameraEngine pointer handle.
 * @return Java double array of capture statistics, or nullptr if handle is invalid.
 */
JNIEXPORT jdoubleArray JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeGetCaptureStats(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return nullptr;

    NativeCameraStats stats = engine->GetCaptureStats();
    jdouble statsArr[6] = {
        static_cast<jdouble>(stats.frameCount),
        static_cast<jdouble>(stats.fps),
        static_cast<jdouble>(stats.lastTimestampNs),
        static_cast<jdouble>(stats.droppedFrames),
        static_cast<jdouble>(stats.lastExposureDurationNs),
        static_cast<jdouble>(stats.lastIso)
    };

    jdoubleArray array = env->NewDoubleArray(6);
    if (array) {
        env->SetDoubleArrayRegion(array, 0, 6, statsArr);
    }
    return array;
}

/**
 * @brief Returns the 64-bin normalized luminance histogram as a Java float array.
 * @param handle Native CameraEngine pointer handle.
 * @return Java float array of histogram bins, or nullptr if empty or invalid handle.
 */
JNIEXPORT jfloatArray JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeGetLuminanceHistogram(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return nullptr;

    std::vector<float> hist = engine->GetLuminanceHistogram();
    if (hist.empty()) return nullptr;

    jfloatArray array = env->NewFloatArray(hist.size());
    if (array) {
        env->SetFloatArrayRegion(array, 0, hist.size(), hist.data());
    }
    return array;
}

/**
 * @brief Returns detected face bounding boxes and scores packed as [left, top, right, bottom, score, ...] in a Java int array.
 * @param handle Native CameraEngine pointer handle.
 * @return Java int array of flattened face rectangles, or nullptr if handle is invalid.
 */
JNIEXPORT jintArray JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeGetFaceRectangles(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return nullptr;

    std::vector<NativeFaceRect> faces = engine->GetFaceRectangles();
    std::vector<jint> flatData;
    flatData.reserve(faces.size() * 5);
    for (const auto& face : faces) {
        flatData.push_back(face.left);
        flatData.push_back(face.top);
        flatData.push_back(face.right);
        flatData.push_back(face.bottom);
        flatData.push_back(face.score);
    }

    jintArray array = env->NewIntArray(flatData.size());
    if (array && !flatData.empty()) {
        env->SetIntArrayRegion(array, 0, flatData.size(), flatData.data());
    }
    return array;
}

/**
 * @brief Returns cached camera availability pairs formatted as "cameraId=true|false".
 * @param handle Native CameraEngine pointer handle.
 * @return Java String array of availability entries.
 */
JNIEXPORT jobjectArray JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeGetCameraAvailability(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    jclass stringClass = env->FindClass("java/lang/String");
    if (!engine) {
        return env->NewObjectArray(0, stringClass, nullptr);
    }

    std::map<std::string, bool> avail = engine->GetCameraAvailability();
    jobjectArray array = env->NewObjectArray(avail.size(), stringClass, nullptr);
    jsize idx = 0;
    for (const auto& kv : avail) {
        std::string entry = kv.first + "=" + (kv.second ? "true" : "false");
        jstring str = env->NewStringUTF(entry.c_str());
        env->SetObjectArrayElement(array, idx++, str);
        env->DeleteLocalRef(str);
    }
    return array;
}

/**
 * @brief Closes the active camera device and releases session resources on the native CameraEngine.
 * @param handle Native CameraEngine pointer handle.
 */
JNIEXPORT void JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeCloseCamera(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (engine) {
        engine->CloseCamera();
    }
}

} // extern "C"
