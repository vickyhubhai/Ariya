# The Automix analyser, built for the desktop.
#
# Deliberately the same sources the Android build compiles: `app/src/main/cpp`
# is platform-neutral C++17 with no dependency beyond the standard library,
# and its JNI bridge is plain JNI with nothing Android about it. Reusing both
# verbatim is what keeps the desktop's tempo, structure and key analysis
# identical to the source of truth rather than a second implementation that
# drifts.
#
# Android's JNI symbol names encode its package, so `jni/analysis_forward.cpp`
# forwards the desktop facade's symbols to that bridge.

cmake_minimum_required(VERSION 3.16)

if(POLICY CMP0091)
    cmake_policy(SET CMP0091 NEW)
endif()

project(bitchord_analysis LANGUAGES CXX)

set(CMAKE_MSVC_RUNTIME_LIBRARY "MultiThreaded$<$<CONFIG:Debug>:Debug>")

get_filename_component(REPO_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../.." ABSOLUTE)
set(ANALYZER_ROOT ${REPO_ROOT}/app/src/main/cpp)

foreach(suffix "" _DEBUG _RELEASE _RELWITHDEBINFO _MINSIZEREL)
    set(CMAKE_LIBRARY_OUTPUT_DIRECTORY${suffix} ${CMAKE_BINARY_DIR})
    set(CMAKE_RUNTIME_OUTPUT_DIRECTORY${suffix} ${CMAKE_BINARY_DIR})
endforeach()

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

add_library(bitchord_analysis SHARED
    ${ANALYZER_ROOT}/analyzer/audio_analysis.cpp
    ${ANALYZER_ROOT}/analyzer/tempo_analysis.cpp
    ${ANALYZER_ROOT}/analyzer/resampler.cpp
    ${ANALYZER_ROOT}/jni/analysis_jni.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/jni/analysis_forward.cpp
)

target_include_directories(bitchord_analysis PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${ANALYZER_ROOT}/analyzer
)

# JNI headers come from the JDK running the build rather than from find_package,
# which on a JDK with no JAVA_HOME set reports a stale system install.
if(DEFINED ENV{JAVA_HOME})
    target_include_directories(bitchord_analysis PRIVATE
        $ENV{JAVA_HOME}/include
        $ENV{JAVA_HOME}/include/linux
        $ENV{JAVA_HOME}/include/win32
        $ENV{JAVA_HOME}/include/darwin
    )
else()
    find_package(JNI REQUIRED)
    target_include_directories(bitchord_analysis PRIVATE ${JNI_INCLUDE_DIRS})
endif()

# Cross-building for Windows, the one case where the JDK running the build has
# no header for the platform being built: `jni.h` is shared, `jni_md.h` is not.
# Listed after the JDK's own paths so a real Windows JDK always wins.
if(CMAKE_SYSTEM_NAME STREQUAL "Windows" AND NOT CMAKE_HOST_WIN32)
    target_include_directories(bitchord_analysis PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/win32)
endif()

target_compile_options(bitchord_analysis PRIVATE -O2)

# `System.mapLibraryName` asks for `bitchord_analysis.dll` on Windows, with no
# prefix — but MinGW's CMake defaults to the Unix `lib` one, so a cross-built
# library came out as `libbitchord_analysis.dll` and the loader never found it.
# Set on the target rather than in the toolchain file, because `project()`
# reinitialises CMAKE_SHARED_LIBRARY_PREFIX per language and overwrites
# anything the toolchain set beforehand.
if(WIN32)
    set_target_properties(bitchord_analysis PROPERTIES PREFIX "")
endif()

# The app unpacks this DLL into its private runtime directory and loads it from
# there, where MinGW's own libstdc++/libgcc/winpthread DLLs are not. Linking them
# statically is what makes the library self-contained; leaving them dynamic makes
# it import libwinpthread-1.dll and fail to load on a machine without MinGW.
if(MINGW)
    target_link_options(bitchord_analysis PRIVATE -static -static-libgcc -static-libstdc++)
endif()

# The Windows media controls, which are WinRT. MSVC builds them with C++/WinRT;
# MinGW has no C++/WinRT, so it builds smtc_abi.cpp — the same exports written
# against the raw ABI headers — whenever its headers carry the Media namespace.
include(CheckIncludeFileCXX)
if(MINGW)
    check_include_file_cxx(systemmediatransportcontrolsinterop.h BITCHORD_HAVE_SMTC_INTEROP)
    # The same guard smtc_abi.cpp defines: MinGW's windows.foundation.h does not compile without it.
    set(CMAKE_REQUIRED_DEFINITIONS -D____FIReference_1_BYTE_INTERFACE_DEFINED__)
    check_include_file_cxx(windows.media.h BITCHORD_HAVE_WINRT_MEDIA)
    unset(CMAKE_REQUIRED_DEFINITIONS)
endif()
if(MINGW AND BITCHORD_HAVE_SMTC_INTEROP AND BITCHORD_HAVE_WINRT_MEDIA)
    add_library(bitchord_smtc SHARED ${CMAKE_CURRENT_SOURCE_DIR}/smtc/smtc_abi.cpp)
    set_target_properties(bitchord_smtc PROPERTIES PREFIX "")
    if(DEFINED ENV{JAVA_HOME})
        target_include_directories(bitchord_smtc PRIVATE $ENV{JAVA_HOME}/include $ENV{JAVA_HOME}/include/win32)
    else()
        find_package(JNI REQUIRED)
        target_include_directories(bitchord_smtc PRIVATE ${JNI_INCLUDE_DIRS})
    endif()
    if(NOT CMAKE_HOST_WIN32)
        target_include_directories(bitchord_smtc PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/win32)
    endif()
    target_compile_options(bitchord_smtc PRIVATE -O2)
    target_link_libraries(bitchord_smtc PRIVATE runtimeobject ole32 user32)
    # Loaded from the app's private runtime directory, where MinGW's own DLLs are not.
    target_link_options(bitchord_smtc PRIVATE -static -static-libgcc -static-libstdc++)
elseif(MSVC)
    add_library(bitchord_smtc SHARED ${CMAKE_CURRENT_SOURCE_DIR}/smtc/smtc_jni.cpp)
    # C++20 rather than the 17 the analyser uses: under 17, C++/WinRT reaches for
    # <experimental/coroutine>, and current MSVC refuses to compile that header
    # at all. C++20 gives it the standard <coroutine> instead.
    set_target_properties(bitchord_smtc PROPERTIES PREFIX "" CXX_STANDARD 20 CXX_STANDARD_REQUIRED ON)
    if(DEFINED ENV{JAVA_HOME})
        target_include_directories(bitchord_smtc PRIVATE $ENV{JAVA_HOME}/include $ENV{JAVA_HOME}/include/win32)
    else()
        find_package(JNI REQUIRED)
        target_include_directories(bitchord_smtc PRIVATE ${JNI_INCLUDE_DIRS})
    endif()
    # The WinRT umbrella import library.
    target_link_libraries(bitchord_smtc PRIVATE windowsapp gdi32)
endif()
