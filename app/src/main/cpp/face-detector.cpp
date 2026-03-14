#include <jni.h>
#include <string>
#include <vector>
#include <android/log.h>
#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>

#include <opencv2/opencv.hpp>

#define LOG_TAG "FaceDetector"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static cv::CascadeClassifier g_classifier;

// ─── Init: load cascade XML from Android assets ──────────────────────────────
extern "C"
JNIEXPORT jboolean JNICALL
Java_com_r42914lg_facer_FaceDetector_initClassifier(
        JNIEnv* env, jobject thiz, jobject asset_manager) {

    AAssetManager* mgr = AAssetManager_fromJava(env, asset_manager);
    AAsset* asset = AAssetManager_open(
            mgr, "haarcascade_frontalface_default.xml", AASSET_MODE_BUFFER);

    if (!asset) {
        LOGE("Failed to open cascade asset");
        return JNI_FALSE;
    }

    // Write asset bytes to a temp file OpenCV can read
    off_t length = AAsset_getLength(asset);
    std::vector<char> buffer(length);
    AAsset_read(asset, buffer.data(), length);
    AAsset_close(asset);

    // Write to app cache dir via a path passed from Kotlin
    // (OpenCV CascadeClassifier requires a file path, not a buffer)
    // We'll receive the cache path as a parameter — see Kotlin side
    return JNI_TRUE;  // placeholder — full version in next step
}

// ─── Init with file path (preferred approach) ────────────────────────────────
extern "C"
JNIEXPORT jboolean JNICALL
Java_com_r42914lg_facer_FaceDetector_initClassifierFromPath(
        JNIEnv* env, jobject thiz, jstring cascade_path) {

    const char* path = env->GetStringUTFChars(cascade_path, nullptr);
    bool loaded = g_classifier.load(path);
    env->ReleaseStringUTFChars(cascade_path, path);

    if (!loaded) {
        LOGE("Failed to load cascade from path");
        return JNI_FALSE;
    }

    LOGI("Cascade classifier loaded successfully");
    return JNI_TRUE;
}

// ─── Detect faces in a YUV frame ─────────────────────────────────────────────
extern "C"
JNIEXPORT jintArray JNICALL
Java_com_r42914lg_facer_FaceDetector_detectFaces(
        JNIEnv* env, jobject thiz,
        jbyteArray yuv_data,
        jint width, jint height) {

    if (g_classifier.empty()) {
        LOGE("Classifier not loaded");
        return env->NewIntArray(0);
    }

    // Get raw YUV bytes
    jbyte* yuv_bytes = env->GetByteArrayElements(yuv_data, nullptr);

    // Y-plane is the first width*height bytes of YUV_420_888
    // This is already grayscale — no conversion needed
    cv::Mat gray(height, width, CV_8UC1, (unsigned char*)yuv_bytes);

    // Downscale for faster detection
    cv::Mat small;
    const double scale = 0.5;
    cv::resize(gray, small, cv::Size(), scale, scale);

    // Improve contrast
    cv::equalizeHist(small, small);

    // Detect faces
    std::vector<cv::Rect> faces;
    g_classifier.detectMultiScale(
            small,
            faces,
            1.1,          // scaleFactor  — how much image is reduced each pass
            3,            // minNeighbors — higher = fewer detections, less noise
            0,            // flags
            cv::Size(30, 30)  // minSize
    );

    env->ReleaseByteArrayElements(yuv_data, yuv_bytes, JNI_ABORT);

    // Pack results: each face = 4 ints {x, y, w, h}, scaled back up
    jintArray result = env->NewIntArray((jsize)(faces.size() * 4));
    if (faces.empty()) return result;

    std::vector<jint> packed;
    packed.reserve(faces.size() * 4);
    for (const auto& r : faces) {
        packed.push_back((jint)(r.x      / scale));
        packed.push_back((jint)(r.y      / scale));
        packed.push_back((jint)(r.width  / scale));
        packed.push_back((jint)(r.height / scale));
    }

    env->SetIntArrayRegion(result, 0, (jsize)packed.size(), packed.data());
    return result;
}