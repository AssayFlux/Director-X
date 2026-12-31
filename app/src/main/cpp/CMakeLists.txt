cmake_minimum_required(VERSION 3.22.1)
project(directorx_native LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Android and host targets compile the portable orchestration core from engine/core
# and the shared memory subsystem from MADAM/native. Host-only POSIX runners remain in engine/host.
set(ENGINE_CORE_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../../../engine/core")
set(ENGINE_INCLUDE "${ENGINE_CORE_ROOT}/include")
set(MADAM_NATIVE_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../../../MADAM/native")
set(MADAM_INCLUDE "${MADAM_NATIVE_ROOT}/include")
set(MOLI_JSON_INCLUDE "${CMAKE_CURRENT_LIST_DIR}/../../../../third_party/Core/Serialization/nlohmann-json/single_include")
if(NOT EXISTS "${MOLI_JSON_INCLUDE}/nlohmann/json.hpp")
    message(FATAL_ERROR "MOLI vendored nlohmann-json header is missing: ${MOLI_JSON_INCLUDE}")
endif()

# Android-safe MOLI core. POSIX command runners and command-backed worker
# adapters are deliberately excluded; Android workers must use in-process
# APIs (JNI/NDK, SAF descriptors, and platform services), never shell tools.
add_library(moli_engine STATIC
    "${ENGINE_CORE_ROOT}/src/engine.cpp"
    "${MADAM_NATIVE_ROOT}/src/memory_manager.cpp"
)
set_target_properties(moli_engine PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(moli_engine PUBLIC "${ENGINE_INCLUDE}" "${MADAM_INCLUDE}" "${MOLI_JSON_INCLUDE}")
target_compile_features(moli_engine PUBLIC cxx_std_20)
target_compile_options(moli_engine PRIVATE -Wall -Wextra -Werror -fexceptions -frtti)

# Offline Granite 3.3 2B inference. CPU-only llama.cpp; no tools, network or subprocesses.
set(DIRECTORX_LLAMA_ROOT "${CMAKE_CURRENT_LIST_DIR}/../../../../third_party/AI/Inference/llama.cpp")
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL OFF CACHE BOOL "" FORCE)
set(LLAMA_SUBPROCESS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL OFF CACHE BOOL "" FORCE)
set(GGML_CPU_ALL_VARIANTS OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
add_subdirectory("${DIRECTORX_LLAMA_ROOT}" "${CMAKE_BINARY_DIR}/llama.cpp" EXCLUDE_FROM_ALL)

add_library(directorx_moli SHARED jni/moli_bridge.cpp jni/granite_bridge.cpp)
target_include_directories(directorx_moli PRIVATE "${ENGINE_INCLUDE}" "${MADAM_INCLUDE}" "${MOLI_JSON_INCLUDE}")
target_include_directories(directorx_moli PRIVATE "${DIRECTORX_LLAMA_ROOT}/include")
target_compile_features(directorx_moli PRIVATE cxx_std_20)
target_compile_options(directorx_moli PRIVATE -Wall -Wextra -Werror -fexceptions -frtti -fvisibility=hidden)
target_link_options(directorx_moli PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")
find_library(android-log-lib log)
target_link_libraries(directorx_moli PRIVATE moli_engine llama ${android-log-lib})

# Gamma's direct libav* JNI implementation is staged separately. Until the
# complete nine-library runtime (six FFmpeg + three subtitle dependencies) and
# configured headers exist for an ABI, media operations remain diagnostic-only.
add_library(directorx_media SHARED jni/native_media_bridge.cpp)
target_compile_features(directorx_media PRIVATE cxx_std_20)
target_compile_options(directorx_media PRIVATE -Wall -Wextra -Werror -fvisibility=hidden)
target_link_options(directorx_media PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")
# native_media_bridge uses __android_log_print for native pipeline diagnostics.
# Link Android's log library on the media target itself (not only directorx_moli).
target_link_libraries(directorx_media PRIVATE ${android-log-lib})
target_include_directories(directorx_media PRIVATE "${CMAKE_CURRENT_LIST_DIR}/core")

set(DIRECTORX_FFMPEG_LIB_DIR "${CMAKE_CURRENT_LIST_DIR}/../jniLibs/${ANDROID_ABI}")
set(DIRECTORX_FFMPEG_INCLUDE_DIR "${CMAKE_CURRENT_LIST_DIR}/third_party/ffmpeg/${ANDROID_ABI}/include")
set(DIRECTORX_FFMPEG_COMPONENTS avutil swresample swscale avcodec avformat avfilter)
set(DIRECTORX_SUBTITLE_COMPONENTS ass freetype fribidi)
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
foreach(component IN LISTS DIRECTORX_SUBTITLE_COMPONENTS)
    set(library_path "${DIRECTORX_FFMPEG_LIB_DIR}/lib${component}.so")
    if(EXISTS "${library_path}")
        add_library(directorx_subtitle_${component} SHARED IMPORTED GLOBAL)
        set_target_properties(directorx_subtitle_${component} PROPERTIES IMPORTED_LOCATION "${library_path}")
    else()
        set(DIRECTORX_FFMPEG_RUNTIME_READY FALSE)
    endif()
endforeach()

# A committed manifest is a declaration that this ABI package is complete.
# Never silently fall back to diagnostic-only mode when the manifest says the
# subtitle renderer is enabled but Git omitted one or more shared objects.
set(DIRECTORX_FFMPEG_MANIFEST "${DIRECTORX_FFMPEG_LIB_DIR}/directorx-ffmpeg-build-manifest.json")
if(EXISTS "${DIRECTORX_FFMPEG_MANIFEST}")
    file(READ "${DIRECTORX_FFMPEG_MANIFEST}" DIRECTORX_PACKAGE_MANIFEST_JSON)
    string(JSON DIRECTORX_PACKAGE_SUBTITLE_ENABLED ERROR_VARIABLE DIRECTORX_PACKAGE_MANIFEST_ERROR
        GET "${DIRECTORX_PACKAGE_MANIFEST_JSON}" subtitleRenderer enabled)
    if(NOT DIRECTORX_PACKAGE_MANIFEST_ERROR AND DIRECTORX_PACKAGE_SUBTITLE_ENABLED)
        foreach(component IN LISTS DIRECTORX_FFMPEG_COMPONENTS DIRECTORX_SUBTITLE_COMPONENTS)
            set(library_path "${DIRECTORX_FFMPEG_LIB_DIR}/lib${component}.so")
            if(NOT EXISTS "${library_path}")
                message(FATAL_ERROR
                    "FFmpeg manifest declares a complete subtitle-capable runtime, but ${library_path} is missing. Re-run the four-ABI promotion pipeline.")
            endif()
        endforeach()
    endif()
endif()

if(DIRECTORX_FFMPEG_RUNTIME_READY)
    # A set of six .so files is not sufficient provenance. Require the manifest
    # emitted by scripts/build_ffmpeg_android.sh and verify its ABI, pinned source
    # tree, LGPL-only profile, and every promoted library hash before linking.
    set(DIRECTORX_FFMPEG_MANIFEST "${DIRECTORX_FFMPEG_LIB_DIR}/directorx-ffmpeg-build-manifest.json")
    if(NOT EXISTS "${DIRECTORX_FFMPEG_MANIFEST}")
        message(FATAL_ERROR "FFmpeg runtime libraries exist without a verified Director X build manifest.")
    endif()
    file(READ "${DIRECTORX_FFMPEG_MANIFEST}" DIRECTORX_FFMPEG_MANIFEST_JSON)
    string(JSON DIRECTORX_FFMPEG_MANIFEST_ABI ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" abi)
    if(DIRECTORX_FFMPEG_MANIFEST_ERROR OR NOT "${DIRECTORX_FFMPEG_MANIFEST_ABI}" STREQUAL "${ANDROID_ABI}")
        message(FATAL_ERROR "FFmpeg build manifest ABI does not match Android ABI ${ANDROID_ABI}.")
    endif()
    string(JSON DIRECTORX_FFMPEG_MANIFEST_RELEASE ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" ffmpegRelease)
    file(READ "${CMAKE_CURRENT_LIST_DIR}/../../../../third_party/Media/Codecs/FFmpeg/RELEASE"
        DIRECTORX_FFMPEG_SOURCE_RELEASE)
    string(STRIP "${DIRECTORX_FFMPEG_SOURCE_RELEASE}" DIRECTORX_FFMPEG_SOURCE_RELEASE)
    if(DIRECTORX_FFMPEG_MANIFEST_ERROR OR
       NOT "${DIRECTORX_FFMPEG_MANIFEST_RELEASE}" STREQUAL "${DIRECTORX_FFMPEG_SOURCE_RELEASE}")
        message(FATAL_ERROR "FFmpeg build manifest does not match the vendored FFmpeg release.")
    endif()
    string(JSON DIRECTORX_FFMPEG_LICENSE_PROFILE ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" licenseProfile)
    string(JSON DIRECTORX_FFMPEG_AUTODETECT ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" autodetect)
    string(JSON DIRECTORX_FFMPEG_NETWORK ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" network)
    if(DIRECTORX_FFMPEG_MANIFEST_ERROR OR
       NOT "${DIRECTORX_FFMPEG_LICENSE_PROFILE}" STREQUAL "LGPL-only; GPL/version3/nonfree disabled; libass ISC; FreeType FTL; FriBidi LGPL-2.1+; HarfBuzz MIT/ISC" OR
       NOT "${DIRECTORX_FFMPEG_AUTODETECT}" STREQUAL "OFF" OR
       NOT "${DIRECTORX_FFMPEG_NETWORK}" STREQUAL "OFF")
        message(FATAL_ERROR "FFmpeg manifest violates Director X's LGPL-only, no-autodetect, offline build policy.")
    endif()
    execute_process(
        COMMAND git -C "${CMAKE_CURRENT_LIST_DIR}/../../../../" rev-parse "HEAD:third_party/Media/Codecs/FFmpeg"
        RESULT_VARIABLE DIRECTORX_FFMPEG_GIT_RESULT
        OUTPUT_VARIABLE DIRECTORX_FFMPEG_EXPECTED_SOURCE_SHA
        OUTPUT_STRIP_TRAILING_WHITESPACE
        ERROR_QUIET
    )
    if(NOT DIRECTORX_FFMPEG_GIT_RESULT EQUAL 0)
        message(FATAL_ERROR "Unable to verify the pinned FFmpeg source tree from Git.")
    endif()
    string(JSON DIRECTORX_FFMPEG_MANIFEST_SOURCE_SHA ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" sourceTreeSha)
    if(DIRECTORX_FFMPEG_MANIFEST_ERROR OR
       NOT "${DIRECTORX_FFMPEG_MANIFEST_SOURCE_SHA}" STREQUAL "${DIRECTORX_FFMPEG_EXPECTED_SOURCE_SHA}")
        message(FATAL_ERROR "FFmpeg libraries were not built from the current pinned source tree.")
    endif()
    string(JSON DIRECTORX_FFMPEG_MANIFEST_NDK ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" ndkVersion)
    # CMAKE_ANDROID_NDK_VERSION is not populated by every AGP/CMake generator
    # combination. Prefer it when available, otherwise read the active NDK's
    # own source.properties instead of failing a valid pinned toolchain.
    set(DIRECTORX_ACTIVE_NDK_VERSION "${CMAKE_ANDROID_NDK_VERSION}")
    set(DIRECTORX_ACTIVE_NDK_ROOT "${CMAKE_ANDROID_NDK}")
    if(NOT DIRECTORX_ACTIVE_NDK_ROOT AND DEFINED ANDROID_NDK)
        set(DIRECTORX_ACTIVE_NDK_ROOT "${ANDROID_NDK}")
    endif()
    if(NOT DIRECTORX_ACTIVE_NDK_VERSION AND
       EXISTS "${DIRECTORX_ACTIVE_NDK_ROOT}/source.properties")
        file(STRINGS "${DIRECTORX_ACTIVE_NDK_ROOT}/source.properties"
            DIRECTORX_NDK_REVISION_LINE REGEX "^Pkg.Revision[ \\t]*=")
        string(REGEX REPLACE "^Pkg.Revision[ \\t]*=[ \\t]*" ""
            DIRECTORX_ACTIVE_NDK_VERSION "${DIRECTORX_NDK_REVISION_LINE}")
    endif()
    if(DIRECTORX_FFMPEG_MANIFEST_ERROR OR NOT DIRECTORX_ACTIVE_NDK_VERSION OR
       NOT "${DIRECTORX_FFMPEG_MANIFEST_NDK}" STREQUAL "${DIRECTORX_ACTIVE_NDK_VERSION}")
        message(FATAL_ERROR
            "FFmpeg NDK mismatch: package=${DIRECTORX_FFMPEG_MANIFEST_NDK}; active=${DIRECTORX_ACTIVE_NDK_VERSION}; root=${DIRECTORX_ACTIVE_NDK_ROOT}.")
    endif()
    string(JSON DIRECTORX_FFMPEG_MANIFEST_API ERROR_VARIABLE DIRECTORX_FFMPEG_MANIFEST_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" androidApi)

    # Android's NDK toolchain can expose CMAKE_SYSTEM_VERSION as "1" even
    # when AGP has selected a higher Android platform. Prefer the NDK's
    # resolved platform level, then parse ANDROID_PLATFORM, and only use
    # CMAKE_SYSTEM_VERSION when it is a meaningful Android API number.
    set(DIRECTORX_RESOLVED_APP_NATIVE_API "")
    if(DEFINED DIRECTORX_APP_NATIVE_API AND
       "${DIRECTORX_APP_NATIVE_API}" MATCHES "^[0-9]+$" AND
       DIRECTORX_APP_NATIVE_API GREATER 1)
        set(DIRECTORX_RESOLVED_APP_NATIVE_API "${DIRECTORX_APP_NATIVE_API}")
    elseif(DEFINED ANDROID_PLATFORM_LEVEL AND
       "${ANDROID_PLATFORM_LEVEL}" MATCHES "^[0-9]+$" AND
       ANDROID_PLATFORM_LEVEL GREATER 1)
        set(DIRECTORX_RESOLVED_APP_NATIVE_API "${ANDROID_PLATFORM_LEVEL}")
    elseif(DEFINED ANDROID_PLATFORM AND
           "${ANDROID_PLATFORM}" MATCHES "^android-([0-9]+)$")
        set(DIRECTORX_RESOLVED_APP_NATIVE_API "${CMAKE_MATCH_1}")
    elseif(CMAKE_SYSTEM_VERSION MATCHES "^[0-9]+$" AND
           CMAKE_SYSTEM_VERSION GREATER 1)
        set(DIRECTORX_RESOLVED_APP_NATIVE_API "${CMAKE_SYSTEM_VERSION}")
    endif()

    if(DIRECTORX_FFMPEG_MANIFEST_ERROR OR
       NOT DIRECTORX_FFMPEG_MANIFEST_API MATCHES "^[0-9]+$" OR
       NOT DIRECTORX_RESOLVED_APP_NATIVE_API MATCHES "^[0-9]+$" OR
       DIRECTORX_FFMPEG_MANIFEST_API GREATER DIRECTORX_RESOLVED_APP_NATIVE_API)
        message(FATAL_ERROR
            "FFmpeg API level ${DIRECTORX_FFMPEG_MANIFEST_API} must be numeric and no higher than the resolved app native API '${DIRECTORX_RESOLVED_APP_NATIVE_API}' (ANDROID_PLATFORM_LEVEL='${ANDROID_PLATFORM_LEVEL}', ANDROID_PLATFORM='${ANDROID_PLATFORM}', CMAKE_SYSTEM_VERSION='${CMAKE_SYSTEM_VERSION}').")
    endif()
    message(STATUS
        "Verified FFmpeg ABI ${ANDROID_ABI}: NDK ${DIRECTORX_ACTIVE_NDK_VERSION}, built API ${DIRECTORX_FFMPEG_MANIFEST_API}, app API ${DIRECTORX_RESOLVED_APP_NATIVE_API}.")
    string(JSON DIRECTORX_FFMPEG_SCHEMA ERROR_VARIABLE DIRECTORX_FFMPEG_SCHEMA_ERROR
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" schemaVersion)
    if(DIRECTORX_FFMPEG_SCHEMA_ERROR OR NOT DIRECTORX_FFMPEG_SCHEMA EQUAL 3)
        message(FATAL_ERROR "FFmpeg manifest schema must be version 3 with verified FFmpeg and subtitle renderer SONAMEs.")
    endif()
    string(JSON DIRECTORX_SUBTITLE_RENDERER_ENABLED ERROR_VARIABLE subtitle_renderer_error
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" subtitleRenderer enabled)
    string(JSON DIRECTORX_SUBTITLE_RENDERER_NAME ERROR_VARIABLE subtitle_renderer_error
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" subtitleRenderer renderer)
    string(JSON DIRECTORX_SUBTITLE_RENDERER_LINKAGE ERROR_VARIABLE subtitle_renderer_error
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" subtitleRenderer linkage)
    string(JSON DIRECTORX_HARFBUZZ_ENABLED ERROR_VARIABLE harfbuzz_enabled_error
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" subtitleRenderer harfbuzz)
    string(JSON DIRECTORX_HARFBUZZ_VERSION ERROR_VARIABLE harfbuzz_version_error
        GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" subtitleRenderer harfbuzzVersion)
    if(subtitle_renderer_error OR harfbuzz_enabled_error OR harfbuzz_version_error OR
       NOT DIRECTORX_SUBTITLE_RENDERER_ENABLED OR NOT DIRECTORX_HARFBUZZ_ENABLED OR
       NOT "${DIRECTORX_HARFBUZZ_VERSION}" STREQUAL "10.2.0" OR
       NOT "${DIRECTORX_SUBTITLE_RENDERER_NAME}" STREQUAL "libass" OR
       NOT "${DIRECTORX_SUBTITLE_RENDERER_LINKAGE}" STREQUAL "shared")
        message(FATAL_ERROR "FFmpeg package does not declare a dynamically linked libass subtitle renderer.")
    endif()
    foreach(component IN LISTS DIRECTORX_FFMPEG_COMPONENTS DIRECTORX_SUBTITLE_COMPONENTS)
        set(library_path "${DIRECTORX_FFMPEG_LIB_DIR}/lib${component}.so")
        string(JSON expected_hash ERROR_VARIABLE hash_error
            GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" librariesSha256 "${component}")
        string(JSON expected_soname ERROR_VARIABLE soname_error
            GET "${DIRECTORX_FFMPEG_MANIFEST_JSON}" librariesSoname "${component}")
        if(hash_error OR soname_error OR NOT "${expected_soname}" MATCHES "^lib${component}\\.so(\\.[0-9]+)?$")
            message(FATAL_ERROR "FFmpeg manifest is missing a valid hash or loader SONAME for ${component}.")
        endif()
        file(SHA256 "${library_path}" actual_hash)
        if(NOT "${actual_hash}" STREQUAL "${expected_hash}")
            message(FATAL_ERROR "FFmpeg library hash mismatch for ${component}; refusing to link unverified binaries.")
        endif()
        set(soname_path "${DIRECTORX_FFMPEG_LIB_DIR}/${expected_soname}")
        if(NOT EXISTS "${soname_path}")
            message(FATAL_ERROR "FFmpeg loader SONAME file is missing: ${expected_soname}")
        endif()
        file(SHA256 "${soname_path}" soname_hash)
        if(NOT "${soname_hash}" STREQUAL "${expected_hash}")
            message(FATAL_ERROR "FFmpeg loader SONAME hash mismatch for ${expected_soname}.")
        endif()
    endforeach()
    if(NOT EXISTS "${DIRECTORX_FFMPEG_INCLUDE_DIR}/config.h")
        message(FATAL_ERROR "FFmpeg runtime libraries exist but configured headers are missing.")
    endif()
    file(READ "${DIRECTORX_FFMPEG_INCLUDE_DIR}/config_components.h" DIRECTORX_FFMPEG_COMPONENT_CONFIG)
    file(READ "${DIRECTORX_FFMPEG_INCLUDE_DIR}/config.h" DIRECTORX_FFMPEG_CONFIG)
    if(NOT DIRECTORX_FFMPEG_COMPONENT_CONFIG MATCHES "#define CONFIG_SUBTITLES_FILTER 1" OR
       NOT DIRECTORX_FFMPEG_COMPONENT_CONFIG MATCHES "#define CONFIG_ASS_FILTER 1" OR
       NOT DIRECTORX_FFMPEG_CONFIG MATCHES "#define CONFIG_LIBASS 1")
        message(FATAL_ERROR "FFmpeg subtitle filters are not enabled in the promoted native configuration.")
    endif()
    set(DIRECTORX_FFMPEG_COMPONENT_CONFIG "${DIRECTORX_FFMPEG_INCLUDE_DIR}/config_components.h")
    set(DIRECTORX_FFMPEG_CONFIG "${DIRECTORX_FFMPEG_INCLUDE_DIR}/config.h")
    if(NOT EXISTS "${DIRECTORX_FFMPEG_COMPONENT_CONFIG}" OR NOT EXISTS "${DIRECTORX_FFMPEG_CONFIG}")
        message(FATAL_ERROR "FFmpeg configured component headers are missing.")
    endif()
    file(READ "${DIRECTORX_FFMPEG_COMPONENT_CONFIG}" DIRECTORX_FFMPEG_COMPONENTS_CONFIG)
    file(READ "${DIRECTORX_FFMPEG_CONFIG}" DIRECTORX_FFMPEG_CONFIG_TEXT)
    if(NOT DIRECTORX_FFMPEG_COMPONENTS_CONFIG MATCHES "#define CONFIG_SUBTITLES_FILTER 1" OR
       NOT DIRECTORX_FFMPEG_CONFIG_TEXT MATCHES "#define CONFIG_LIBASS 1")
        message(FATAL_ERROR "FFmpeg runtime was not built with the libass subtitles filter.")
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
        directorx_ffmpeg_swscale directorx_ffmpeg_swresample directorx_ffmpeg_avutil
        directorx_subtitle_ass directorx_subtitle_freetype directorx_subtitle_fribidi)

    # MOLI's Android LENS, ORBIT and FORGE adapters use the same pinned in-process FFmpeg C API.
    # They are only registered when all six runtime libraries and headers exist.
    target_include_directories(directorx_moli PRIVATE "${DIRECTORX_FFMPEG_INCLUDE_DIR}")
    target_compile_definitions(directorx_moli PRIVATE DIRECTORX_FFMPEG_AVAILABLE=1)
    target_link_libraries(directorx_moli PRIVATE
        directorx_ffmpeg_avformat directorx_ffmpeg_avcodec directorx_ffmpeg_avutil)
    message(STATUS "Director X standalone FFmpeg C runtime linked for ${ANDROID_ABI}; MOLI LENS/ORBIT/FORGE workers enabled")
else()
    target_compile_definitions(directorx_media PRIVATE DIRECTORX_FFMPEG_AVAILABLE=0)
    target_compile_definitions(directorx_moli PRIVATE DIRECTORX_FFMPEG_AVAILABLE=0)
    message(STATUS "Director X standalone FFmpeg C runtime absent; diagnostic-only media bridge and no FFmpeg-backed MOLI workers for ${ANDROID_ABI}")
endif()
