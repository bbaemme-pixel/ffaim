cmake_minimum_required(VERSION 3.22)
project(memtool C)
add_library(memtool SHARED memtool.c)
set_target_properties(memtool PROPERTIES OUTPUT_NAME "memtool" PREFIX "lib" SUFFIX ".so")
