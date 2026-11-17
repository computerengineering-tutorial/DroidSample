#include <jni.h>
#include <string>
#include <vector>
#include "camera_engine.h"

static JavaVM* gJvm = nullptr;

jint JNI_OnLoad(JavaVM* vm, void* reserved) {
    gJvm = vm;
    return JNI_VERSION_1_6;
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeInit(JNIEnv* env, jobject thiz) {
    if (!gJvm) {
        env->GetJavaVM(&gJvm);
    }
    return JNI_TRUE;
}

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

JNIEXPORT void JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeDestroyEngine(JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (engine) {
        engine->SetAvailabilityCallback(nullptr);
        engine->Shutdown();
        delete engine;
    }
}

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

JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeCreateSession(
        JNIEnv* env, jobject thiz, jlong handle, jint previewW, jint previewH, jint capW, jint capH) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->CreateCaptureSession(previewW, previewH, capW, capH) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeStartStreaming(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->StartStreaming() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeStopStreaming(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->StopStreaming() ? JNI_TRUE : JNI_FALSE;
}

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

JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeTriggerAf(
        JNIEnv* env, jobject thiz, jlong handle, jboolean cancel) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->TriggerAf(cancel == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeCaptureStill(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (!engine) return JNI_FALSE;
    return engine->CaptureStill() ? JNI_TRUE : JNI_FALSE;
}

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

JNIEXPORT void JNICALL
Java_com_example_droidsample_camera_CameraNdkBridge_nativeCloseCamera(
        JNIEnv* env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<CameraEngine*>(handle);
    if (engine) {
        engine->CloseCamera();
    }
}

} // extern "C"
