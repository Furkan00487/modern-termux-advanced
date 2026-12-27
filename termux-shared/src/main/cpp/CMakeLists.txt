cmake_minimum_required(VERSION 3.22)
project(local-socket LANGUAGES CXX)

find_library(log-lib log REQUIRED)

add_library(local-socket SHARED local-socket.cpp)
target_compile_options(local-socket PRIVATE -Wall -Wextra -Werror)
target_link_libraries(local-socket PRIVATE ${log-lib})
