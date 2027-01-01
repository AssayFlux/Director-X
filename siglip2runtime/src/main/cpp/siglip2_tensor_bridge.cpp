#include <jni.h>
#include <dlfcn.h>
#include <cstdint>
#include <limits>
#include <string>
#include <vector>
#include "onnxruntime_c_api.h"

namespace {
void throwIllegalArgument(JNIEnv* env, const char* message) {
    jclass exceptionClass = env->FindClass("java/lang/IllegalArgumentException");
    if (exceptionClass != nullptr) env->ThrowNew(exceptionClass, message);
}

void throwIllegalState(JNIEnv* env, const char* message) {
    jclass exceptionClass = env->FindClass("java/lang/IllegalStateException");
    if (exceptionClass != nullptr) env->ThrowNew(exceptionClass, message);
}

const OrtApi* resolveOrtApi(void** libraryHandle) {
    *libraryHandle = dlopen("libonnxruntime.so", RTLD_NOW | RTLD_LOCAL);
    if (*libraryHandle == nullptr) return nullptr;
    auto getApiBase = reinterpret_cast<const OrtApiBase* (ORT_API_CALL*)()>(
            dlsym(*libraryHandle, "OrtGetApiBase"));
    if (getApiBase == nullptr) return nullptr;
    const OrtApiBase* base = getApiBase();
    return base == nullptr ? nullptr : base->GetApi(ORT_API_VERSION);
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_ai_onnxruntime_Siglip2Uint16TensorBridge_createUint16TensorNative(
        JNIEnv* env, jclass, jobject buffer, jlongArray shapeArray) {
    if (buffer == nullptr || shapeArray == nullptr) {
        throwIllegalArgument(env, "UINT16 buffer and shape are required");
        return 0;
    }
    void* data = env->GetDirectBufferAddress(buffer);
    const jlong capacity = env->GetDirectBufferCapacity(buffer);
    if (data == nullptr || capacity <= 0) {
        throwIllegalArgument(env, "UINT16 tensor requires a non-empty direct buffer");
        return 0;
    }

    const jsize rank = env->GetArrayLength(shapeArray);
    if (rank <= 0 || rank > 8) {
        throwIllegalArgument(env, "UINT16 tensor rank must be between 1 and 8");
        return 0;
    }
    std::vector<jlong> dimensions(static_cast<size_t>(rank));
    env->GetLongArrayRegion(shapeArray, 0, rank, dimensions.data());
    if (env->ExceptionCheck()) return 0;

    uint64_t elements = 1;
    for (jlong dimension : dimensions) {
        if (dimension <= 0 ||
            elements > std::numeric_limits<uint64_t>::max() / static_cast<uint64_t>(dimension)) {
            throwIllegalArgument(env, "Invalid UINT16 tensor dimensions");
            return 0;
        }
        elements *= static_cast<uint64_t>(dimension);
    }
    if (elements > std::numeric_limits<uint64_t>::max() / sizeof(uint16_t) ||
        elements * sizeof(uint16_t) != static_cast<uint64_t>(capacity)) {
        throwIllegalArgument(env, "UINT16 tensor byte count does not match its shape");
        return 0;
    }

    void* libraryHandle = nullptr;
    const OrtApi* api = resolveOrtApi(&libraryHandle);
    if (api == nullptr) {
        if (libraryHandle != nullptr) dlclose(libraryHandle);
        throwIllegalState(env, "Could not resolve ONNX Runtime C API v28");
        return 0;
    }

    OrtMemoryInfo* memoryInfo = nullptr;
    OrtStatus* status = api->CreateCpuMemoryInfo(
            OrtArenaAllocator, OrtMemTypeDefault, &memoryInfo);
    if (status != nullptr) {
        const char* message = api->GetErrorMessage(status);
        throwIllegalState(env, message == nullptr ? "CreateCpuMemoryInfo failed" : message);
        api->ReleaseStatus(status);
        dlclose(libraryHandle);
        return 0;
    }

    std::vector<int64_t> shape(static_cast<size_t>(rank));
    for (jsize i = 0; i < rank; ++i) shape[static_cast<size_t>(i)] = dimensions[static_cast<size_t>(i)];
    OrtValue* value = nullptr;
    status = api->CreateTensorWithDataAsOrtValue(
            memoryInfo,
            data,
            static_cast<size_t>(capacity),
            shape.data(),
            shape.size(),
            ONNX_TENSOR_ELEMENT_DATA_TYPE_UINT16,
            &value);
    api->ReleaseMemoryInfo(memoryInfo);
    if (status != nullptr) {
        // Copy the message and release the status while the ONNX Runtime
        // library handle is still valid. Calling through OrtApi after dlclose
        // is undefined even when the Java runtime normally holds another ref.
        const char* message = api->GetErrorMessage(status);
        const std::string errorMessage =
                message == nullptr ? "CreateTensorWithDataAsOrtValue failed" : message;
        api->ReleaseStatus(status);
        dlclose(libraryHandle);
        throwIllegalState(env, errorMessage.c_str());
        return 0;
    }
    dlclose(libraryHandle);
    return reinterpret_cast<jlong>(value);
}
