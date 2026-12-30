// What the shim of an UNO Q program without threads names of Zephyr's kernel.
#pragma once

#include "../Arduino.h"

inline int32_t k_msleep(int32_t ms) {
  delay(static_cast<unsigned long>(ms));
  return 0;
}
