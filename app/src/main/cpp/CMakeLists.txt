cmake_minimum_required(VERSION 3.22.1)
project(directorx_gamma_native LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Android and host targets compile the portable orchestration core from engine/core
# and the shared memory subsystem from MAAM/native. Host-only POSIX runners remain in engine/host.
set(ENGINE_CORE_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../../../engine/core")
set(ENGINE_INCLUDE "${ENGINE_CORE_ROOT}/include")
set(MAAM_NATIVE_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../../../MAAM/native")
set(MAAM_INCLUDE "${MAAM_NATIVE_ROOT}/include")
set(MOLI_JSON_INCLUDE "${CMAKE_CURRENT_LIST_DIR}/../../../../third_party/Core/Serialization/nlohmann-json/single_include")
if(NOT EXISTS "${MOLI_JSON_INCLUDE}/nlohmann/json.hpp")
    message(FATAL_ERROR "MOLI vendored nlohmann-json header is missing: ${MOLI_JSON_INCLUDE}")
endif()

# Android-safe MOLI core. POSIX command runners and command-backed worker
# adapters are deliberately excluded; Android workers must use in-process
# APIs (JNI/NDK, SAF descriptors, and platform services), never shell tools.
add_library(moli_engine STATIC
    "${ENGINE_CORE_ROOT}/src/engine.cpp"
    "${MAAM_NATIVE_ROOT}/src/memory_manager.cpp"
)
set_target_properties(moli_engine PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(moli_engine PUBLIC "${ENGINE_INCLUDE}" "${MAAM_INCLUDE}" "${MOLI_JSON_INCLUDE}")
target_compile_features(moli_engine PUBLIC cxx_std_20)
target_compile_options(moli_engine PRIVATE -Wall -Wextra -Werror -fexceptions -frtti)

add_library(directorx_moli SHARED jni/moli_bridge.cpp)
target_include_directories(directorx_moli PRIVATE "${ENGINE_INCLUDE}" "${MAAM_INCLUDE}" "${MOLI_JSON_INCLUDE}")
target_compile_features(directorx_moli PRIVATE cxx_std_20)
target_compile_options(directorx_moli PRIVATE -Wall -Wextra -Werror -fexceptions -frtti -fvisibility=hidden)
target_link_options(directorx_moli PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")
find_library(android-log-lib log)
target_link_libraries(directorx_moli PRIVATE moli_engine ${android-log-lib})

# Gamma's direct libav* JNI implementation is staged separately. Until the
# pinned six-library runtime and configured headers exist for an ABI, media
# operations remain diagnostic-only and no FFmpeg-backed MOLI worker is registered.
add_library(directorx_media SHARED jni/native_media_bridge.cpp)
target_compile_features(directorx_media PRIVATE cxx_std_20)
target_compile_options(directorx_media PRIVATE -Wall -Wextra -Werror -fvisibility=hidden)
target_link_options(directorx_media PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")
target_include_directories(directorx_media PRIVATE "${CMAKE_CURRENT_LIST_DIR}/core")

set(DIRECTORX_FFMPEG_LIB_DIR "${CMAKE_CURRENT_LIST_DIR}/../jniLibs/${ANDROID_ABI}")
set(DIRECTORX_FFMPEG_INCLUDE_DIR "${CMAKE_CURRENT_LIST_DIR}/third_party/ffmpeg/${ANDROID_ABI}/include")
set(DIRECTORX_FFMPEG_COMPONENTS avutil swresample swscale avcodec avformat avfilter)
set(DIRECTORX_FFMPEG_RUNTIME_READY TRUE)
foreach(component IN LISTS DIRECTORX_FFMPEG_COMPONENTS)
    set(library_path "${DIRECTORX_FFMPEG_LIB_DIR}/lib${component}.so")
    if(EXISTS "${library_path}")
        add_library(directorx_ffmpeg_${component} SHARED IMPORTED GLOBAL)
        set_target_properties(directorx_ffmpeg_${component} PROPERTIES IMPORTED_LOCATION "${library_path}")
    else()
        set(DIRECTORX_FFMPEG_RUNTIME_READY FALSE)
    endif()
endforeach()

if(DIRECTORX_FFMPEG_RUNTIME_READY)
    if(NOT EXISTS "${DIRECTORX_FFMPEG_INCLUDE_DIR}/config.h")
        message(FATAL_ERROR "FFmpeg runtime libraries exist but configured headers are missing.")
    endif()
    foreach(header IN ITEMS
        libavformat/avformat.h libavcodec/avcodec.h libavutil/avutil.h
        libavfilter/avfilter.h libswresample/swresample.h libswscale/swscale.h)
        if(NOT EXISTS "${DIRECTORX_FFMPEG_INCLUDE_DIR}/${header}")
            message(FATAL_ERROR "Required FFmpeg public header missing: ${header}")
        endif()
    endforeach()
    target_include_directories(directorx_media PRIVATE "${DIRECTORX_FFMPEG_INCLUDE_DIR}")
    target_compile_definitions(directorx_media PRIVATE DIRECTORX_FFMPEG_AVAILABLE=1)
    target_link_libraries(directorx_media PRIVATE
        directorx_ffmpeg_avfilter directorx_ffmpeg_avformat directorx_ffmpeg_avcodec
        directorx_ffmpeg_swscale directorx_ffmpeg_swresample directorx_ffmpeg_avutil)

    # MOLI's Android LENS adapter uses the same pinned in-process FFmpeg C API.
    # It is only registered when all six runtime libraries and headers exist.
    target_include_directories(directorx_moli PRIVATE "${DIRECTORX_FFMPEG_INCLUDE_DIR}")
    target_compile_definitions(directorx_moli PRIVATE DIRECTORX_FFMPEG_AVAILABLE=1)
    target_link_libraries(directorx_moli PRIVATE
        directorx_ffmpeg_avformat directorx_ffmpeg_avcodec directorx_ffmpeg_avutil)
    message(STATUS "Director X standalone FFmpeg C runtime linked for ${ANDROID_ABI}; MOLI LENS worker enabled")
else()
    target_compile_definitions(directorx_media PRIVATE DIRECTORX_FFMPEG_AVAILABLE=0)
    target_compile_definitions(directorx_moli PRIVATE DIRECTORX_FFMPEG_AVAILABLE=0)
    message(STATUS "Director X standalone FFmpeg C runtime absent; diagnostic-only media bridge and no FFmpeg-backed MOLI workers for ${ANDROID_ABI}")
endif()
