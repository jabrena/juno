# C (ESP-IDF) reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark. Build for the Nano ESP32's chip:
#   idf.py set-target esp32s3 && idf.py build
# or for the ESP32-CAM: idf.py -DLED_GPIO=33 set-target esp32 && idf.py -DLED_GPIO=33 build
cmake_minimum_required(VERSION 3.16)
include($ENV{IDF_PATH}/tools/cmake/project.cmake)
project(loop_and_gpio_benchmark)
