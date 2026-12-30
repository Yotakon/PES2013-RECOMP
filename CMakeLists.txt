# pes2013 - ReXGlue Recompiled Project
#
# The SDK package provides rexglue_project and the rexglue_setup_* functions.

cmake_minimum_required(VERSION 3.25)
project(pes2013 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

if (REXSDK_DIR)
  add_subdirectory("${REXSDK_DIR}" rexglue-sdk)
else ()
  find_package(rexglue 0.16.0 REQUIRED CONFIG)
endif ()
rexglue_project(pes2013 OUTPUT_DIR generated/default)

# Host sources. src/main.cpp stays on the executable.
set(PES2013_HOST_SOURCES src/pes2013_hooks.cpp)

# OBJECT and never STATIC, an archive drops the REX_EXPORT symbols.
add_library(pes2013_common OBJECT ${PES2013_HOST_SOURCES})
rexglue_setup_host_library(pes2013_common)

if (ANDROID)
  add_library(pes2013 SHARED src/main.cpp)
elseif (WIN32)
  add_executable(pes2013 WIN32 src/main.cpp)
else ()
  add_executable(pes2013 src/main.cpp)
endif ()

rexglue_setup_target(pes2013)
target_link_libraries(pes2013 PRIVATE pes2013_common)

if (ANDROID)
  # Our manifest adds the all-files permission so the game can read /storage/emulated/0/PES2013.
  set(_rexglue_android_manifest "${CMAKE_CURRENT_SOURCE_DIR}/android/AndroidManifest.xml.in")
  rexglue_add_android_apk(
    pes2013_android
    TARGET pes2013
    PACKAGE com.yotakon.pes2013
    LABEL "PES 2013 Recomp"
  )
endif ()
