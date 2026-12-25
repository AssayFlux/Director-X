#include <jni.h>

#include <memory>
#include <string>

#include "moli/engine/engine.hpp"
#include "moli/engine/workers.hpp"
#include <nlohmann/json.hpp>

namespace {
using nlohmann::json;

// Keep the registry alive longer than Engine: Engine intentionally retains a
// reference to the registry. This is the process-wide Android MOLI runtime.
struct AndroidMoliRuntime {
    moli::engine::ToolRegistry workers;
    moli::engine::Engine engine{workers};
};

AndroidMoliRuntime& runtime() {
    static AndroidMoliRuntime instance;
    return instance;
}

jstring to_java(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}

std::string engine_info() {
    auto& active = runtime();
    const auto registered = active.workers.describe();
    const auto memory = moli::memory::read_system_memory();
    return json{
        {"engine", "MOLI"},
        {"version", "0.1.0"},
        {"runtime", "Android NDK"},
        {"coreLinked", true},
        {"engineConstructed", true},
        {"registryConstructed", true},
        {"registeredWorkerCount", registered.size()},
        {"memoryTelemetryAvailable", memory.valid},
        {"status", registered.empty()
            ? "MOLI orchestration engine and registry are live; Android worker adapters are not registered"
            : "MOLI orchestration engine is live"}
    }.dump();
}

std::string worker_catalog() {
    // Catalogue identities are deliberately distinct from registered tools.
    // Only a concrete registered Tool can be reported as available.
    auto& active = runtime();
    const auto registered = active.workers.describe();
    json result = json::array();
    for (const auto& worker : moli::engine::workers::catalog) {
        const std::string code(worker.code);
        bool available = false;
        std::string registered_name;
        for (const auto& descriptor : registered) {
            if (descriptor.codename == code) {
                available = true;
                registered_name = descriptor.name;
                break;
            }
        }
        result.push_back({
            {"codename", code},
            {"role", std::string(worker.role)},
            {"upstreamBackend", std::string(worker.primary_backend)},
            {"kind", code == "SAGE" ? "planner" : "worker"},
            {"optional", code == "GRANITE"},
            {"available", available},
            {"availability", available ? "registered" : "not_integrated"},
            {"registeredTool", registered_name},
            {"reason", available ? "" :
                "Catalogue identity only; a concrete Android Tool adapter and acceptance tests are pending."}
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
