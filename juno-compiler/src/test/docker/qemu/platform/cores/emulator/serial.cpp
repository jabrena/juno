// Serial on the machine's CMSDK UART0.
#include "Arduino.h"

struct CmsdkUart {
  volatile uint32_t data;
  volatile uint32_t state;
  volatile uint32_t control;
  volatile uint32_t interrupt;
  volatile uint32_t divider;
};
static constexpr uint32_t TX_FULL = 1u;
static constexpr uint32_t TX_ENABLE = 1u;
static CmsdkUart& uart = *reinterpret_cast<CmsdkUart*>(JUNO_UART_BASE);

EmulatedSerial Serial;

void EmulatedSerial::begin(unsigned long baud) {
  // The UART's smallest divider is 16.
  uint32_t divider = baud == 0u ? 16u : F_CPU / baud;
  uart.divider = divider < 16u ? 16u : divider;
  uart.control = TX_ENABLE;
}

size_t EmulatedSerial::write(uint8_t value) {
  while ((uart.state & TX_FULL) != 0u) {}
  uart.data = value;
  return 1;
}

void EmulatedSerial::flush() {
  while ((uart.state & TX_FULL) != 0u) {}
}
