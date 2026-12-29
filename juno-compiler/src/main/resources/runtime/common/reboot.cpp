
// ---- MCU.reboot ----
#if defined(__AVR__)
#include <avr/wdt.h>
#endif

// The last serial output gets 100 ms to leave the board, since a USB port disappears with the reset.
extern "C" void juno_reboot() {
  Serial.flush();
  delay(100);
  ${JUNO_REBOOT}
  for (;;) {
  }
}
