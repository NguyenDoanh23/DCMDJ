cmake_minimum_required(VERSION 3.22.1)
project(dcmdj_engine VERSION 1.0.0 LANGUAGES CXX C)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# ── Oboe ──────────────────────────────────────────────────────────────────────
find_package(oboe REQUIRED CONFIG)

# ── Source files ──────────────────────────────────────────────────────────────
add_library(
    dcmdj_engine
    SHARED

    # JNI bridges
    jni/AudioEngineJNI.cpp
    jni/AnalysisJNI.cpp

    # Core engine
    engine/AudioEngine.cpp
    engine/DeckPlayer.cpp
    engine/Mixer.cpp

    # DSP
    dsp/PitchShifter.cpp
    dsp/BpmDetector.cpp
    dsp/FilterEffect.cpp
    dsp/FxChain.cpp
    dsp/PadFxProcessor.cpp
    dsp/ComboFxProcessor.cpp

    # Waveform analysis (3-band FFT)
    analysis/WaveformAnalyzer.cpp
    analysis/BeatGridAnalyzer.cpp
    analysis/KeyDetector.cpp

    # Audio decoder (dr_libs)
    codec/AudioDecoder.cpp

    # KissFFT (compiled as C)
    fft/kiss_fft.c
)

target_include_directories(dcmdj_engine PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/engine
    ${CMAKE_CURRENT_SOURCE_DIR}/dsp
    ${CMAKE_CURRENT_SOURCE_DIR}/analysis
    ${CMAKE_CURRENT_SOURCE_DIR}/codec
    ${CMAKE_CURRENT_SOURCE_DIR}/fft
    ${CMAKE_CURRENT_SOURCE_DIR}/jni
)

# ── Link libraries ────────────────────────────────────────────────────────────
target_link_libraries(dcmdj_engine
    oboe::oboe
    aaudio
    OpenSLES
    android
    log
    atomic
)

# ── Compiler flags ────────────────────────────────────────────────────────────
target_compile_options(dcmdj_engine PRIVATE
    -O2
    -ffast-math
    -DANDROID
    -Wall
    -Wno-unused-parameter
    -Wno-missing-field-initializers
)

# ARM NEON SIMD
if(ANDROID_ABI STREQUAL "arm64-v8a")
    target_compile_options(dcmdj_engine PRIVATE -march=armv8-a+simd)
endif()

# KissFFT needs C compilation
set_source_files_properties(fft/kiss_fft.c PROPERTIES LANGUAGE C)
