#include <jni.h>
#include <algorithm>
#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>
#include <limits>
#include "llama.h"

namespace {
std::string from_java_string(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    jclass type = env->FindClass("java/lang/String");
    if (type == nullptr) return {};
    jmethodID get_bytes = env->GetMethodID(type, "getBytes", "(Ljava/lang/String;)[B");
    jstring charset = env->NewStringUTF("UTF-8");
    if (get_bytes == nullptr || charset == nullptr) {
        if (charset != nullptr) env->DeleteLocalRef(charset);
        env->DeleteLocalRef(type);
        if (env->ExceptionCheck()) env->ExceptionClear();
        return {};
    }
    auto bytes = static_cast<jbyteArray>(env->CallObjectMethod(value, get_bytes, charset));
    env->DeleteLocalRef(charset);
    if (env->ExceptionCheck() || bytes == nullptr) {
        if (bytes != nullptr) env->DeleteLocalRef(bytes);
        env->DeleteLocalRef(type);
        if (env->ExceptionCheck()) env->ExceptionClear();
        return {};
    }
    const jsize size = env->GetArrayLength(bytes);
    std::string result;
    if (size > 0) {
        std::vector<jbyte> data(static_cast<std::size_t>(size));
        env->GetByteArrayRegion(bytes, 0, size, data.data());
        if (!env->ExceptionCheck()) result.assign(reinterpret_cast<const char*>(data.data()), data.size());
    }
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        result.clear();
    }
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(type);
    return result;
}

jstring to_java_string(JNIEnv* env, const std::string& value) {
    if (value.size() > static_cast<std::size_t>(std::numeric_limits<jsize>::max())) return nullptr;
    jclass type = env->FindClass("java/lang/String");
    if (type == nullptr) return nullptr;
    jmethodID constructor = env->GetMethodID(type, "<init>", "([BLjava/lang/String;)V");
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(value.size()));
    jstring charset = env->NewStringUTF("UTF-8");
    if (constructor == nullptr || bytes == nullptr || charset == nullptr) {
        if (bytes != nullptr) env->DeleteLocalRef(bytes);
        if (charset != nullptr) env->DeleteLocalRef(charset);
        env->DeleteLocalRef(type);
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    if (!value.empty()) {
        env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(value.size()),
            reinterpret_cast<const jbyte*>(value.data()));
    }
    jobject result = nullptr;
    if (!env->ExceptionCheck()) result = env->NewObject(type, constructor, bytes, charset);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        result = nullptr;
    }
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(type);
    return static_cast<jstring>(result);
}

std::mutex g_mutex;
llama_model* g_model = nullptr;
llama_context* g_context = nullptr;
const llama_vocab* g_vocab = nullptr;
bool g_backend_ready = false;
std::atomic<bool> g_cancel_requested{false};
std::atomic<bool> g_generating{false};
std::atomic<int32_t> g_generated_tokens{0};
std::atomic<int32_t> g_total_tokens{0};

struct GenerationProgressScope {
    explicit GenerationProgressScope(int32_t total) {
        g_generated_tokens.store(0, std::memory_order_relaxed);
        g_total_tokens.store(total, std::memory_order_relaxed);
        g_generating.store(true, std::memory_order_release);
    }
    ~GenerationProgressScope() {
        g_generating.store(false, std::memory_order_release);
    }
};

// Generic JSON-object grammar. The Kotlin decoder remains the authoritative
// schema/allowlist validator for AI edit operations after token generation.
constexpr const char* kGraniteJsonObjectGrammar = R"GBNF(
root ::= ws object ws
value ::= object | array | string | number | "true" | "false" | "null"
object ::= "{" ws (string ws ":" ws value (ws "," ws string ws ":" ws value)*)? "}"
array ::= "[" ws (value (ws "," ws value)*)? "]"
string ::= "\"" ( [^"\\] | "\\" (["\\/bfnrt] | "u" [0-9a-fA-F]{4}) )* "\""
number ::= "-"? ("0" | [1-9] [0-9]*) ("." [0-9]+)? ([eE] [+-]? [0-9]+)?
ws ::= [ \t\n\r]*
)GBNF";


void unload_locked() {
    if (g_context) { llama_free(g_context); g_context = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; g_vocab = nullptr; }
}
constexpr int32_t kDecodeBatchSize = 512;

bool process_tokens(const std::vector<llama_token>& tokens, size_t base_position) {
    if (!g_context || tokens.empty()) return false;
    llama_batch_ext* batch = llama_batch_ext_init(g_context);
    if (!batch) return false;
    bool success = true;
    for (size_t offset = 0; offset < tokens.size() && success; offset += kDecodeBatchSize) {
        if (g_cancel_requested.load(std::memory_order_relaxed)) {
            success = false;
            break;
        }
        llama_batch_ext_clear(batch);
        const size_t count = std::min(tokens.size() - offset, static_cast<size_t>(kDecodeBatchSize));
        for (size_t i = 0; i < count; ++i) {
            const size_t token_index = offset + i;
            const int32_t batch_index = llama_batch_ext_add_token(batch, 0, tokens[token_index]);
            if (batch_index < 0) {
                success = false;
                break;
            }
            const llama_pos position = static_cast<llama_pos>(base_position + token_index);
            if (!llama_batch_ext_set_pos(batch, batch_index, &position) ||
                !llama_batch_ext_set_output_logits(batch, batch_index, token_index + 1U == tokens.size())) {
                success = false;
                break;
            }
        }
        if (success) {
            const int status = llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, batch);
            success = status == 0 && !g_cancel_requested.load(std::memory_order_relaxed);
        }
    }
    llama_batch_ext_free(batch);
    return success;
}

bool decode(const std::vector<llama_token>& tokens) {
    return process_tokens(tokens, 0U);
}

bool decode_next(llama_token token, size_t position) {
    return process_tokens(std::vector<llama_token>{token}, position);
}
} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_directorx_editor_ai_GraniteNativeBridge_nativeLoad(
    JNIEnv* env, jobject, jstring path_value, jint threads, jint context_tokens) {
    if (!path_value || threads < 1 || threads > 8 || context_tokens < 512 || context_tokens > 8192)
        return JNI_FALSE;
    const std::string path = from_java_string(env, path_value);
    if (env->ExceptionCheck() || path.empty()) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return JNI_FALSE;
    }
    std::lock_guard<std::mutex> guard(g_mutex);
    unload_locked();
    if (!g_backend_ready) { llama_backend_init(); g_backend_ready = true; }
    auto model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    g_model = llama_model_load_from_file(path.c_str(), model_params);
    if (!g_model) return JNI_FALSE;
    auto context_params = llama_context_default_params();
    const auto trained = static_cast<uint32_t>(std::max(512, llama_model_n_ctx_train(g_model)));
    context_params.n_ctx = std::min(static_cast<uint32_t>(context_tokens), trained);
    context_params.n_batch = 512;
    context_params.n_ubatch = 512;
    context_params.n_threads = threads;
    context_params.n_threads_batch = threads;
    g_context = llama_init_from_model(g_model, context_params);
    if (!g_context) { unload_locked(); return JNI_FALSE; }
    g_vocab = llama_model_get_vocab(g_model);
    if (!g_vocab) { unload_locked(); return JNI_FALSE; }
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_ai_GraniteNativeBridge_nativeGenerate(
    JNIEnv* env, jobject, jstring prompt_value, jint max_tokens) {
    if (!prompt_value || max_tokens < 1 || max_tokens > 2048) return nullptr;
    const std::string prompt = from_java_string(env, prompt_value);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }
    if (prompt.empty() || prompt.size() > 80U * 1024U) return nullptr;

    std::lock_guard<std::mutex> guard(g_mutex);
    if (!g_context || !g_vocab) return nullptr;
    GenerationProgressScope progress_scope(max_tokens);
    llama_memory_clear(llama_get_memory(g_context), true);
    std::vector<llama_token> tokens(8192);
    const int32_t count = llama_tokenize(g_vocab, prompt.c_str(),
        static_cast<int32_t>(prompt.size()), tokens.data(),
        static_cast<int32_t>(tokens.size()), true, true);
    if (count <= 0 || static_cast<uint32_t>(count) >= llama_n_ctx(g_context)) return nullptr;
    tokens.resize(static_cast<size_t>(count));
    if (!decode(tokens) || g_cancel_requested.load(std::memory_order_relaxed)) return nullptr;

    auto sampler_params = llama_sampler_chain_default_params();
    llama_sampler* sampler = llama_sampler_chain_init(sampler_params);
    if (!sampler) return nullptr;
    llama_sampler* json_grammar = llama_sampler_init_grammar(
        g_vocab, kGraniteJsonObjectGrammar, "root");
    if (!json_grammar) {
        llama_sampler_free(sampler);
        return nullptr;
    }
    llama_sampler_chain_add(sampler, json_grammar);
    llama_sampler_chain_add(sampler, llama_sampler_init_greedy());
    std::string output;
    const uint32_t context_limit = llama_n_ctx(g_context);
    for (int32_t i = 0; i < max_tokens; ++i) {
        if (g_cancel_requested.load(std::memory_order_relaxed)) break;
        const llama_token token = llama_sampler_sample(sampler, g_context, -1);
        if (llama_vocab_is_eog(g_vocab, token)) break;
        llama_sampler_accept(sampler, token);
        g_generated_tokens.store(i + 1, std::memory_order_release);
        char piece[512]{};
        int32_t size = llama_token_to_piece(g_vocab, token, piece, sizeof(piece), 0, false);
        if (size < 0) {
            std::vector<char> expanded(static_cast<size_t>(-size) + 1U);
            size = llama_token_to_piece(g_vocab, token, expanded.data(),
                static_cast<int32_t>(expanded.size()), 0, false);
            if (size > 0) output.append(expanded.data(), static_cast<size_t>(size));
        } else if (size > 0) output.append(piece, static_cast<size_t>(size));
        if (output.size() > 1'000'000U) break;
        const uint32_t pos = static_cast<uint32_t>(tokens.size()) + static_cast<uint32_t>(i);
        if (pos + 1U >= context_limit) break;
        if (!decode_next(token, static_cast<size_t>(pos))) break;
    }
    const bool cancelled = g_cancel_requested.load(std::memory_order_relaxed);
    llama_sampler_free(sampler);
    return cancelled || output.empty() ? nullptr : to_java_string(env, output);
}

extern "C" JNIEXPORT jfloat JNICALL
Java_com_directorx_editor_ai_GraniteNativeBridge_nativeGetProgress(JNIEnv*, jobject) {
    if (!g_generating.load(std::memory_order_acquire)) return -1.0f;
    const int32_t total = g_total_tokens.load(std::memory_order_relaxed);
    if (total <= 0) return 0.0f;
    const int32_t generated = g_generated_tokens.load(std::memory_order_acquire);
    return std::clamp(static_cast<float>(generated) / static_cast<float>(total), 0.0f, 0.99f);
}

extern "C" JNIEXPORT void JNICALL
Java_com_directorx_editor_ai_GraniteNativeBridge_nativeResetCancel(JNIEnv*, jobject) {
    // Kotlin calls this while holding the model lifecycle mutex, before it
    // schedules nativeGenerate. Never reset cancellation inside generation:
    // that would erase a cancellation that races with JNI thread startup.
    g_cancel_requested.store(false, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_directorx_editor_ai_GraniteNativeBridge_nativeCancel(JNIEnv*, jobject) {
    // This deliberately does not acquire g_mutex: nativeGenerate owns it while
    // decoding tokens, and cancellation must be able to reach that loop.
    g_cancel_requested.store(true, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_directorx_editor_ai_GraniteNativeBridge_nativeUnload(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> guard(g_mutex);
    unload_locked();
}
