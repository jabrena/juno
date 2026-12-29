// Declarations-only stand-in for the UNO Q's chip header, its devicetree and the port of its router, so the generated
// shim can be syntax-checked offline.
#pragma once

#include <stddef.h>
#include <stdint.h>

struct JunoRcc {
  volatile uint32_t AHB1ENR;
};
inline JunoRcc junoRcc;
#define RCC (&junoRcc)
#define RCC_AHB1ENR_BKPSRAMEN 1u

inline uint32_t junoBackupSram[512];
#define DT_NODELABEL(label) label
#define DT_REG_ADDR(node) reinterpret_cast<uintptr_t>(junoBackupSram)
#define DT_REG_SIZE(node) sizeof(junoBackupSram)

struct JunoRouterSerial {
  void begin(unsigned long) {}
  int available() { return 0; }
  int read() { return -1; }
  void print(const char*) {}
  size_t write(const uint8_t*, size_t size) { return size; }
};
inline JunoRouterSerial junoRouterSerial;
#define ARDUINO_ROUTER_SERIAL junoRouterSerial
