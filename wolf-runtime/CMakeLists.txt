cmake_minimum_required(VERSION 3.22)
if(POLICY CMP0135)
    cmake_policy(SET CMP0135 NEW)
endif()
project(wolf_runtime_android LANGUAGES C CXX)

set(WOLF_CORE_SOURCE_DIR "${CMAKE_CURRENT_LIST_DIR}/wolf-core" CACHE PATH
    "Path to a wolf-core checkout")
if(NOT EXISTS "${WOLF_CORE_SOURCE_DIR}/CMakeLists.txt")
    message(FATAL_ERROR
        "wolf-core was not found at '${WOLF_CORE_SOURCE_DIR}'. "
        "Run git submodule update --init --recursive or pass -DWOLF_CORE_SOURCE_DIR=<path>.")
endif()

set(WOLF_PREVIEW OFF CACHE BOOL "" FORCE)
set(WOLF_PROBE OFF CACHE BOOL "" FORCE)
set(WOLF_TESTS OFF CACHE BOOL "" FORCE)
add_subdirectory("${WOLF_CORE_SOURCE_DIR}" "${CMAKE_BINARY_DIR}/wolf-core")

include(FetchContent)

# Consume only the selected sources / prebuilt SDKs, without third-party build targets.
macro(wolf_source name url sha)
    set(location "${url}")
    if(EXISTS "${CMAKE_SOURCE_DIR}/build/downloads/${name}.zip")
        set(location "${CMAKE_SOURCE_DIR}/build/downloads/${name}.zip")
    elseif(EXISTS "${CMAKE_BINARY_DIR}/downloads/${name}.zip")
        set(location "${CMAKE_BINARY_DIR}/downloads/${name}.zip")
    endif()
    FetchContent_Declare(${name} URL "${location}" URL_HASH "SHA256=${sha}"
                         SOURCE_SUBDIR no-subproject)
    FetchContent_MakeAvailable(${name})
endmacro()

wolf_source(json "https://codeload.github.com/nlohmann/json/zip/refs/tags/v3.12.0"
    34660B5E9A407195D55E8DA705ED26CC6D175CE5A6B1FB957E701FB4D5B04022)

option(WOLF_PERF_LOG "Emit periodic native frame-stage timings to Android logcat" OFF)
add_library(wolf_android SHARED native/android.cpp)
target_compile_definitions(wolf_android PRIVATE "$<$<CONFIG:Debug>:WOLF_DEBUG>")
if(WOLF_PERF_LOG)
    target_compile_definitions(wolf_android PRIVATE WOLF_PERF_LOG)
endif()
# Only JNI entry points are part of the Android ABI. Hide static library
# exports so the linker can discard unused preview and sample quest code.
target_link_options(wolf_android PRIVATE "-Wl,--exclude-libs,ALL")
target_include_directories(wolf_android SYSTEM PRIVATE "${json_SOURCE_DIR}/single_include")
target_link_libraries(wolf_android PRIVATE wolf_core android jnigraphics log)
