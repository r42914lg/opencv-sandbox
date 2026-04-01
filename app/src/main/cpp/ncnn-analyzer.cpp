#include <jni.h>
#include <android/log.h>
#include <string>
#include <vector>
#include <sstream>
#include <iomanip>
#include "net.h"

#define TAG "NcnnAnalyzer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

// ── Model instances ───────────────────────────────────────────────────────────
static ncnn::Net ageGenderNet;
static bool      netsReady = false;

// ── Helpers ───────────────────────────────────────────────────────────────────

// Y-plane → ncnn::Mat (resize + normalize to [-1,1])
static ncnn::Mat yplane_to_mat(const uint8_t* y, int srcW, int srcH,
        int dstW, int dstH)
{
    // Build a 1-channel mat from Y, then resize
    ncnn::Mat src = ncnn::Mat::from_pixels(y, ncnn::Mat::PIXEL_GRAY, srcW, srcH);
    ncnn::Mat dst;
    ncnn::resize_bilinear(src, dst, dstW, dstH);

    // Normalize to mean=0.5 std=0.5  →  [-1, 1]
    const float mean[]  = { 127.5f };
    const float norm[]  = { 1.f / 127.5f };
    dst.substract_mean_normalize(mean, norm);
    return dst;
}

static int argmax(const float* data, int n) {
    int best = 0;
    for (int i = 1; i < n; ++i)
        if (data[i] > data[best]) best = i;
    return best;
}

// ── JNI: init ─────────────────────────────────────────────────────────────────
extern "C"
JNIEXPORT jboolean JNICALL
Java_com_r42914lg_facer_NcnnAnalyzer_initModels(
        JNIEnv* env,
        jobject,
        jstring jAgParam,
        jstring jAgBin)
{
    auto str = [&](jstring j) {
        const char* c = env->GetStringUTFChars(j, nullptr);
        std::string s(c);
        env->ReleaseStringUTFChars(j, c);
        return s;
    };

    ageGenderNet.opt.num_threads = 2;

    bool ok =
            ageGenderNet.load_param(str(jAgParam).c_str()) == 0 &&
                    ageGenderNet.load_model(str(jAgBin).c_str())   == 0;

    netsReady = ok;
    LOGI("initModels: %s", ok ? "OK" : "FAILED");
    return ok ? JNI_TRUE : JNI_FALSE;
}

// ── JNI: analyze ──────────────────────────────────────────────────────────────
extern "C"
JNIEXPORT jstring JNICALL
Java_com_r42914lg_facer_NcnnAnalyzer_analyzeImage(
        JNIEnv* env, jobject,
        jbyteArray jYBytes, jint width, jint height)
{
    if (!netsReady) return env->NewStringUTF("");

    const uint8_t* y = reinterpret_cast<const uint8_t*>(
            env->GetByteArrayElements(jYBytes, nullptr));

    // ── Age / Gender (input 64×64) ────────────────────────────────────────────
    int age    = 0;
    {
        ncnn::Mat in = yplane_to_mat(y, width, height, 64, 64);
        ncnn::Extractor ex = ageGenderNet.create_extractor();
        ex.input("in0", in);
        ncnn::Mat ageOut, genderOut;
        ex.extract("out0",ageOut);
        age  = static_cast<int>(ageOut[0] + 0.5f);
    }


    env->ReleaseByteArrayElements(jYBytes,
            reinterpret_cast<jbyte*>(const_cast<uint8_t*>(y)), JNI_ABORT);
    // ── Format result string ──────────────────────────────────────────────────
    std::ostringstream ss;
    ss << "Age: " << age;
    return env->NewStringUTF(ss.str().c_str());
}