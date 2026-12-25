cmake_minimum_required(VERSION 3.22.1)
project(directorx_gamma_native LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(MOLI_ROOT "${CMAKE_CURRENT_LIST_DIR}/moli")
set(MOLI_INCLUDE "${MOLI_ROOT}/include")
set(MOLI_JSON_INCLUDE "${CMAKE_CURRENT_LIST_DIR}/third_party/nlohmann-json/include")

# Android-safe MOLI orchestration core only. POSIX process workers and
# command-backed adapters are intentionally excluded from the APK.
add_library(moli_engine STATIC
    moli/src/engine.cpp
    moli/src/memory_manager.cpp
)
set_target_properties(moli_engine PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(moli_engine PUBLIC
    "${MOLI_INCLUDE}"
    "${MOLI_JSON_INCLUDE}"
)
target_compile_features(moli_engine PUBLIC cxx_std_20)
target_compile_options(moli_engine PRIVATE -Wall -Wextra -fexceptions -frtti)

add_library(directorx_moli SHARED
    jni/moli_bridge.cpp
)
target_include_directories(directorx_moli PRIVATE "${MOLI_INCLUDE}" "${MOLI_JSON_INCLUDE}")
target_compile_features(directorx_moli PRIVATE cxx_std_20)
target_compile_options(directorx_moli PRIVATE -Wall -Wextra -fexceptions -frtti -fvisibility=hidden)
target_link_options(directorx_moli PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,-z,common-page-size=16384")

find_library(android-log-lib log)
target_link_libraries(directorx_moli PRIVATE moli_engine ${android-log-lib})
