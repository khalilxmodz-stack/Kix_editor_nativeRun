cmake_minimum_required(VERSION 3.22.1)
project(kix_jni LANGUAGES CXX)

# Compile the exact compiler headers shipped in the pinned KIX v0.48 archive.
set(KIX_ARCHIVE "${CMAKE_CURRENT_LIST_DIR}/../../../../KIX_Compiler_v0.48.zip")
set(KIX_EXTRACT_DIR "${CMAKE_CURRENT_BINARY_DIR}/kix-source")
file(ARCHIVE_EXTRACT INPUT "${KIX_ARCHIVE}" DESTINATION "${KIX_EXTRACT_DIR}")
set(KIX_SOURCE_DIR "${KIX_EXTRACT_DIR}/KIX_Compiler_v0.48")

if(NOT EXISTS "${KIX_SOURCE_DIR}/kx_compiler_api.hpp")
    message(FATAL_ERROR "KIX v0.48 compiler API header was not extracted")
endif()

add_library(kix_jni SHARED kix_jni.cpp)
target_include_directories(kix_jni PRIVATE "${KIX_SOURCE_DIR}")
target_compile_features(kix_jni PRIVATE cxx_std_17)
target_compile_options(kix_jni PRIVATE -Wall -Wextra -Wpedantic -Wno-unused-parameter)

find_library(android-log log)
find_library(android-dl dl)
target_link_libraries(kix_jni PRIVATE ${android-log} ${android-dl})
