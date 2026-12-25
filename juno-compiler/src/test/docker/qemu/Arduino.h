// Stand-in for the Arduino core, just enough for the generated runtime shim of Serial-only programs.
// Serial goes to QEMU's semihosting console; noInterrupts() is reached only by juno_panic(), so it reports
// the panic and stops the machine with a failing status.
#pragma once

#include <math.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

extern "C" void juno_harness_write(const char* text);
extern "C" [[noreturn]] void juno_harness_exit(int code);
extern "C" void yield(void);

// The pin types of ArduinoCore-API, which the Mbed core's pinMode takes.
typedef uint8_t pin_size_t;
enum PinStatus { LOW = 0, HIGH = 1 };
enum PinMode { INPUT = 0, OUTPUT = 1, INPUT_PULLUP = 2 };

// The Pico SDK's system clock, which the Pico 2 W's thread port programs SysTick from.
extern "C" uint32_t SystemCoreClock;
enum clock_handle_t { clk_sys };
inline uint32_t clock_get_hz(clock_handle_t) { return SystemCoreClock; }

[[noreturn]] inline void noInterrupts() {
  juno_harness_write("[juno-panic]\n");
  juno_harness_exit(3);
}
inline void pinMode(int32_t, int32_t) {}
inline void digitalWrite(int32_t, int32_t) {}
inline int32_t digitalRead(int32_t) { return LOW; }
inline unsigned long pulseIn(uint8_t, uint8_t, unsigned long) { return 0; }
inline int32_t analogRead(int32_t) { return 0; }
inline void analogWrite(int32_t, int32_t) {}
// A virtual clock: delay() advances by its requested duration, and the Serial service hook below advances on
// yield() so tight loop backedges model hardware time progressing without introducing a host-time dependency.
inline unsigned long juno_harness_clock = 0;
inline void delay(unsigned long ms) {
  juno_harness_clock += ms;
}
inline void delayMicroseconds(unsigned int) {}
inline unsigned long millis() { return juno_harness_clock; }
inline unsigned long micros() { return 0; }
inline void randomSeed(unsigned long) {}
inline long random(long bound) { return bound > 0 ? bound - 1 : 0; }
inline long random(long origin, long bound) { return bound > origin ? bound - 1 : origin; }

struct HarnessSerial {
  void begin(unsigned long) {}
  int available() { return 0; }
  int read() { return -1; }
  // One raw byte, as Print::write does: print(char) sends a character's UTF-8 bytes through it.
  size_t write(uint8_t value) {
    const char text[2] = {static_cast<char>(value), '\0'};
    juno_harness_write(text);
    return 1;
  }
  void print(const char* text) { juno_harness_write(text); }
  void print(unsigned long long value) {
    char digits[24];
    char* end = digits + sizeof(digits) - 1;
    *end = '\0';
    do {
      *--end = static_cast<char>('0' + value % 10u);
      value /= 10u;
    } while (value != 0u);
    juno_harness_write(end);
  }
  void print(long long value) {
    if (value < 0) {
      juno_harness_write("-");
      print(0ull - static_cast<unsigned long long>(value));
    } else {
      print(static_cast<unsigned long long>(value));
    }
  }
  void print(int value) { print(static_cast<long long>(value)); }
  void print(long value) { print(static_cast<long long>(value)); }
  void print(unsigned value) { print(static_cast<unsigned long long>(value)); }
  void print(unsigned long value) { print(static_cast<unsigned long long>(value)); }
  // Arduino prints two decimals by default.
  void print(double value) {
    if (value < 0) {
      juno_harness_write("-");
      value = -value;
    }
    unsigned long long hundredths = static_cast<unsigned long long>(value * 100.0 + 0.5);
    print(hundredths / 100u);
    juno_harness_write(".");
    if (hundredths % 100u < 10u) juno_harness_write("0");
    print(hundredths % 100u);
  }
  void println() { juno_harness_write("\n"); }
  template <typename T> void println(T value) {
    print(value);
    println();
  }
  explicit operator bool() const {
    juno_harness_clock++;
    return true;
  }
};
inline HarnessSerial Serial;
