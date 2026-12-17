cmake_minimum_required(VERSION 3.22.1)

project("chlinuxpty" LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Automatically collect ALL C and C++ source files inside app/src/main/cpp/
# Any new .c / .cpp / .cc / .cxx file added here will be compiled automatically.
file(GLOB_RECURSE CHLINUX_NATIVE_SOURCES CONFIGURE_DEPENDS
    "${CMAKE_CURRENT_SOURCE_DIR}/*.c"
    "${CMAKE_CURRENT_SOURCE_DIR}/*.cpp"
    "${CMAKE_CURRENT_SOURCE_DIR}/*.cc"
    "${CMAKE_CURRENT_SOURCE_DIR}/*.cxx"
)

add_library(chlinuxpty SHARED ${CHLINUX_NATIVE_SOURCES})

target_include_directories(chlinuxpty PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
)

target_compile_options(chlinuxpty PRIVATE
    -O2
    -Wall
    -Wextra
)

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(chlinuxpty
    ${log-lib}
    ${android-lib}
)
