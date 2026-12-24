idf_component_register(SRCS "main.c" PRIV_REQUIRES esp_driver_gpio esp_timer)
# The board's LED GPIO: idf.py -DLED_GPIO=<n> (the Docker runner passes the emulated board's), else main.c's default.
if(DEFINED LED_GPIO)
    target_compile_definitions(${COMPONENT_LIB} PRIVATE BENCHMARK_LED_GPIO=${LED_GPIO})
endif()
