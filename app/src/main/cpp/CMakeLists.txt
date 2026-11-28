cmake_minimum_required(VERSION 3.22.1)
project(meowsub_whisper LANGUAGES C CXX)

set(WHISPER_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/whisper.cpp)

# ggml without optimisation is far too slow to be usable, so debug builds of the app
# still compile the native code optimised.
if (CMAKE_BUILD_TYPE STREQUAL "Debug")
    add_compile_options(-O3)
endif ()

# whisper.cpp as a static library: CPU only, no OpenMP (ggml's own thread pool instead,
# so libomp need not be shipped), tuned for ARMv8.2 with dot-product and FP16 arithmetic
# (every arm64 phone that runs Android 16 has both).
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(WHISPER_ALL_WARNINGS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16" CACHE STRING "" FORCE)

# Hexagon NPU (Snapdragon) backend. ggml's own CMake for it needs the Linux-only Hexagon SDK, so
# scripts/build-hexagon.sh produces what needs the SDK (headers, the qaic-generated FastRPC stub
# and the DSP-side library) into app/hexagon/ and the host side is compiled here. Without that
# folder the app is built CPU-only.
set(HEXAGON_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../hexagon)
set(MEOWSUB_HEXAGON OFF)
if (EXISTS ${HEXAGON_DIR}/src/htp_iface_stub.c)
    set(MEOWSUB_HEXAGON ON)
    # Fixes whisper.cpp needs to run correctly on the NPU (see the patch), applied to the
    # submodule's working tree unless already there.
    find_package(Git REQUIRED)
    set(WHISPER_PATCH ${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/patches/whisper.cpp-hexagon.patch)
    execute_process(COMMAND ${GIT_EXECUTABLE} apply --check --reverse ${WHISPER_PATCH}
            WORKING_DIRECTORY ${WHISPER_DIR} RESULT_VARIABLE PATCH_PRESENT OUTPUT_QUIET ERROR_QUIET)
    if (NOT PATCH_PRESENT EQUAL 0)
        execute_process(COMMAND ${GIT_EXECUTABLE} apply ${WHISPER_PATCH}
                WORKING_DIRECTORY ${WHISPER_DIR} RESULT_VARIABLE PATCH_RESULT)
        if (NOT PATCH_RESULT EQUAL 0)
            message(FATAL_ERROR "MeowSub: could not apply ${WHISPER_PATCH} to whisper.cpp (update the patch for this submodule version)")
        endif ()
        message(STATUS "MeowSub: applied whisper.cpp-hexagon.patch")
    endif ()
else ()
    message(WARNING "MeowSub: app/hexagon/ not found, building CPU-only (run scripts/build-hexagon.sh)")
endif ()

add_subdirectory(${WHISPER_DIR} whisper EXCLUDE_FROM_ALL)

if (MEOWSUB_HEXAGON)
    set(GGML_SRC ${WHISPER_DIR}/ggml/src)
    add_library(ggml-hexagon STATIC
            ${GGML_SRC}/ggml-hexagon/ggml-hexagon.cpp
            ${GGML_SRC}/ggml-hexagon/htp-drv.cpp
            ${HEXAGON_DIR}/src/htp_iface_stub.c)
    target_include_directories(ggml-hexagon PRIVATE
            ${WHISPER_DIR}/ggml/include
            ${GGML_SRC}
            ${GGML_SRC}/ggml-hexagon/htp
            ${HEXAGON_DIR}/include)
    target_compile_definitions(ggml-hexagon PRIVATE _GNU_SOURCE _XOPEN_SOURCE=600)
    target_compile_features(ggml-hexagon PRIVATE cxx_std_17)
    target_link_libraries(ggml-hexagon PRIVATE ggml-base dl log)
    # What ggml_add_backend() does for a backend it builds itself: register it, link it in.
    target_compile_definitions(ggml PUBLIC GGML_USE_HEXAGON)
    target_link_libraries(ggml PUBLIC ggml-hexagon)
    message(STATUS "MeowSub: Hexagon NPU backend enabled")
endif ()

add_library(meowsub_whisper SHARED whisper_jni.cpp)
target_link_libraries(meowsub_whisper PRIVATE whisper android log)
target_link_options(meowsub_whisper PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
