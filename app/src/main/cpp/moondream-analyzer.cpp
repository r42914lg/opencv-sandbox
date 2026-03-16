#include <jni.h>
#include <string>
#include <vector>
#include <android/log.h>
#include <opencv2/core/mat.hpp>
#include <opencv2/imgcodecs.hpp>
#include <opencv2/imgproc.hpp>

#include "llama.h"
#include "clip.h"
#include "llava.h"

#define LOG_TAG "MoondreamAnalyzer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ─── Global state ─────────────────────────────────────────────────────────────
static llama_model*   g_model   = nullptr;
static llama_context* g_ctx     = nullptr;
static clip_ctx*      g_clip    = nullptr;
static int            g_n_threads  = 4;

// ─── Init ─────────────────────────────────────────────────────────────────────
extern "C"
JNIEXPORT jboolean JNICALL
Java_com_r42914lg_facer_MoondreamAnalyzer_initModel(
        JNIEnv* env, jobject thiz, jstring model_path) {

    const char* path = env->GetStringUTFChars(model_path, nullptr);

    // ── Load clip vision encoder from same .gguf ──────────────────────────
    g_clip = clip_model_load(path, 0);  // 0 = verbosity off
    if (!g_clip) {
        LOGE("Failed to load clip vision encoder");
        env->ReleaseStringUTFChars(model_path, path);
        return JNI_FALSE;
    }

    // ── Load main LLM ─────────────────────────────────────────────────────
    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;

    g_model = llama_model_load_from_file(path, model_params);
    if (!g_model) {
        LOGE("Failed to load model");
        env->ReleaseStringUTFChars(model_path, path);
        return JNI_FALSE;
    }

    // ── Create context ────────────────────────────────────────────────────
    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx     = 2048;
    ctx_params.n_threads = g_n_threads;

    g_ctx = llama_init_from_model(g_model, ctx_params);
    if (!g_ctx) {
        LOGE("Failed to create context");
        env->ReleaseStringUTFChars(model_path, path);
        return JNI_FALSE;
    }

    env->ReleaseStringUTFChars(model_path, path);
    LOGI("Model and vision encoder loaded successfully");
    return JNI_TRUE;
}

// ─── YUV Y-plane → RGB pixels ─────────────────────────────────────────────────
static std::vector<uint8_t> yPlaneToRgb(
        const uint8_t* y, int width, int height) {

    std::vector<uint8_t> rgb(width * height * 3);
    for (int i = 0; i < width * height; i++) {
        uint8_t luma = y[i];
        rgb[i * 3 + 0] = luma;  // R
        rgb[i * 3 + 1] = luma;  // G
        rgb[i * 3 + 2] = luma;  // B
    }
    return rgb;
}

// ─── Analyze ──────────────────────────────────────────────────────────────────
extern "C"
JNIEXPORT jstring JNICALL
Java_com_r42914lg_facer_MoondreamAnalyzer_analyzeImage(
        JNIEnv* env, jobject thiz,
        jbyteArray y_bytes,
        jint width, jint height,
        jstring prompt_str) {

    if (!g_model || !g_ctx) {
        return env->NewStringUTF("Model not initialized");
    }

// ── Convert Y-plane to RGB ────────────────────────────────────────────────
    jbyte* y_data = env->GetByteArrayElements(y_bytes, nullptr);
    cv::Mat gray(height, width, CV_8UC1, (uint8_t*)y_data);

    cv::Mat rgb_mat;
    cv::cvtColor(gray, rgb_mat, cv::COLOR_GRAY2RGB);

    env->ReleaseByteArrayElements(y_bytes, y_data, JNI_ABORT);

// ── Encode to JPEG ────────────────────────────────────────────────────────
    std::vector<uint8_t> jpeg_bytes;
    cv::imencode(".jpg", rgb_mat, jpeg_bytes);

// ── Embed image via LLaVA helper ──────────────────────────────────────────
    llava_image_embed* embed = llava_image_embed_make_with_bytes(
            g_clip,
            g_n_threads,
            jpeg_bytes.data(),
            (int)jpeg_bytes.size()
    );

    if (!embed) {
        LOGE("Failed to embed image");
        return env->NewStringUTF("Image embedding failed");
    }

    // ── Build prompt ──────────────────────────────────────────────────────────
    const char* prompt = env->GetStringUTFChars(prompt_str, nullptr);

    // Moondream2 prompt format
    std::string full_prompt =
            "<image>\n\nQuestion: " + std::string(prompt) + "\n\nAnswer:";

    env->ReleaseStringUTFChars(prompt_str, prompt);

// ── Tokenize ──────────────────────────────────────────────────────────────
    std::vector<llama_token> tokens(full_prompt.size() + 64);
    int n_tokens = llama_tokenize(
            llama_model_get_vocab(g_model),  // takes vocab, not model directly
            full_prompt.c_str(),
            (int)full_prompt.size(),
            tokens.data(),
            (int)tokens.size(),
            true,   // add_bos
            false   // special
    );
    tokens.resize(n_tokens);

    // ── Eval image embed first ────────────────────────────────────────────────
    llava_eval_image_embed(g_ctx, embed, 512, nullptr);
    llava_image_embed_free(embed);

    // ── Eval text tokens ──────────────────────────────────────────────────────
    llama_batch batch = llama_batch_get_one(tokens.data(), (int)tokens.size());
    llama_decode(g_ctx, batch);

    // ── Generate response ─────────────────────────────────────────────────────
    // ── Init sampler ──────────────────────────────────────────────────────────
    llama_sampler* sampler = llama_sampler_chain_init(
            llama_sampler_chain_default_params()
    );
    llama_sampler_chain_add(sampler, llama_sampler_init_greedy());

    // ── Generate response ─────────────────────────────────────────────────────
    std::string result;
    const int max_tokens = 256;

    for (int i = 0; i < max_tokens; i++) {
        llama_token token = llama_sampler_sample(sampler, g_ctx, -1);

        if (llama_vocab_is_eog(llama_model_get_vocab(g_model), token)) break;

        // token → string
        char buf[256];
        int n = llama_token_to_piece(
                llama_model_get_vocab(g_model),
                token,
                buf, sizeof(buf),
                0, false
        );
        if (n > 0) result.append(buf, n);

        // eval the new token
        llama_batch next = llama_batch_get_one(&token, 1);
        if (llama_decode(g_ctx, next) != 0) {
            LOGE("llama_decode failed");
            break;
        }
    }

    llama_sampler_free(sampler);
    llama_kv_self_clear(g_ctx);

    return env->NewStringUTF(result.c_str());
}

// ─── Cleanup ──────────────────────────────────────────────────────────────────
extern "C"
JNIEXPORT void JNICALL
Java_com_r42914lg_facer_MoondreamAnalyzer_release(
        JNIEnv* env, jobject thiz) {

    if (g_ctx)   { llama_free(g_ctx);         g_ctx   = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }
    if (g_clip)  { clip_free(g_clip);         g_clip  = nullptr; }
}