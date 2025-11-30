cmake_minimum_required(VERSION 3.22.1)

project("kissfft_jni")

# KissFFT source files
add_library(kissfft_jni SHARED
    kissfft/kiss_fft.c
    kissfft/kiss_fftr.c
    kissfft_jni.cpp
)

# Include directories
target_include_directories(kissfft_jni PRIVATE
    ${CMAKE_SOURCE_DIR}/kissfft
)

# Link libraries
find_library(log-lib log)

target_link_libraries(kissfft_jni
    ${log-lib}
)

# Compiler flags for optimization
target_compile_options(kissfft_jni PRIVATE
    -O3
    -ffast-math
    -DNDEBUG
)

# Linker flags for 16KB page size compatibility (Android 15+)
target_link_options(kissfft_jni PRIVATE
    -Wl,-z,max-page-size=16384
)
