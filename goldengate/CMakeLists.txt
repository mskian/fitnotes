# Builds Fitbit Golden Gate native libraries (libgg.so and libxp.so) from third_party/golden-gate.
cmake_minimum_required(VERSION 3.18)
project(fitnotes_goldengate C CXX)

get_filename_component(GG_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../third_party/golden-gate ABSOLUTE)

set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -w")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -std=gnu++11 -w")

set(GG_APPS_ENABLE_EXAMPLES OFF CACHE BOOL "" FORCE)
set(GG_TESTS_ENABLE OFF CACHE BOOL "" FORCE)

set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,-z,max-page-size=16384")

include(${GG_ROOT}/xp/config/profiles/android/android.cmake)
add_subdirectory(${GG_ROOT}/xp ${CMAKE_BINARY_DIR}/gg)

add_library(xp SHARED "")
set(gg_DIR ${GG_ROOT})
set(libs_to_link gg android log)
include(${GG_ROOT}/platform/android/goldengate/GoldenGateBindings/src/main/cpp/CMakeLists.txt)
target_include_directories(xp PRIVATE ${GG_ROOT} ${GG_ROOT}/external/smo/c/lib/inc ${CMAKE_BINARY_DIR})
