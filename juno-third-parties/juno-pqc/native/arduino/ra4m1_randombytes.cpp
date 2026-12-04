/*
 * Copyright (c) 2026 Juan Antonio Breña Moral
 * SPDX-License-Identifier: Apache-2.0
 */

#include "ra4m1_randombytes.h"

#include <string.h>

/* These hooks are provided by the Arduino UNO R4 Renesas core. The core's
 * WMath.cpp uses the same SCE5 initialization and read functions for its TRNG
 * path. Keep this adapter isolated so a future FSP-backed integration can
 * replace the board hooks without changing the provider sources. */
extern "C" int HW_SCE_McuSpecificInit(void);
extern "C" int HW_SCE_RNG_Read(uint32_t *output);

int juno_ra4m1_randombytes(uint8_t *out, size_t outlen) {
  if (out == nullptr && outlen != 0U) {
    return -1;
  }

  static bool initialized = false;
  if (!initialized) {
    if (HW_SCE_McuSpecificInit() != 0) {
      return -1;
    }
    initialized = true;
  }

  while (outlen != 0U) {
    uint32_t words[4];
    if (HW_SCE_RNG_Read(words) != 0) {
      memset(words, 0, sizeof(words));
      return -1;
    }

    const size_t count = outlen < sizeof(words) ? outlen : sizeof(words);
    memcpy(out, words, count);
    memset(words, 0, sizeof(words));
    out += count;
    outlen -= count;
  }
  return 0;
}

int randombytes(uint8_t *out, size_t outlen) {
  return juno_ra4m1_randombytes(out, outlen);
}
