// ESP-IDF calibrates the ADC while the firmware starts and waits for an event QEMU never raises. The emulated build skips
// the calibration, as the Arduino sketches do (juno-compiler/src/test/docker/xtensa/emulator_adc.cpp).
#include <stdbool.h>
#include <stdint.h>

uint32_t __wrap_adc_hal_self_calibration(int adc_n, int atten, bool internal_gnd) {
    (void)adc_n;
    (void)atten;
    (void)internal_gnd;
    return 0;
}
