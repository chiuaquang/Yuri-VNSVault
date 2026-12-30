cmake_minimum_required(VERSION 3.22)
if(POLICY CMP0135)
    cmake_policy(SET CMP0135 NEW)
endif()
project(wolf_core LANGUAGES C CXX)

option(WOLF_PREVIEW "Build the SDL3 desktop preview" ON)
option(WOLF_PROBE "Build the JSON inspector" ON)
option(WOLF_TESTS "Build the native VM test harness" OFF)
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

wolf_source(lz4 "https://codeload.github.com/lz4/lz4/zip/refs/tags/v1.10.0"
    3224B4C80F351F194984526EF396F6079BD6332DD9825C72AC0D7A37B3CDC565)
add_library(wolf_lz4 STATIC "${lz4_SOURCE_DIR}/lib/lz4.c")
target_include_directories(wolf_lz4 PUBLIC "${lz4_SOURCE_DIR}/lib")
set(CMAKE_CXX_EXTENSIONS OFF)
if(MSVC)
    add_compile_options(/utf-8 /W4 /permissive-)
else()
    add_compile_options(-Wall -Wextra -Wpedantic)
endif()

add_library(wolf_core STATIC native/archive.cpp native/encoding.cpp native/map.cpp native/title.cpp native/world.cpp
                             native/script.cpp native/save.cpp native/effects.cpp native/map_scene.cpp native/font.cpp)
target_compile_features(wolf_core PUBLIC cxx_std_20)
target_include_directories(wolf_core PUBLIC native)
target_link_libraries(wolf_core PRIVATE wolf_lz4)

if(WOLF_TESTS)
    add_executable(wolf-vm-test tests/script_test.cpp)
    target_link_libraries(wolf-vm-test PRIVATE wolf_core)
    if(MSVC)
        target_link_options(wolf-vm-test PRIVATE /STACK:8388608)
    endif()
endif()

if(WOLF_PROBE)
    wolf_source(json "https://codeload.github.com/nlohmann/json/zip/refs/tags/v3.12.0"
        34660B5E9A407195D55E8DA705ED26CC6D175CE5A6B1FB957E701FB4D5B04022)
endif()

if(WOLF_PROBE)
    add_executable(wolf-probe native/probe.cpp)
    target_include_directories(wolf-probe SYSTEM PRIVATE "${json_SOURCE_DIR}/single_include")
    target_link_libraries(wolf-probe PRIVATE wolf_core)
endif()

if(WOLF_PREVIEW)
    if(MSVC AND WIN32)
        wolf_source(sdl "https://github.com/libsdl-org/SDL/releases/download/release-3.4.2/SDL3-devel-3.4.2-VC.zip"
            FD4C60400634DF13A86B69432B22B32F23BCCD6A2F4C6A34B42B471C65EB4FD2)
        wolf_source(ttf "https://github.com/libsdl-org/SDL_ttf/releases/download/release-3.2.2/SDL3_ttf-devel-3.2.2-VC.zip"
            67805C5BABFC49CA0C56882DC9B8CABBCDD1E6F9EDDE10DDAC91DDB38F3AFB8C)
        list(PREPEND CMAKE_PREFIX_PATH "${sdl_SOURCE_DIR}" "${ttf_SOURCE_DIR}")
    endif()
    find_package(SDL3 3.4 CONFIG REQUIRED)
    find_package(SDL3_ttf 3.2 CONFIG REQUIRED)
    wolf_source(stb "https://codeload.github.com/nothings/stb/zip/21866938dc8288aec83f31bb02e655a0d3847cd7"
        29989D2654989C2212BBECFE689C36F54A77B383D02FDF647C90EA6C1EBCA396)
    add_library(wolf_vorbis STATIC "${stb_SOURCE_DIR}/stb_vorbis.c")
    target_include_directories(wolf_vorbis SYSTEM PUBLIC "${stb_SOURCE_DIR}")
    target_compile_definitions(wolf_vorbis PUBLIC STB_VORBIS_NO_STDIO STB_VORBIS_NO_PUSHDATA_API)
    if(MSVC)
        target_compile_options(wolf_vorbis PRIVATE /W0)
    endif()
    add_executable(wolf-preview native/preview.cpp native/scene.cpp native/audio.cpp)
    wolf_source(dr_libs "https://codeload.github.com/mackron/dr_libs/zip/dfbebc36e7a17a0f9511798c1bd77d96f0e74413"
        010EEE8A070038870E9B18CC0B7ED07B1845AD6B6A3FAF92CDEFD7A6FF9C3570)
    target_include_directories(wolf-preview SYSTEM PRIVATE "${dr_libs_SOURCE_DIR}")
    target_link_libraries(wolf-preview PRIVATE wolf_core wolf_vorbis SDL3::SDL3 SDL3_ttf::SDL3_ttf)
    if(WIN32)
        add_custom_command(TARGET wolf-preview POST_BUILD COMMAND ${CMAKE_COMMAND} -E
            copy_if_different $<TARGET_RUNTIME_DLLS:wolf-preview>
            $<TARGET_FILE_DIR:wolf-preview> COMMAND_EXPAND_LISTS)
    endif()
endif()
