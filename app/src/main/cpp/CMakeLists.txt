cmake_minimum_required(VERSION 3.22.1)
project(echocancel C)

# The echo canceller of the open-source WebRTC audio processing code (third_party/webrtc_aecm, unmodified, see its README.md) and the
# small JNI layer in front of it (echo_canceller_jni.c), as one library for the live microphone broadcast.
file(GLOB_RECURSE WEBRTC_SOURCES CONFIGURE_DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/third_party/webrtc_aecm/*.c)

add_library(echocancel SHARED echo_canceller_jni.c ${WEBRTC_SOURCES})

target_include_directories(echocancel PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/third_party/webrtc_aecm)
target_compile_definitions(echocancel PRIVATE WEBRTC_POSIX WEBRTC_LINUX WEBRTC_ANDROID)
# The vendored code is not ours to tidy: no warnings from it. Only the JNI functions are exported, and what nothing uses is dropped.
target_compile_options(echocancel PRIVATE -O2 -fvisibility=hidden -ffunction-sections -fdata-sections -w)
target_link_options(echocancel PRIVATE -Wl,--gc-sections -Wl,-z,max-page-size=16384)

# --- Offline speech recognition (Whisper) --------------------------------------------------------
# whisper.cpp (MIT) is fetched at CI time into ./whisper at a pinned commit (see .github/workflows,
# .gitignore). When it is present we build it CPU-only and link it into our own JNI layer
# (whisper_jni.cpp) as one library. When it is absent (e.g. a local build without the fetch) the
# app still builds without offline STT.
set(WHISPER_DIR ${CMAKE_CURRENT_SOURCE_DIR}/whisper)
if(EXISTS ${WHISPER_DIR}/CMakeLists.txt)
    enable_language(CXX)
    set(BUILD_SHARED_LIBS      OFF CACHE BOOL "" FORCE)
    set(WHISPER_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
    set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(WHISPER_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP            OFF CACHE BOOL "" FORCE)
    set(GGML_BUILD_TESTS       OFF CACHE BOOL "" FORCE)
    set(GGML_BUILD_EXAMPLES    OFF CACHE BOOL "" FORCE)
    # DiLink 2 uses an old ARMv8.0 CPU (no dotprod / fp16-arith / i8mm). Pin the baseline arch so
    # ggml never emits those instructions, which would crash (SIGILL) during inference on that chip.
    # SmartBYD runs fast on this chip, which proves it supports the accelerated int8 (dotprod) and
    # fp16 instructions, so enable them — our native crash handler reports a SIGILL if any model does
    # not. (Fall back to "armv8-a" if that ever happens.)
    # This DiLink 2 CPU does NOT support dotprod/fp16 (confirmed: SIGILL), so pin the plain baseline.
    set(GGML_NATIVE            OFF         CACHE BOOL   "" FORCE)
    set(GGML_CPU_ARM_ARCH      "armv8-a"   CACHE STRING "" FORCE)
    add_subdirectory(${WHISPER_DIR} ${CMAKE_CURRENT_BINARY_DIR}/whisper_build EXCLUDE_FROM_ALL)

    add_library(bydwhisper SHARED whisper_jni.cpp)
    target_include_directories(bydwhisper PRIVATE ${WHISPER_DIR}/include ${WHISPER_DIR}/ggml/include)
    target_link_libraries(bydwhisper whisper android log)
    target_compile_options(bydwhisper PRIVATE -O3 -fvisibility=hidden)
    target_link_options(bydwhisper PRIVATE -Wl,-z,max-page-size=16384)
endif()
