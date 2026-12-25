// The Arduino core of QEMU's MPS2 machines. The API types, Print, Stream and String are ArduinoCore-API's own sources,
// as in the real boards' cores; clock.cpp, gpio.cpp and serial.cpp implement the hardware behind them.
#pragma once

#include "api/ArduinoAPI.h"

#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

extern "C" {
extern uint32_t SystemCoreClock;
}

#if defined(__cplusplus)
using namespace arduino;

// UART0 of the machine, which QEMU connects to its standard output.
class EmulatedSerial : public Stream {
public:
  void begin(unsigned long baud);
  void end() {}
  int available() override { return 0; }
  int read() override { return -1; }
  int peek() override { return -1; }
  size_t write(uint8_t value) override;
  using Print::write;
  void flush() override;
  explicit operator bool() const { return true; }
};
extern EmulatedSerial Serial;

// Ends the emulation: status 0 makes QEMU exit with 0, any other status with 1.
[[noreturn]] void juno_emulator_exit(int status);

// Only juno_panic() calls noInterrupts(). A board then stops for good; the emulator reports the panic and exits.
[[noreturn]] inline void noInterrupts() {
  Serial.print("[juno-panic]\n");
  juno_emulator_exit(3);
}

#if defined(ARDUINO_RASPBERRY_PI_PICO_2W)
// The Pico SDK's system clock, which the Pico 2 W's thread port programs SysTick from.
enum clock_handle_t { clk_sys };
inline uint32_t clock_get_hz(clock_handle_t) { return SystemCoreClock; }
#endif
#endif

#include "pins_arduino.h"
