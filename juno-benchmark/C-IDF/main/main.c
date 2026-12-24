// C (ESP-IDF) reference for io.github.jabrena.juno.benchmark.LoopAndGpioBenchmark: the same workloads and output
// format, on bare ESP-IDF without the Arduino core. The volatile globals keep gcc from removing the loops, exactly as
// the volatile fields do in the Java version. LED_GPIO defaults to the Nano ESP32's built-in LED (D13, GPIO48);
// idf.py -DLED_GPIO=<n> selects another board's.
#include <inttypes.h>
#include <stdio.h>

#include "driver/gpio.h"
#include "esp_timer.h"
#include "freertos/FreeRTOS.h"
#include "freertos/task.h"

#define ITERATIONS 10000000
#define TOGGLE_PASSES 250000
#define TOGGLES_PER_PASS 4
#define TOGGLE_CYCLES (TOGGLE_PASSES * TOGGLES_PER_PASS)
#ifndef BENCHMARK_LED_GPIO
#define BENCHMARK_LED_GPIO 48
#endif
#define LED_GPIO ((gpio_num_t) BENCHMARK_LED_GPIO)

static volatile int32_t sink;
static volatile int32_t counter;

static void for_loop(void) {
    for (int32_t i = 0; i < ITERATIONS; i++) {
        sink = i;
    }
}

static void while_loop(void) {
    counter = 0;
    while (counter < ITERATIONS) {
        counter++;
    }
}

static void toggle(void) {
    for (int32_t pass = 0; pass < TOGGLE_PASSES; pass++) {
        gpio_set_level(LED_GPIO, 1);
        gpio_set_level(LED_GPIO, 0);
        gpio_set_level(LED_GPIO, 1);
        gpio_set_level(LED_GPIO, 0);
        gpio_set_level(LED_GPIO, 1);
        gpio_set_level(LED_GPIO, 0);
        gpio_set_level(LED_GPIO, 1);
        gpio_set_level(LED_GPIO, 0);
    }
}

static void report(const char *name, int32_t count, int64_t time, const char *unit) {
    printf("%s %" PRId32 " %" PRId64 "%s\n", name, count, time, unit);
}

void app_main(void) {
    gpio_reset_pin(LED_GPIO);
    gpio_set_direction(LED_GPIO, GPIO_MODE_OUTPUT);
    for (int round = 1;; round++) {
        vTaskDelay(pdMS_TO_TICKS(5000));
        printf("C loop and GPIO benchmark round %d\n", round);

        int64_t start = esp_timer_get_time();
        for_loop();
        report("for-loop", ITERATIONS, (esp_timer_get_time() - start) / 1000, "ms");

        start = esp_timer_get_time();
        while_loop();
        report("while-loop", ITERATIONS, (esp_timer_get_time() - start) / 1000, "ms");

        start = esp_timer_get_time();
        toggle();
        int64_t elapsed = esp_timer_get_time() - start;
        report("gpio-toggle", TOGGLE_CYCLES, elapsed, "us");
        printf("gpio-frequency %" PRId64 "Hz\n", (int64_t) TOGGLE_CYCLES * 1000000 / (elapsed > 0 ? elapsed : 1));
        fflush(stdout);
    }
}
