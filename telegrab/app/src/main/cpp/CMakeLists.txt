cmake_minimum_required(VERSION 3.22.1)
project(tdjsonbridge C)

# libtdjson.so is supplied by the user (see docs/TDLIB.md) and lives in
# src/main/jniLibs/<abi>/. It is imported here so the thin JNI shim below can
# link against it; Gradle packages it into the APK from jniLibs as usual.
set(TDJSON_PATH "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libtdjson.so")
if (NOT EXISTS "${TDJSON_PATH}")
    message(FATAL_ERROR
        "libtdjson.so not found for ABI ${ANDROID_ABI} at ${TDJSON_PATH}. "
        "See docs/TDLIB.md for how to obtain it.")
endif ()

add_library(tdjson SHARED IMPORTED)
set_target_properties(tdjson PROPERTIES IMPORTED_LOCATION "${TDJSON_PATH}")

add_library(tdjsonbridge SHARED tdjson_bridge.c)
target_link_libraries(tdjsonbridge tdjson log)
