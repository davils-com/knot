#
# Copyright 2026 Davils
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#

include_guard(GLOBAL)

function(knot_harden target)
    set_target_properties(${target} PROPERTIES
        CXX_STANDARD 20
        CXX_STANDARD_REQUIRED ON
        CXX_EXTENSIONS OFF
        POSITION_INDEPENDENT_CODE ON
        CXX_VISIBILITY_PRESET hidden
        VISIBILITY_INLINES_HIDDEN ON
    )
    if(WIN32)
        knot_harden_msvc(${target})
        return()
    endif()
    knot_harden_apple(${target})
endfunction()

function(knot_harden_msvc target)
    if(NOT CMAKE_CXX_COMPILER_ID STREQUAL "MSVC")
        message(FATAL_ERROR "The native library of knot is built with MSVC on Windows, so that control flow guard and Spectre mitigation apply.")
    endif()
    set_target_properties(${target} PROPERTIES MSVC_RUNTIME_LIBRARY "MultiThreaded")
    target_compile_options(${target} PRIVATE /W4 /WX /permissive- /sdl /guard:cf /Qspectre /utf-8 /EHsc)
    target_compile_definitions(${target} PRIVATE UNICODE _UNICODE WIN32_LEAN_AND_MEAN NOMINMAX _WIN32_WINNT=0x0A00)
    get_target_property(type ${target} TYPE)
    if(type STREQUAL "SHARED_LIBRARY")
        target_link_options(${target} PRIVATE /DYNAMICBASE /HIGHENTROPYVA /NXCOMPAT /GUARD:CF)
    endif()
    if(CMAKE_CXX_COMPILER_ARCHITECTURE_ID STREQUAL "ARM64")
        target_compile_options(${target} PRIVATE /guard:signret)
    elseif(type STREQUAL "SHARED_LIBRARY")
        target_link_options(${target} PRIVATE /CETCOMPAT)
    endif()
    knot_clang_tidy(${target})
endfunction()

function(knot_harden_apple target)
    if(NOT CMAKE_CXX_COMPILER_ID MATCHES "Clang")
        message(FATAL_ERROR "The native library of knot is built with Clang on macOS.")
    endif()
    target_compile_options(${target} PRIVATE
        -Wall -Wextra -Wpedantic -Wconversion -Wsign-conversion -Wshadow -Wold-style-cast -Wcast-qual
        -Wformat=2 -Wimplicit-fallthrough -Werror
        -fstack-protector-strong -fno-strict-aliasing -fno-common
    )
    target_compile_definitions(${target} PRIVATE _FORTIFY_SOURCE=2 _LIBCPP_HARDENING_MODE=_LIBCPP_HARDENING_MODE_FAST)
    if(CMAKE_OSX_ARCHITECTURES MATCHES "arm64" OR CMAKE_SYSTEM_PROCESSOR MATCHES "arm64")
        target_compile_options(${target} PRIVATE -mbranch-protection=standard)
    endif()
    get_target_property(type ${target} TYPE)
    if(type STREQUAL "SHARED_LIBRARY")
        target_link_options(${target} PRIVATE -Wl,-dead_strip)
    endif()
endfunction()

function(knot_clang_tidy target)
    set(knot_llvm_architecture x64)
    if(CMAKE_HOST_SYSTEM_PROCESSOR MATCHES "^(ARM64|arm64|aarch64)$")
        set(knot_llvm_architecture ARM64)
    endif()
    find_program(KNOT_CLANG_TIDY clang-tidy
        HINTS "$ENV{VCINSTALLDIR}Tools/Llvm/${knot_llvm_architecture}/bin"
        REQUIRED
    )
    set_target_properties(${target} PROPERTIES CXX_CLANG_TIDY "${KNOT_CLANG_TIDY};--extra-arg=/EHsc")
endfunction()
