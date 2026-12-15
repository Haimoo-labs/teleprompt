cmake_minimum_required(VERSION 3.22.1)
project(kameraprompti C CXX)

set(CMAKE_CXX_STANDARD 17)

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
# Ristiinkäännös ei valitse näitä itse. Ilman niitä tunnistus on moninkertaisesti hitaampi.
set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16" CACHE STRING "" FORCE)

add_subdirectory($ENV{WHISPER_SOURCE_DIR} whisper)

add_library(prompti SHARED speech.cpp)
target_link_libraries(prompti PRIVATE whisper android)

add_library(vosk SHARED IMPORTED)
set_target_properties(vosk PROPERTIES IMPORTED_LOCATION "${CMAKE_CURRENT_SOURCE_DIR}/../../../vendor/${ANDROID_ABI}/libvosk.so")
add_library(stream SHARED stream.cpp)
target_link_libraries(stream PRIVATE vosk)
