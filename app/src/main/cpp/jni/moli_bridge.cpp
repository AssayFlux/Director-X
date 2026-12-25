#include <jni.h>

#include <string>

#include "moli/engine/workers.hpp"
#include <nlohmann/json.hpp>

namespace {
using nlohmann::json;

jstring to_java(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}

std::string engine_info() {
    return json{
        {"engine", "MOLI"},
        {"version", "0.1.0"},
        {"runtime", "Android NDK"},
        {"coreLinked", true},
        {"registeredWorkerCount", 0},
        {"status", "orchestration core linked; Android workers are not registered yet"}
    }.dump();
}

std::string worker_catalog() {
    json result = json::array();
    for (const auto& worker : moli::engine::workers::catalog) {
        const std::string code(worker.code);
        result.push_back({
            {"codename", code},
            {"role", std::string(worker.role)},
            {"upstreamBackend", std::string(worker.primary_backend)},
            {"kind", code == "SAGE" ? "planner" : "worker"},
            {"optional", code == "GRANITE"},
            {"available", false},
            {"availability", "not_integrated"},
            {"reason", "Catalogue identity only; Android backend, ABI, assets and acceptance tests are pending."}
        });
    }
    return result.dump();
}
} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeEngineInfo(
    JNIEnv* env, jobject) {
    return to_java(env, engine_info());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_directorx_editor_nativeengine_MoliEngineBridge_nativeWorkerCatalog(
    JNIEnv* env, jobject) {
    return to_java(env, worker_catalog());
}
