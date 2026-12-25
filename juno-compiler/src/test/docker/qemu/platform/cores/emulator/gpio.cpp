// Digital pins. QEMU models no GPIO block on the MPS2 machines, so the pins are state kept here: an output reads back
// the level last written, and an unconnected input reads its pull-up or low. Analog pins and pulses read 0.
#include "Arduino.h"

static constexpr uint32_t PINS = 256;
static uint8_t modes[PINS];
static uint8_t levels[PINS];

extern "C" void pinMode(pin_size_t pin, PinMode mode) { modes[pin] = mode; }

extern "C" void digitalWrite(pin_size_t pin, PinStatus status) { levels[pin] = status == LOW ? LOW : HIGH; }

extern "C" PinStatus digitalRead(pin_size_t pin) {
  if (modes[pin] == OUTPUT) return static_cast<PinStatus>(levels[pin]);
  return modes[pin] == INPUT_PULLUP ? HIGH : LOW;
}

extern "C" int analogRead(pin_size_t) { return 0; }
extern "C" void analogWrite(pin_size_t, int) {}
extern "C" unsigned long pulseIn(pin_size_t, uint8_t, unsigned long) { return 0; }

void randomSeed(unsigned long) {}
long random(long bound) { return bound > 0 ? bound - 1 : 0; }
long random(long origin, long bound) { return bound > origin ? bound - 1 : origin; }
