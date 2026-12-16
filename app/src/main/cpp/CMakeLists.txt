cmake_minimum_required(VERSION 3.22)
project(thonycom_nativo)

set(OPUS_BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(OPUS_BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(OPUS_BUILD_SHARED_LIBRARY OFF CACHE BOOL "" FORCE)
set(OPUS_INSTALL_PKG_CONFIG_MODULE OFF CACHE BOOL "" FORCE)
set(OPUS_INSTALL_CMAKE_CONFIG_MODULE OFF CACHE BOOL "" FORCE)

add_subdirectory(third_party/opus)

add_library(audio_nativo SHARED codec_opus.cpp)

target_include_directories(audio_nativo PRIVATE third_party/opus/include)

target_link_libraries(audio_nativo PRIVATE opus log)

# Android 15+ exige que los segmentos LOAD queden alineados a 16 KB, no a los 4 KB de siempre.
target_link_options(audio_nativo PRIVATE "-Wl,-z,max-page-size=16384")
