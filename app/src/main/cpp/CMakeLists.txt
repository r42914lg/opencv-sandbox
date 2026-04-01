cmake_minimum_required(VERSION 3.22.1)
project("facer")

set(NCNN_DIR "${CMAKE_SOURCE_DIR}/ncnn/${ANDROID_ABI}")

set(OpenCV_DIR "$ENV{HOME}/Library/opencv-android-sdk/sdk/native/jni")
find_package(OpenCV REQUIRED)

add_library(ncnn STATIC IMPORTED)
set_target_properties(ncnn PROPERTIES
    IMPORTED_LOCATION "${NCNN_DIR}/lib/libncnn.a"
)

# ── llama / llava (unchanged) ─────────────────────────────────────────────────
include(FetchContent)
set(LLAMA_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER   OFF CACHE BOOL "" FORCE)

FetchContent_Declare(llama
    GIT_REPOSITORY https://github.com/ggerganov/llama.cpp
    GIT_TAG        b4972
)
FetchContent_MakeAvailable(llama)

add_library(llava STATIC
    ${llama_SOURCE_DIR}/examples/llava/llava.cpp
    ${llama_SOURCE_DIR}/examples/llava/clip.cpp
)
target_include_directories(llava PUBLIC
    ${llama_SOURCE_DIR}/include
    ${llama_SOURCE_DIR}/ggml/include
    ${llama_SOURCE_DIR}/examples/llava
)
target_link_libraries(llava PRIVATE llama ggml)

# ── facer ─────────────────────────────────────────────────────────────────────
add_library(facer SHARED
    face-detector.cpp      # unchanged
    ncnn-analyzer.cpp      # replaces moondream-analyzer.cpp
)

target_include_directories(facer PRIVATE
    "${NCNN_DIR}/include/ncnn"
    ${OpenCV_INCLUDE_DIRS}
    ${llama_SOURCE_DIR}/include
    ${llama_SOURCE_DIR}/ggml/include
    ${llama_SOURCE_DIR}/examples/llava
)

target_compile_options(facer PRIVATE -fopenmp)

target_link_libraries(facer
    android
    log
    ncnn
    -fopenmp
    -static-openmp
    ${OpenCV_LIBS}
    llama
    llava
    ggml
    jnigraphics
    z
)