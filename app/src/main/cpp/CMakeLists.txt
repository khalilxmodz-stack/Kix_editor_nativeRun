cmake_minimum_required(VERSION 3.22.1)
project(kix_jni LANGUAGES CXX)

# Compile against the exact KIX Compiler v0.50.3 sources bundled with the app.
set(KIX_ARCHIVE "${CMAKE_CURRENT_LIST_DIR}/../../../../KIX_Compiler_v0.50.3.zip")
set(KIX_EXTRACT_DIR "${CMAKE_CURRENT_BINARY_DIR}/kix-source")
file(ARCHIVE_EXTRACT INPUT "${KIX_ARCHIVE}" DESTINATION "${KIX_EXTRACT_DIR}")

file(GLOB_RECURSE KIX_API_HEADERS "${KIX_EXTRACT_DIR}/kx_compiler_api.hpp")
if(NOT KIX_API_HEADERS)
    message(FATAL_ERROR "KIX v0.50.3 compiler API header was not extracted")
endif()
list(GET KIX_API_HEADERS 0 KIX_API_HEADER)
get_filename_component(KIX_SOURCE_DIR "${KIX_API_HEADER}" DIRECTORY)

add_library(kix_jni SHARED kix_jni.cpp)
target_include_directories(kix_jni PRIVATE "${KIX_SOURCE_DIR}")
target_compile_features(kix_jni PRIVATE cxx_std_17)
target_compile_options(kix_jni PRIVATE -Wall -Wextra -Wpedantic -Wno-unused-parameter)

find_library(android-log log)
find_library(android-dl dl)
target_link_libraries(kix_jni PRIVATE ${android-log} ${android-dl})
