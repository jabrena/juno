// What the UNO Q's shim names of the STM32U585 and its devicetree: the backup SRAM where it keeps the numbers of the
// sockets Linux holds for it. Only initVariant() uses them, which the emulated core never calls.
#pragma once

#include <stdint.h>

struct EmulatedRcc {
  volatile uint32_t AHB1ENR;
};
static EmulatedRcc juno_emulated_rcc;
static uint32_t juno_emulated_backup_sram[8];
#define RCC (&juno_emulated_rcc)
#define RCC_AHB1ENR_BKPSRAMEN 1u
#define DT_NODELABEL(label) label
#define DT_REG_ADDR(node) reinterpret_cast<uintptr_t>(juno_emulated_backup_sram)
#define DT_REG_SIZE(node) sizeof(juno_emulated_backup_sram)

// The serial port to the Linux side: the emulated machine has none, and nothing ever answers on Serial.
#define ARDUINO_ROUTER_SERIAL Serial
