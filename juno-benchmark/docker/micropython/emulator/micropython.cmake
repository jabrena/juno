# A user C module that adds nothing to Python: it links emulator.c into the CoreP4X firmware.
add_library(usermod_emulator INTERFACE)
target_sources(usermod_emulator INTERFACE ${CMAKE_CURRENT_LIST_DIR}/emulator.c)
target_link_libraries(usermod_emulator INTERFACE "-Wl,--wrap=adc_hal_self_calibration")
target_link_libraries(usermod INTERFACE usermod_emulator)
