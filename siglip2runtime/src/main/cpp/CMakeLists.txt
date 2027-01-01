cmake_minimum_required(VERSION 3.22.1)
project(siglip2_tensor_bridge LANGUAGES CXX)

add_library(siglip2_tensor_bridge SHARED siglip2_tensor_bridge.cpp)
target_include_directories(siglip2_tensor_bridge PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/include)
target_compile_features(siglip2_tensor_bridge PRIVATE cxx_std_17)
# NDK r27 needs explicit 16 KB ELF segment alignment for Android 15+ devices.
target_link_options(siglip2_tensor_bridge PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,common-page-size=16384"
)

find_library(log-lib log)
target_link_libraries(siglip2_tensor_bridge PRIVATE ${log-lib} dl)
