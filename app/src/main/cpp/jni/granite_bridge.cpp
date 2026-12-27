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

bool decode(const std::vector<llama_token>& tokens) {
    if (!g_context || tokens.empty()) return false;
    for (size_t offset = 0; offset < tokens.size(); offset += kDecodeBatchSize) {
        if (g_cancel_requested.load(std::memory_order_relaxed)) return false;
        const auto count = static_cast<int32_t>(
            std::min(tokens.size() - offset, static_cast<size_t>(kDecodeBatchSize)));
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
        llama_batch batch = llama_batch_init(count, 0, 1);
#pragma GCC diagnostic pop
        if (!batch.token || !batch.pos || !batch.n_seq_id || !batch.seq_id || !batch.logits) {
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
            llama_batch_free(batch);
#pragma GCC diagnostic pop
            return false;
        }
        batch.n_tokens = count;
        for (int32_t i = 0; i < count; ++i) {
            const size_t token_index = offset + static_cast<size_t>(i);
            batch.token[i] = tokens[token_index];
            batch.pos[i] = static_cast<llama_pos>(token_index);
            batch.n_seq_id[i] = 1;
            batch.seq_id[i][0] = 0;
            batch.logits[i] = token_index + 1U == tokens.size() ? 1 : 0;
        }
        const int status = llama_decode(g_context, batch);
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
        llama_batch_free(batch);
#pragma GCC diagnostic pop
        if (status != 0 || g_cancel_requested.load(std::memory_order_relaxed)) return false;
    }
    return true;
}
}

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

    g_cancel_requested.store(false, std::memory_order_relaxed);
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
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
        llama_batch batch = llama_batch_init(1, 0, 1);
#pragma GCC diagnostic pop
        if (!batch.token || !batch.pos || !batch.n_seq_id || !batch.seq_id || !batch.logits) {
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
            llama_batch_free(batch);
#pragma GCC diagnostic pop
            break;
        }
        batch.n_tokens = 1;
        batch.token[0] = token;
        batch.pos[0] = static_cast<llama_pos>(pos);
        batch.n_seq_id[0] = 1;
        batch.seq_id[0][0] = 0;
        batch.logits[0] = 1;
        const int status = llama_decode(g_context, batch);
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
        llama_batch_free(batch);
#pragma GCC diagnostic pop
        if (status != 0 || g_cancel_requested.load(std::memory_order_relaxed)) break;
    }
    const bool cancelled = g_cancel_requested.load(std::memory_order_relaxed);
    llama_sampler_free(sampler);
    return cancelled || output.empty() ? nullptr : env->NewStringUTF(output.c_str());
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
