#include <jni.h>
#include <algorithm>
#include <atomic>
#include <mutex>
#include <string>
#include <vector>
#include "llama.h"

namespace {
std::mutex g_mutex;
llama_model* g_model = nullptr;
llama_context* g_context = nullptr;
const llama_vocab* g_vocab = nullptr;
bool g_backend_ready = false;
std::atomic<bool> g_cancel_requested{false};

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
    const char* chars = env->GetStringUTFChars(path_value, nullptr);
    if (!chars) return JNI_FALSE;
    const std::string path(chars);
    env->ReleaseStringUTFChars(path_value, chars);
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
    const char* chars = env->GetStringUTFChars(prompt_value, nullptr);
    if (!chars) return nullptr;
    const std::string prompt(chars);
    env->ReleaseStringUTFChars(prompt_value, chars);
    if (prompt.empty() || prompt.size() > 80U * 1024U) return nullptr;

    std::lock_guard<std::mutex> guard(g_mutex);
    if (!g_context || !g_vocab) return nullptr;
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
    return cancelled || output.empty() ? nullptr : env->NewStringUTF(output.c_str());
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
