#include "camera_engine.h"
#include <algorithm>
#include <cstring>
#include <dlfcn.h>

// Static device callback forwarders
static void OnDeviceDisconnectedForwarder(void* context, ACameraDevice* device) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnDeviceDisconnected(device);
    }
}

static void OnDeviceErrorForwarder(void* context, ACameraDevice* device, int error) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnDeviceError(device, error);
    }
}

// Static session callback forwarders
static void OnSessionClosedForwarder(void* context, ACameraCaptureSession* session) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnSessionClosed(session);
    }
}

static void OnSessionReadyForwarder(void* context, ACameraCaptureSession* session) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnSessionReady(session);
    }
}

static void OnSessionActiveForwarder(void* context, ACameraCaptureSession* session) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnSessionActive(session);
    }
}

// Static capture callback forwarders
static void OnCaptureStartedForwarder(void* context, ACameraCaptureSession* session, const ACaptureRequest* request, int64_t timestamp) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnCaptureStarted(session, request, timestamp);
    }
}

static void OnCaptureCompletedForwarder(void* context, ACameraCaptureSession* session, ACaptureRequest* request, const ACameraMetadata* result) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnCaptureCompleted(session, request, result);
    }
}

static void OnCaptureFailedForwarder(void* context, ACameraCaptureSession* session, ACaptureRequest* request, ACameraCaptureFailure* failure) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnCaptureFailed(session, request, failure);
    }
}

// Static image listener forwarder
static void OnImageAvailableForwarder(void* context, AImageReader* reader) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnImageAvailable(reader);
    }
}

// Static availability callback forwarders
static void OnCameraAvailableForwarder(void* context, const char* cameraId) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnCameraAvailable(cameraId);
    }
}

static void OnCameraUnavailableForwarder(void* context, const char* cameraId) {
    if (context) {
        reinterpret_cast<CameraEngine*>(context)->OnCameraUnavailable(cameraId);
    }
}

CameraEngine::CameraEngine() {
    mLastFpsCalcTime = std::chrono::steady_clock::now();
    mStats.luminanceHistogram.resize(64, 0.0f);
    mAvailabilityCallbacks.context = this;
    mAvailabilityCallbacks.onCameraAvailable = OnCameraAvailableForwarder;
    mAvailabilityCallbacks.onCameraUnavailable = OnCameraUnavailableForwarder;
}

CameraEngine::~CameraEngine() {
    Shutdown();
}

void CameraEngine::SetAvailabilityCallback(std::function<void(const std::string&, bool)> callback) {
    std::lock_guard<std::mutex> lock(mMutex);
    mAvailabilityCallback = callback;
}

std::map<std::string, bool> CameraEngine::GetCameraAvailability() {
    std::lock_guard<std::mutex> lock(mMutex);
    return mCameraAvailability;
}

void CameraEngine::OnCameraAvailable(const char* cameraId) {
    if (!cameraId) return;
    LOGI("Camera device available: %s", cameraId);
    std::function<void(const std::string&, bool)> cb;
    {
        std::lock_guard<std::mutex> lock(mMutex);
        mCameraAvailability[cameraId] = true;
        cb = mAvailabilityCallback;
    }
    if (cb) {
        cb(std::string(cameraId), true);
    }
}

void CameraEngine::OnCameraUnavailable(const char* cameraId) {
    if (!cameraId) return;
    LOGI("Camera device unavailable: %s", cameraId);
    std::function<void(const std::string&, bool)> cb;
    {
        std::lock_guard<std::mutex> lock(mMutex);
        mCameraAvailability[cameraId] = false;
        cb = mAvailabilityCallback;
    }
    if (cb) {
        cb(std::string(cameraId), false);
    }
}

bool CameraEngine::Initialize() {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!mCameraManager) {
        mCameraManager = ACameraManager_create();
        if (!mCameraManager) {
            LOGE("Failed to create ACameraManager");
            return false;
        }

        // Register availability callbacks
        mAvailabilityCallbacks.context = this;
        mAvailabilityCallbacks.onCameraAvailable = OnCameraAvailableForwarder;
        mAvailabilityCallbacks.onCameraUnavailable = OnCameraUnavailableForwarder;
        camera_status_t status = ACameraManager_registerAvailabilityCallback(mCameraManager, &mAvailabilityCallbacks);
        if (status != ACAMERA_OK) {
            LOGW("Failed to register availability callback, status: %d", status);
        } else {
            LOGI("Registered ACameraManager availability callbacks");
        }

        LOGI("ACameraManager successfully initialized");
    }
    return true;
}

void CameraEngine::Shutdown() {
    CloseCamera();
    std::lock_guard<std::mutex> lock(mMutex);
    if (mCameraManager) {
        ACameraManager_unregisterAvailabilityCallback(mCameraManager, &mAvailabilityCallbacks);
        ACameraManager_delete(mCameraManager);
        mCameraManager = nullptr;
    }
    mAvailabilityCallback = nullptr;
}

std::vector<std::string> CameraEngine::GetCameraIdList() {
    std::lock_guard<std::mutex> lock(mMutex);
    std::vector<std::string> idList;
    if (!mCameraManager) {
        LOGE("GetCameraIdList called before manager initialized");
        return idList;
    }

    ACameraIdList* cameras = nullptr;
    camera_status_t status = ACameraManager_getCameraIdList(mCameraManager, &cameras);
    if (status != ACAMERA_OK || !cameras) {
        LOGE("Failed to get camera ID list, status: %d", status);
        return idList;
    }

    for (int i = 0; i < cameras->numCameras; ++i) {
        idList.emplace_back(cameras->cameraIds[i]);
    }
    ACameraManager_deleteCameraIdList(cameras);
    return idList;
}

bool CameraEngine::GetCameraCharacteristics(const std::string& cameraId, NativeCameraMetadataInfo& outInfo) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!mCameraManager) return false;

    ACameraMetadata* chars = nullptr;
    camera_status_t status = ACameraManager_getCameraCharacteristics(mCameraManager, cameraId.c_str(), &chars);
    if (status != ACAMERA_OK || !chars) {
        LOGE("Failed to get characteristics for camera %s, status: %d", cameraId.c_str(), status);
        return false;
    }

    outInfo.cameraId = cameraId;

    // Lens facing
    ACameraMetadata_const_entry entry;
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_LENS_FACING, &entry) == ACAMERA_OK && entry.count > 0) {
        outInfo.facing = entry.data.u8[0];
    }

    // Hardware Level
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_INFO_SUPPORTED_HARDWARE_LEVEL, &entry) == ACAMERA_OK && entry.count > 0) {
        outInfo.hardwareLevel = entry.data.u8[0];
    }

    // Sensor Orientation
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SENSOR_ORIENTATION, &entry) == ACAMERA_OK && entry.count > 0) {
        outInfo.sensorOrientation = entry.data.i32[0];
    }

    // Active Array Size
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SENSOR_INFO_ACTIVE_ARRAY_SIZE, &entry) == ACAMERA_OK && entry.count >= 4) {
        mActiveArrayWidth = entry.data.i32[2] - entry.data.i32[0];
        mActiveArrayHeight = entry.data.i32[3] - entry.data.i32[1];
    }

    // Flash Available
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_FLASH_INFO_AVAILABLE, &entry) == ACAMERA_OK && entry.count > 0) {
        outInfo.hasFlash = (entry.data.u8[0] != 0);
    }

    // Sensitivity / ISO Range
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SENSOR_INFO_SENSITIVITY_RANGE, &entry) == ACAMERA_OK && entry.count >= 2) {
        outInfo.minIso = entry.data.i32[0];
        outInfo.maxIso = entry.data.i32[1];
    }

    // Exposure Time Range
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SENSOR_INFO_EXPOSURE_TIME_RANGE, &entry) == ACAMERA_OK && entry.count >= 2) {
        outInfo.minExposureTimeNs = entry.data.i64[0];
        outInfo.maxExposureTimeNs = entry.data.i64[1];
    }

    // Minimum Focus Distance
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_LENS_INFO_MINIMUM_FOCUS_DISTANCE, &entry) == ACAMERA_OK && entry.count > 0) {
        outInfo.minFocusDistance = entry.data.f[0];
    }

    // Max Digital Zoom
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SCALER_AVAILABLE_MAX_DIGITAL_ZOOM, &entry) == ACAMERA_OK && entry.count > 0) {
        outInfo.maxDigitalZoom = entry.data.f[0];
    }

    // Available AF Modes
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_CONTROL_AF_AVAILABLE_MODES, &entry) == ACAMERA_OK) {
        for (uint32_t i = 0; i < entry.count; ++i) {
            outInfo.supportedAfModes.push_back(entry.data.u8[i]);
        }
    }

    // Available AE Modes
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_CONTROL_AE_AVAILABLE_MODES, &entry) == ACAMERA_OK) {
        for (uint32_t i = 0; i < entry.count; ++i) {
            outInfo.supportedAeModes.push_back(entry.data.u8[i]);
        }
    }

    // Available AWB Modes
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_CONTROL_AWB_AVAILABLE_MODES, &entry) == ACAMERA_OK) {
        for (uint32_t i = 0; i < entry.count; ++i) {
            outInfo.supportedAwbModes.push_back(entry.data.u8[i]);
        }
    }

    // Optical Stabilization
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION, &entry) == ACAMERA_OK) {
        for (uint32_t i = 0; i < entry.count; ++i) {
            if (entry.data.u8[i] == ACAMERA_LENS_OPTICAL_STABILIZATION_MODE_ON) {
                outInfo.supportsOis = true;
                break;
            }
        }
    }

    // Stream Configurations (Resolutions for Preview & JPEG)
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SCALER_AVAILABLE_STREAM_CONFIGURATIONS, &entry) == ACAMERA_OK) {
        for (uint32_t i = 0; i + 3 < entry.count; i += 4) {
            int32_t format = entry.data.i32[i];
            int32_t width = entry.data.i32[i + 1];
            int32_t height = entry.data.i32[i + 2];
            int32_t isInput = entry.data.i32[i + 3];

            if (isInput == 0) { // Output streams only
                if (format == 0x100) { // AIMAGE_FORMAT_JPEG
                    outInfo.supportedJpegWidths.push_back(width);
                    outInfo.supportedJpegHeights.push_back(height);
                } else if (format == 35 || format == 34) { // YUV_420_888 or PRIVATE
                    outInfo.supportedPreviewWidths.push_back(width);
                    outInfo.supportedPreviewHeights.push_back(height);
                }
            }
        }
    }

    // Extended Characteristics:
    // 1. Lens Intrinsic Calibration (5 floats: fx, fy, cx, cy, s)
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_LENS_INTRINSIC_CALIBRATION, &entry) == ACAMERA_OK && entry.count >= 5) {
        outInfo.lensIntrinsicCalibration.assign(entry.data.f, entry.data.f + 5);
    }

    // 2. Lens Distortion (5 floats: k1, k2, k3, p1, p2)
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_LENS_DISTORTION, &entry) == ACAMERA_OK && entry.count >= 5) {
        outInfo.lensDistortion.assign(entry.data.f, entry.data.f + 5);
    }

    // 3. Sensor Info Physical Size (2 floats: width_mm, height_mm)
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SENSOR_INFO_PHYSICAL_SIZE, &entry) == ACAMERA_OK && entry.count >= 2) {
        outInfo.sensorPhysicalWidthMm = entry.data.f[0];
        outInfo.sensorPhysicalHeightMm = entry.data.f[1];
    }

    // 4. Sensor Info Pixel Array Size (2 ints: width, height)
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_SENSOR_INFO_PIXEL_ARRAY_SIZE, &entry) == ACAMERA_OK && entry.count >= 2) {
        outInfo.pixelArrayWidth = entry.data.i32[0];
        outInfo.pixelArrayHeight = entry.data.i32[1];
    }

    // 5. Logical Multi-Camera Physical IDs (byte[n] with null-terminated strings)
    if (ACameraMetadata_getConstEntry(chars, ACAMERA_LOGICAL_MULTI_CAMERA_PHYSICAL_IDS, &entry) == ACAMERA_OK && entry.count > 0) {
        const char* p = reinterpret_cast<const char*>(entry.data.u8);
        const char* end = p + entry.count;
        while (p < end && *p != '\0') {
            std::string physId(p);
            if (!physId.empty()) {
                outInfo.physicalCameraIds.push_back(physId);
            }
            p += physId.length() + 1;
        }
    }

    ACameraMetadata_free(chars);
    return true;
}

bool CameraEngine::OpenCamera(const std::string& cameraId) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!mCameraManager) return false;

    if (mCameraDevice) {
        CloseCamera();
    }

    ACameraDevice_StateCallbacks deviceCallbacks = {
        .context = this,
        .onDisconnected = OnDeviceDisconnectedForwarder,
        .onError = OnDeviceErrorForwarder
    };

    camera_status_t status = ACameraManager_openCamera(mCameraManager, cameraId.c_str(), &deviceCallbacks, &mCameraDevice);
    if (status != ACAMERA_OK || !mCameraDevice) {
        LOGE("Failed to open camera %s, status: %d", cameraId.c_str(), status);
        return false;
    }

    mActiveCameraId = cameraId;
    ResetStats();
    LOGI("Camera %s successfully opened (device: %p)", cameraId.c_str(), mCameraDevice);
    return true;
}

bool CameraEngine::SetPreviewSurface(ANativeWindow* window, int32_t width, int32_t height) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (mPreviewWindow && mPreviewWindow != window) {
        ANativeWindow_release(mPreviewWindow);
        mPreviewWindow = nullptr;
    }

    if (window) {
        mPreviewWindow = window;
        LOGI("Preview ANativeWindow configured: %p", mPreviewWindow);
        return true;
    }
    return false;
}

bool CameraEngine::CreateCaptureSession(int32_t previewWidth, int32_t previewHeight, int32_t captureWidth, int32_t captureHeight) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!mCameraDevice || !mPreviewWindow) {
        LOGE("CreateCaptureSession: CameraDevice (%p) or PreviewWindow (%p) is null", mCameraDevice, mPreviewWindow);
        return false;
    }

    // Clean up existing session
    if (mCaptureSession) {
        ACameraCaptureSession_stopRepeating(mCaptureSession);
        ACameraCaptureSession_abortCaptures(mCaptureSession);
        ACameraCaptureSession_close(mCaptureSession);
        mCaptureSession = nullptr;
    }
    if (mPreviewRequest) {
        ACaptureRequest_free(mPreviewRequest);
        mPreviewRequest = nullptr;
    }
    if (mStillRequest) {
        ACaptureRequest_free(mStillRequest);
        mStillRequest = nullptr;
    }
    if (mOutputContainer) {
        ACaptureSessionOutputContainer_free(mOutputContainer);
        mOutputContainer = nullptr;
    }
    if (mPreviewSessionOutput) {
        ACaptureSessionOutput_free(mPreviewSessionOutput);
        mPreviewSessionOutput = nullptr;
    }
    if (mImageReaderSessionOutput) {
        ACaptureSessionOutput_free(mImageReaderSessionOutput);
        mImageReaderSessionOutput = nullptr;
    }
    if (mYuvSessionOutput) {
        ACaptureSessionOutput_free(mYuvSessionOutput);
        mYuvSessionOutput = nullptr;
    }
    if (mPreviewTarget) {
        ACameraOutputTarget_free(mPreviewTarget);
        mPreviewTarget = nullptr;
    }
    if (mImageReaderTarget) {
        ACameraOutputTarget_free(mImageReaderTarget);
        mImageReaderTarget = nullptr;
    }
    if (mYuvReaderTarget) {
        ACameraOutputTarget_free(mYuvReaderTarget);
        mYuvReaderTarget = nullptr;
    }
    if (mImageReader) {
        AImageReader_delete(mImageReader);
        mImageReader = nullptr;
        mImageReaderWindow = nullptr;
    }
    if (mYuvImageReader) {
        AImageReader_delete(mYuvImageReader);
        mYuvImageReader = nullptr;
        mYuvImageReaderWindow = nullptr;
    }

    camera_status_t status = ACaptureSessionOutputContainer_create(&mOutputContainer);
    if (status != ACAMERA_OK || !mOutputContainer) {
        LOGE("Failed to create session output container: %d", status);
        return false;
    }

    // 1. Add Preview Output (ANativeWindow)
    status = ACaptureSessionOutput_create(mPreviewWindow, &mPreviewSessionOutput);
    if (status != ACAMERA_OK || !mPreviewSessionOutput) {
        LOGE("Failed to create preview session output: %d", status);
        return false;
    }
    ACaptureSessionOutputContainer_add(mOutputContainer, mPreviewSessionOutput);
    ACameraOutputTarget_create(mPreviewWindow, &mPreviewTarget);

    // 2. Add YUV ImageReader for real-time YUV 420 888 multi-plane processing & histogram
    int32_t yuvWidth = (previewWidth > 0) ? previewWidth : 1920;
    int32_t yuvHeight = (previewHeight > 0) ? previewHeight : 1080;
    // Cap YUV analysis buffer dimensions to 1920x1080 for optimal frame latency
    if (yuvWidth > 1920) {
        yuvHeight = (yuvHeight * 1920) / yuvWidth;
        yuvWidth = 1920;
    }
    media_status_t yuvStatus = AImageReader_new(yuvWidth, yuvHeight, AIMAGE_FORMAT_YUV_420_888, 3, &mYuvImageReader);
    if (yuvStatus == AMEDIA_OK && mYuvImageReader) {
        AImageReader_ImageListener yuvListener = {
            .context = this,
            .onImageAvailable = OnImageAvailableForwarder
        };
        AImageReader_setImageListener(mYuvImageReader, &yuvListener);
        AImageReader_getWindow(mYuvImageReader, &mYuvImageReaderWindow);
        if (mYuvImageReaderWindow) {
            if (ACaptureSessionOutput_create(mYuvImageReaderWindow, &mYuvSessionOutput) == ACAMERA_OK && mYuvSessionOutput) {
                ACaptureSessionOutputContainer_add(mOutputContainer, mYuvSessionOutput);
                ACameraOutputTarget_create(mYuvImageReaderWindow, &mYuvReaderTarget);
                LOGI("Configured real-time YUV 420 888 AImageReader (%dx%d)", yuvWidth, yuvHeight);
            }
        }
    }

    // 3. Add JPEG ImageReader (for high-resolution still capture)
    if (captureWidth > 0 && captureHeight > 0) {
        media_status_t mediaStatus = AImageReader_new(captureWidth, captureHeight, AIMAGE_FORMAT_JPEG, 2, &mImageReader);
        if (mediaStatus == AMEDIA_OK && mImageReader) {
            AImageReader_ImageListener listener = {
                .context = this,
                .onImageAvailable = OnImageAvailableForwarder
            };
            AImageReader_setImageListener(mImageReader, &listener);
            AImageReader_getWindow(mImageReader, &mImageReaderWindow);

            if (mImageReaderWindow) {
                if (ACaptureSessionOutput_create(mImageReaderWindow, &mImageReaderSessionOutput) == ACAMERA_OK && mImageReaderSessionOutput) {
                    ACaptureSessionOutputContainer_add(mOutputContainer, mImageReaderSessionOutput);
                    ACameraOutputTarget_create(mImageReaderWindow, &mImageReaderTarget);
                    LOGI("Configured JPEG Still AImageReader (%dx%d)", captureWidth, captureHeight);
                }
            }
        }
    }

    // 4. Create Capture Session with callbacks
    ACameraCaptureSession_stateCallbacks sessionCallbacks = {
        .context = this,
        .onClosed = OnSessionClosedForwarder,
        .onReady = OnSessionReadyForwarder,
        .onActive = OnSessionActiveForwarder
    };

    status = ACameraDevice_createCaptureSession(mCameraDevice, mOutputContainer, &sessionCallbacks, &mCaptureSession);
    if (status != ACAMERA_OK || !mCaptureSession) {
        LOGW("Multi-output capture session creation failed (%d). Attempting fallback...", status);
        // Fallback: Remove YUV output and retry with Preview + JPEG
        if (mYuvSessionOutput) {
            ACaptureSessionOutputContainer_remove(mOutputContainer, mYuvSessionOutput);
            ACameraOutputTarget_free(mYuvReaderTarget);
            mYuvReaderTarget = nullptr;
        }
        status = ACameraDevice_createCaptureSession(mCameraDevice, mOutputContainer, &sessionCallbacks, &mCaptureSession);
        if (status != ACAMERA_OK || !mCaptureSession) {
            // Second fallback: Preview only output
            if (mImageReaderSessionOutput) {
                ACaptureSessionOutputContainer_remove(mOutputContainer, mImageReaderSessionOutput);
                ACameraOutputTarget_free(mImageReaderTarget);
                mImageReaderTarget = nullptr;
            }
            status = ACameraDevice_createCaptureSession(mCameraDevice, mOutputContainer, &sessionCallbacks, &mCaptureSession);
            if (status != ACAMERA_OK || !mCaptureSession) {
                LOGE("Fallback preview-only session also failed: %d", status);
                return false;
            }
        }
    }

    LOGI("ACameraCaptureSession successfully created!");
    return true;
}

bool CameraEngine::StartStreaming() {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!mCameraDevice || !mCaptureSession || !mPreviewTarget) {
        LOGE("StartStreaming: Required resources not initialized (device=%p, session=%p, target=%p)",
             mCameraDevice, mCaptureSession, mPreviewTarget);
        return false;
    }

    if (mPreviewRequest) {
        ACaptureRequest_free(mPreviewRequest);
        mPreviewRequest = nullptr;
    }

    camera_status_t status = ACameraDevice_createCaptureRequest(mCameraDevice, TEMPLATE_PREVIEW, &mPreviewRequest);
    if (status != ACAMERA_OK || !mPreviewRequest) {
        LOGE("Failed to create TEMPLATE_PREVIEW request: %d", status);
        return false;
    }

    // Add preview target (ANativeWindow)
    ACaptureRequest_addTarget(mPreviewRequest, mPreviewTarget);

    // If real-time YUV reader target is active, add it to repeating preview stream
    if (mYuvReaderTarget) {
        ACaptureRequest_addTarget(mPreviewRequest, mYuvReaderTarget);
    }

    ApplySettingsToRequest(mPreviewRequest, mCurrentSettings);

    ACameraCaptureSession_captureCallbacks captureCallbacks = {
        .context = this,
        .onCaptureStarted = OnCaptureStartedForwarder,
        .onCaptureProgressed = nullptr,
        .onCaptureCompleted = OnCaptureCompletedForwarder,
        .onCaptureFailed = OnCaptureFailedForwarder,
        .onCaptureSequenceCompleted = nullptr,
        .onCaptureSequenceAborted = nullptr,
        .onCaptureBufferLost = nullptr
    };

    int sequenceId = 0;
    status = ACameraCaptureSession_setRepeatingRequest(mCaptureSession, &captureCallbacks, 1, &mPreviewRequest, &sequenceId);
    if (status != ACAMERA_OK) {
        LOGE("Failed to set repeating preview request: %d", status);
        return false;
    }

    mIsStreaming = true;
    mLastFpsCalcTime = std::chrono::steady_clock::now();
    mFramesSinceLastCalc = 0;
    LOGI("Streaming started with sequenceId: %d", sequenceId);
    return true;
}

bool CameraEngine::StopStreaming() {
    ACameraCaptureSession* session = nullptr;
    {
        std::lock_guard<std::mutex> lock(mMutex);
        mIsStreaming = false;
        session = mCaptureSession;
    }
    if (session) {
        ACameraCaptureSession_stopRepeating(session);
        ACameraCaptureSession_abortCaptures(session);
    }
    LOGI("Streaming stopped");
    return true;
}

bool CameraEngine::UpdateControls(const NativeControlSettings& settings) {
    std::lock_guard<std::mutex> lock(mMutex);
    mCurrentSettings = settings;

    if (!mCaptureSession || !mPreviewRequest || !mIsStreaming) {
        return true;
    }

    ApplySettingsToRequest(mPreviewRequest, mCurrentSettings);

    ACameraCaptureSession_captureCallbacks captureCallbacks = {
        .context = this,
        .onCaptureStarted = OnCaptureStartedForwarder,
        .onCaptureProgressed = nullptr,
        .onCaptureCompleted = OnCaptureCompletedForwarder,
        .onCaptureFailed = OnCaptureFailedForwarder,
        .onCaptureSequenceCompleted = nullptr,
        .onCaptureSequenceAborted = nullptr,
        .onCaptureBufferLost = nullptr
    };

    int sequenceId = 0;
    camera_status_t status = ACameraCaptureSession_setRepeatingRequest(mCaptureSession, &captureCallbacks, 1, &mPreviewRequest, &sequenceId);
    return (status == ACAMERA_OK);
}

void CameraEngine::ApplySettingsToRequest(ACaptureRequest* request, const NativeControlSettings& settings) {
    if (!request) return;

    // 1. AE Mode & Manual Exposure / Sensitivity
    uint8_t aeMode = static_cast<uint8_t>(settings.aeMode);
    ACaptureRequest_setEntry_u8(request, ACAMERA_CONTROL_AE_MODE, 1, &aeMode);

    if (settings.aeMode == ACAMERA_CONTROL_AE_MODE_OFF) {
        if (settings.exposureTimeNs > 0) {
            int64_t exp = settings.exposureTimeNs;
            ACaptureRequest_setEntry_i64(request, ACAMERA_SENSOR_EXPOSURE_TIME, 1, &exp);
        }
        if (settings.iso > 0) {
            int32_t sens = settings.iso;
            ACaptureRequest_setEntry_i32(request, ACAMERA_SENSOR_SENSITIVITY, 1, &sens);
        }
    } else {
        int32_t expComp = settings.exposureCompensation;
        ACaptureRequest_setEntry_i32(request, ACAMERA_CONTROL_AE_EXPOSURE_COMPENSATION, 1, &expComp);
    }

    // 2. AF Mode & Focus Distance
    uint8_t afMode = static_cast<uint8_t>(settings.afMode);
    ACaptureRequest_setEntry_u8(request, ACAMERA_CONTROL_AF_MODE, 1, &afMode);

    if (settings.afMode == ACAMERA_CONTROL_AF_MODE_OFF && settings.focusDistance >= 0.0f) {
        float fd = settings.focusDistance;
        ACaptureRequest_setEntry_float(request, ACAMERA_LENS_FOCUS_DISTANCE, 1, &fd);
    }

    // 3. AWB Mode
    uint8_t awbMode = static_cast<uint8_t>(settings.awbMode);
    ACaptureRequest_setEntry_u8(request, ACAMERA_CONTROL_AWB_MODE, 1, &awbMode);

    // 4. Flash Mode
    uint8_t flashMode = static_cast<uint8_t>(settings.flashMode);
    ACaptureRequest_setEntry_u8(request, ACAMERA_FLASH_MODE, 1, &flashMode);

    // 5. Zoom Ratio (API 30+) and Scaler Crop Region (API 24+)
    float zoom = std::max(1.0f, settings.zoomRatio);
    ACaptureRequest_setEntry_float(request, ACAMERA_CONTROL_ZOOM_RATIO, 1, &zoom);

    if (mActiveArrayWidth > 0 && mActiveArrayHeight > 0) {
        int32_t cropW = static_cast<int32_t>(static_cast<float>(mActiveArrayWidth) / zoom);
        int32_t cropH = static_cast<int32_t>(static_cast<float>(mActiveArrayHeight) / zoom);
        int32_t cropLeft = (mActiveArrayWidth - cropW) / 2;
        int32_t cropTop = (mActiveArrayHeight - cropH) / 2;
        int32_t cropRegion[4] = { cropLeft, cropTop, cropLeft + cropW, cropTop + cropH };
        ACaptureRequest_setEntry_i32(request, ACAMERA_SCALER_CROP_REGION, 4, cropRegion);
    }

    // 6. Optical Image Stabilization (OIS)
    uint8_t oisMode = settings.oisEnabled ? ACAMERA_LENS_OPTICAL_STABILIZATION_MODE_ON : ACAMERA_LENS_OPTICAL_STABILIZATION_MODE_OFF;
    ACaptureRequest_setEntry_u8(request, ACAMERA_LENS_OPTICAL_STABILIZATION_MODE, 1, &oisMode);

    // 7. Native ISP Controls:
    // Color Effect Mode (Mono, Negative, Solarize, Sepia, Posterize, Aqua, Blackboard, Whiteboard)
    uint8_t effect = static_cast<uint8_t>(settings.colorEffect);
    ACaptureRequest_setEntry_u8(request, ACAMERA_CONTROL_EFFECT_MODE, 1, &effect);

    // Video Stabilization (EIS)
    uint8_t videoStab = settings.videoStabilization
        ? ACAMERA_CONTROL_VIDEO_STABILIZATION_MODE_ON
        : ACAMERA_CONTROL_VIDEO_STABILIZATION_MODE_OFF;
    ACaptureRequest_setEntry_u8(request, ACAMERA_CONTROL_VIDEO_STABILIZATION_MODE, 1, &videoStab);

    // Noise Reduction Mode (Off, Fast, High Quality, Minimal, Zero Shutter Lag)
    uint8_t nrMode = static_cast<uint8_t>(settings.noiseReductionMode);
    ACaptureRequest_setEntry_u8(request, ACAMERA_NOISE_REDUCTION_MODE, 1, &nrMode);

    // Edge Mode (Off, Fast, High Quality, Zero Shutter Lag)
    uint8_t edgeMode = static_cast<uint8_t>(settings.edgeMode);
    ACaptureRequest_setEntry_u8(request, ACAMERA_EDGE_MODE, 1, &edgeMode);

    // Face Detection Mode (Off, Simple, Full)
    uint8_t faceDetect = static_cast<uint8_t>(settings.faceDetectMode);
    ACaptureRequest_setEntry_u8(request, ACAMERA_STATISTICS_FACE_DETECT_MODE, 1, &faceDetect);
}

bool CameraEngine::TriggerAf(bool cancel) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!mCaptureSession || !mPreviewRequest) return false;

    uint8_t trigger = cancel ? ACAMERA_CONTROL_AF_TRIGGER_CANCEL : ACAMERA_CONTROL_AF_TRIGGER_START;
    ACaptureRequest_setEntry_u8(mPreviewRequest, ACAMERA_CONTROL_AF_TRIGGER, 1, &trigger);

    int sequenceId = 0;
    camera_status_t status = ACameraCaptureSession_capture(mCaptureSession, nullptr, 1, &mPreviewRequest, &sequenceId);

    // Revert trigger in repeating request
    uint8_t idleTrigger = ACAMERA_CONTROL_AF_TRIGGER_IDLE;
    ACaptureRequest_setEntry_u8(mPreviewRequest, ACAMERA_CONTROL_AF_TRIGGER, 1, &idleTrigger);
    return (status == ACAMERA_OK);
}

bool CameraEngine::CaptureStill() {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!mCameraDevice || !mCaptureSession) {
        LOGE("CaptureStill: Camera device or session is null");
        return false;
    }

    ACameraOutputTarget* target = mImageReaderTarget ? mImageReaderTarget : mYuvReaderTarget;
    if (!target) {
        LOGE("CaptureStill: Neither JPEG nor YUV output target is available");
        return false;
    }

    if (mStillRequest) {
        ACaptureRequest_free(mStillRequest);
        mStillRequest = nullptr;
    }

    camera_status_t status = ACameraDevice_createCaptureRequest(mCameraDevice, TEMPLATE_STILL_CAPTURE, &mStillRequest);
    if (status != ACAMERA_OK || !mStillRequest) {
        LOGE("Failed to create TEMPLATE_STILL_CAPTURE request: %d", status);
        return false;
    }

    ACaptureRequest_addTarget(mStillRequest, target);
    ApplySettingsToRequest(mStillRequest, mCurrentSettings);

    int sequenceId = 0;
    status = ACameraCaptureSession_capture(mCaptureSession, nullptr, 1, &mStillRequest, &sequenceId);
    if (status != ACAMERA_OK) {
        LOGE("Failed to capture still frame: %d", status);
        return false;
    }

    LOGI("Still capture submitted with sequenceId: %d", sequenceId);
    return true;
}

bool CameraEngine::SetTorchMode(const std::string& cameraId, bool enabled) {
    std::lock_guard<std::mutex> lock(mMutex);

    // 1. Attempt native ACameraManager_setTorchMode if exported
    typedef camera_status_t (*PFN_ACameraManager_setTorchMode)(ACameraManager*, const char*, bool);
    static PFN_ACameraManager_setTorchMode pfnSetTorch =
        reinterpret_cast<PFN_ACameraManager_setTorchMode>(dlsym(RTLD_DEFAULT, "ACameraManager_setTorchMode"));

    if (pfnSetTorch && mCameraManager) {
        camera_status_t status = pfnSetTorch(mCameraManager, cameraId.c_str(), enabled);
        if (status == ACAMERA_OK) {
            LOGI("ACameraManager_setTorchMode succeeded on camera %s (enabled=%d)", cameraId.c_str(), enabled);
            return true;
        } else {
            LOGW("ACameraManager_setTorchMode returned status: %d", status);
        }
    }

    // 2. Active Session fallback: apply ACAMERA_FLASH_MODE_TORCH to repeating preview request
    if (mCameraDevice && mActiveCameraId == cameraId) {
        mCurrentSettings.flashMode = enabled ? ACAMERA_FLASH_MODE_TORCH : ACAMERA_FLASH_MODE_OFF;
        if (mPreviewRequest && mCaptureSession && mIsStreaming) {
            ApplySettingsToRequest(mPreviewRequest, mCurrentSettings);
            int sequenceId = 0;
            ACameraCaptureSession_captureCallbacks captureCallbacks = {
                .context = this,
                .onCaptureStarted = OnCaptureStartedForwarder,
                .onCaptureProgressed = nullptr,
                .onCaptureCompleted = OnCaptureCompletedForwarder,
                .onCaptureFailed = OnCaptureFailedForwarder,
                .onCaptureSequenceCompleted = nullptr,
                .onCaptureSequenceAborted = nullptr,
                .onCaptureBufferLost = nullptr
            };
            camera_status_t status = ACameraCaptureSession_setRepeatingRequest(
                mCaptureSession, &captureCallbacks, 1, &mPreviewRequest, &sequenceId);
            return (status == ACAMERA_OK);
        }
        return true;
    }

    LOGI("SetTorchMode handled for camera %s (enabled=%d)", cameraId.c_str(), enabled);
    return true;
}

std::vector<uint8_t> CameraEngine::GetLatestCapturedImage() {
    std::lock_guard<std::mutex> lock(mMutex);
    mHasNewCapturedImage = false;
    return mLatestJpegBytes;
}

NativeCameraStats CameraEngine::GetCaptureStats() {
    std::lock_guard<std::mutex> lock(mMutex);
    return mStats;
}

std::vector<float> CameraEngine::GetLuminanceHistogram() {
    std::lock_guard<std::mutex> lock(mMutex);
    return mStats.luminanceHistogram;
}

std::vector<NativeFaceRect> CameraEngine::GetFaceRectangles() {
    std::lock_guard<std::mutex> lock(mMutex);
    return mStats.faceRectangles;
}

void CameraEngine::CloseCamera() {
    ACameraCaptureSession* sessionToClose = nullptr;
    ACaptureRequest* previewReq = nullptr;
    ACaptureRequest* stillReq = nullptr;
    ACaptureSessionOutputContainer* outContainer = nullptr;
    ACaptureSessionOutput* previewOutput = nullptr;
    ACaptureSessionOutput* imgReaderOutput = nullptr;
    ACaptureSessionOutput* yuvOutput = nullptr;
    ACameraOutputTarget* previewTgt = nullptr;
    ACameraOutputTarget* imgReaderTgt = nullptr;
    ACameraOutputTarget* yuvTgt = nullptr;
    ANativeWindow* prevWindow = nullptr;
    AImageReader* imgReader = nullptr;
    AImageReader* yuvReader = nullptr;
    ACameraDevice* deviceToClose = nullptr;

    {
        std::lock_guard<std::mutex> lock(mMutex);
        if (!mCameraDevice && !mCaptureSession) {
            return;
        }
        mIsStreaming = false;

        // Clear listeners first so no new callbacks try to access this engine
        if (mYuvImageReader) {
            AImageReader_setImageListener(mYuvImageReader, nullptr);
        }
        if (mImageReader) {
            AImageReader_setImageListener(mImageReader, nullptr);
        }

        if (mCaptureSession) {
            ACameraCaptureSession_stopRepeating(mCaptureSession);
            ACameraCaptureSession_abortCaptures(mCaptureSession);
        }

        sessionToClose = mCaptureSession;
        mCaptureSession = nullptr;

        previewReq = mPreviewRequest;
        mPreviewRequest = nullptr;

        stillReq = mStillRequest;
        mStillRequest = nullptr;

        outContainer = mOutputContainer;
        mOutputContainer = nullptr;

        previewOutput = mPreviewSessionOutput;
        mPreviewSessionOutput = nullptr;

        imgReaderOutput = mImageReaderSessionOutput;
        mImageReaderSessionOutput = nullptr;

        yuvOutput = mYuvSessionOutput;
        mYuvSessionOutput = nullptr;

        previewTgt = mPreviewTarget;
        mPreviewTarget = nullptr;

        imgReaderTgt = mImageReaderTarget;
        mImageReaderTarget = nullptr;

        yuvTgt = mYuvReaderTarget;
        mYuvReaderTarget = nullptr;

        prevWindow = mPreviewWindow;
        mPreviewWindow = nullptr;

        imgReader = mImageReader;
        mImageReader = nullptr;
        mImageReaderWindow = nullptr;

        yuvReader = mYuvImageReader;
        mYuvImageReader = nullptr;
        mYuvImageReaderWindow = nullptr;

        deviceToClose = mCameraDevice;
        mCameraDevice = nullptr;

        mActiveCameraId.clear();
    }
    // Mutex is now released! Callbacks in other threads can complete cleanly.

    if (sessionToClose) {
        ACameraCaptureSession_close(sessionToClose);
    }
    if (previewReq) {
        ACaptureRequest_free(previewReq);
    }
    if (stillReq) {
        ACaptureRequest_free(stillReq);
    }
    if (outContainer) {
        ACaptureSessionOutputContainer_free(outContainer);
    }
    if (previewOutput) {
        ACaptureSessionOutput_free(previewOutput);
    }
    if (imgReaderOutput) {
        ACaptureSessionOutput_free(imgReaderOutput);
    }
    if (yuvOutput) {
        ACaptureSessionOutput_free(yuvOutput);
    }
    if (previewTgt) {
        ACameraOutputTarget_free(previewTgt);
    }
    if (imgReaderTgt) {
        ACameraOutputTarget_free(imgReaderTgt);
    }
    if (yuvTgt) {
        ACameraOutputTarget_free(yuvTgt);
    }
    if (prevWindow) {
        ANativeWindow_release(prevWindow);
    }
    if (imgReader) {
        AImageReader_delete(imgReader);
    }
    if (yuvReader) {
        AImageReader_delete(yuvReader);
    }
    if (deviceToClose) {
        ACameraDevice_close(deviceToClose);
    }

    LOGI("CameraEngine closed safely without mutex deadlock");
}

void CameraEngine::ResetStats() {
    mStats = NativeCameraStats();
    mStats.luminanceHistogram.resize(64, 0.0f);
    mFramesSinceLastCalc = 0;
    mLastFpsCalcTime = std::chrono::steady_clock::now();
}

// Callbacks
void CameraEngine::OnDeviceDisconnected(ACameraDevice* device) {
    LOGW("Camera device disconnected");
}

void CameraEngine::OnDeviceError(ACameraDevice* device, int error) {
    LOGE("Camera device error: %d", error);
}

void CameraEngine::OnSessionClosed(ACameraCaptureSession* session) {
    LOGI("Capture session closed");
}

void CameraEngine::OnSessionReady(ACameraCaptureSession* session) {
    LOGI("Capture session ready");
}

void CameraEngine::OnSessionActive(ACameraCaptureSession* session) {
    LOGI("Capture session active");
}

void CameraEngine::OnCaptureStarted(ACameraCaptureSession* session, const ACaptureRequest* request, int64_t timestamp) {
    std::lock_guard<std::mutex> lock(mMutex);
    mStats.lastTimestampNs = timestamp;
}

void CameraEngine::OnCaptureCompleted(ACameraCaptureSession* session, ACaptureRequest* request, const ACameraMetadata* result) {
    std::lock_guard<std::mutex> lock(mMutex);
    mStats.frameCount++;
    mFramesSinceLastCalc++;

    auto now = std::chrono::steady_clock::now();
    auto elapsedMs = std::chrono::duration_cast<std::chrono::milliseconds>(now - mLastFpsCalcTime).count();
    if (elapsedMs >= 1000) {
        mStats.fps = static_cast<float>(mFramesSinceLastCalc * 1000) / static_cast<float>(elapsedMs);
        mFramesSinceLastCalc = 0;
        mLastFpsCalcTime = now;
    }

    if (result) {
        // Exposure Duration
        ACameraMetadata_const_entry entry;
        if (ACameraMetadata_getConstEntry(result, ACAMERA_SENSOR_EXPOSURE_TIME, &entry) == ACAMERA_OK && entry.count > 0) {
            mStats.lastExposureDurationNs = entry.data.i64[0];
        }

        // Sensitivity (ISO)
        if (ACameraMetadata_getConstEntry(result, ACAMERA_SENSOR_SENSITIVITY, &entry) == ACAMERA_OK && entry.count > 0) {
            mStats.lastIso = entry.data.i32[0];
        }

        // Face Detection Bounding Boxes & Confidence Scores
        ACameraMetadata_const_entry rectEntry;
        ACameraMetadata_const_entry scoreEntry;
        if (ACameraMetadata_getConstEntry(result, ACAMERA_STATISTICS_FACE_RECTANGLES, &rectEntry) == ACAMERA_OK && rectEntry.count > 0) {
            bool hasScores = (ACameraMetadata_getConstEntry(result, ACAMERA_STATISTICS_FACE_SCORES, &scoreEntry) == ACAMERA_OK);
            mStats.faceRectangles.clear();
            uint32_t numFaces = rectEntry.count / 4;
            for (uint32_t i = 0; i < numFaces; ++i) {
                NativeFaceRect face;
                face.left = rectEntry.data.i32[i * 4 + 0];
                face.top = rectEntry.data.i32[i * 4 + 1];
                face.right = rectEntry.data.i32[i * 4 + 2];
                face.bottom = rectEntry.data.i32[i * 4 + 3];
                if (hasScores && i < scoreEntry.count) {
                    face.score = scoreEntry.data.u8[i];
                } else {
                    face.score = 100;
                }
                mStats.faceRectangles.push_back(face);
            }
        } else {
            mStats.faceRectangles.clear();
        }
    }
}

void CameraEngine::OnCaptureFailed(ACameraCaptureSession* session, ACaptureRequest* request, ACameraCaptureFailure* failure) {
    std::lock_guard<std::mutex> lock(mMutex);
    mStats.droppedFrames++;
    LOGW("Capture request failed");
}

void CameraEngine::OnImageAvailable(AImageReader* reader) {
    std::lock_guard<std::mutex> lock(mMutex);
    if (!reader) return;

    AImage* image = nullptr;
    media_status_t status = AImageReader_acquireLatestImage(reader, &image);
    if (status != AMEDIA_OK || !image) {
        return;
    }

    int32_t format = 0;
    AImage_getFormat(image, &format);

    if (format == AIMAGE_FORMAT_YUV_420_888 || format == 35) {
        // Multi-plane YUV processing
        int32_t width = 0;
        int32_t height = 0;
        AImage_getWidth(image, &width);
        AImage_getHeight(image, &height);

        // Plane 0: Y (Luminance)
        uint8_t* yData = nullptr;
        int yLen = 0;
        AImage_getPlaneData(image, 0, &yData, &yLen);
        int32_t yRowStride = 0;
        AImage_getPlaneRowStride(image, 0, &yRowStride);
        int32_t yPixelStride = 0;
        AImage_getPlanePixelStride(image, 0, &yPixelStride);

        // Plane 1: U (Chroma Cb)
        uint8_t* uData = nullptr;
        int uLen = 0;
        AImage_getPlaneData(image, 1, &uData, &uLen);
        int32_t uRowStride = 0;
        AImage_getPlaneRowStride(image, 1, &uRowStride);
        int32_t uPixelStride = 0;
        AImage_getPlanePixelStride(image, 1, &uPixelStride);

        // Plane 2: V (Chroma Cr)
        uint8_t* vData = nullptr;
        int vLen = 0;
        AImage_getPlaneData(image, 2, &vData, &vLen);
        int32_t vRowStride = 0;
        AImage_getPlaneRowStride(image, 2, &vRowStride);
        int32_t vPixelStride = 0;
        AImage_getPlanePixelStride(image, 2, &vPixelStride);

        // Compute 64-bin Luminance Histogram directly from native Y plane
        if (yData && width > 0 && height > 0) {
            uint32_t binCounts[64] = {0};
            uint64_t totalPixels = 0;
            if (yPixelStride <= 0) yPixelStride = 1;

            // Sample pixels efficiently (stride step for high-res buffers)
            int step = (width * height > 640 * 480) ? 2 : 1;

            for (int r = 0; r < height; r += step) {
                const uint8_t* row = yData + r * yRowStride;
                for (int c = 0; c < width; c += step) {
                    uint8_t yVal = row[c * yPixelStride];
                    int bin = yVal >> 2; // 0..255 mapped into 64 bins (0..63)
                    if (bin > 63) bin = 63;
                    binCounts[bin]++;
                    totalPixels++;
                }
            }

            if (mStats.luminanceHistogram.size() != 64) {
                mStats.luminanceHistogram.resize(64, 0.0f);
            }
            if (totalPixels > 0) {
                float invTotal = 1.0f / static_cast<float>(totalPixels);
                for (int i = 0; i < 64; ++i) {
                    mStats.luminanceHistogram[i] = static_cast<float>(binCounts[i]) * invTotal;
                }
            }
        }
    } else if (format == 0x100 /* AIMAGE_FORMAT_JPEG */) {
        uint8_t* data = nullptr;
        int len = 0;
        if (AImage_getPlaneData(image, 0, &data, &len) == AMEDIA_OK && data && len > 0) {
            mLatestJpegBytes.assign(data, data + len);
            mHasNewCapturedImage = true;
            LOGI("Image reader captured JPEG of %d bytes", len);
        }
    }

    AImage_delete(image);
}
