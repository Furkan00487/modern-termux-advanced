cmake_minimum_required(VERSION 3.22)
project(termux-app LANGUAGES C ASM)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(BOOTSTRAP_ZIP "${CMAKE_CURRENT_SOURCE_DIR}/bootstrap-aarch64.zip")
elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
    set(BOOTSTRAP_ZIP "${CMAKE_CURRENT_SOURCE_DIR}/bootstrap-arm.zip")
elseif(ANDROID_ABI STREQUAL "x86_64")
    set(BOOTSTRAP_ZIP "${CMAKE_CURRENT_SOURCE_DIR}/bootstrap-x86_64.zip")
elseif(ANDROID_ABI STREQUAL "x86")
    set(BOOTSTRAP_ZIP "${CMAKE_CURRENT_SOURCE_DIR}/bootstrap-i686.zip")
else()
    message(FATAL_ERROR "Unsupported ANDROID_ABI: ${ANDROID_ABI}")
endif()

set_source_files_properties(termux-bootstrap-zip.S PROPERTIES
    OBJECT_DEPENDS "${BOOTSTRAP_ZIP}"
)

add_library(termux-bootstrap SHARED
    termux-bootstrap-zip.S
    termux-bootstrap.c
)
target_include_directories(termux-bootstrap PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_options(termux-bootstrap PRIVATE
    $<$<COMPILE_LANGUAGE:C>:-std=c11 -Wall -Wextra -Werror -Os -fno-stack-protector>
)
target_link_options(termux-bootstrap PRIVATE -Wl,--gc-sections)

add_executable(modern-termux-api
    termux-api.c
    termux-api-broadcast.c
)
target_compile_options(modern-termux-api PRIVATE
    -std=c11 -Wall -Wextra -Werror -Os -fno-stack-protector
)
target_link_options(modern-termux-api PRIVATE -Wl,--gc-sections)
if(CMAKE_LIBRARY_OUTPUT_DIRECTORY)
    set_target_properties(modern-termux-api PROPERTIES
        RUNTIME_OUTPUT_DIRECTORY "${CMAKE_LIBRARY_OUTPUT_DIRECTORY}"
    )
endif()
