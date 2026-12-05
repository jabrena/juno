/*
 * Copyright (c) 2026 Juan Antonio Breña Moral
 * SPDX-License-Identifier: Apache-2.0
 */

#define MLK_CONFIG_PARAMETER_SET 512
#include <Arduino.h>
#include <cstring>
#include <cstdlib>

#include "mlkem_native.h"

extern "C" void *juno_mlkem_alloc(size_t size) {
  const size_t alignedSize = (size + 15U) & ~static_cast<size_t>(15U);
  return malloc(alignedSize);
}

extern "C" void juno_mlkem_free(void *pointer, size_t size) {
  if (pointer == nullptr) return;
  std::memset(pointer, 0, size);
  free(pointer);
}

extern "C" int juno_mlkem_key_pair(int8_t *public_key, int8_t *private_key) {
  const int result = PQCP_MLKEM_NATIVE_MLKEM512_keypair(
      reinterpret_cast<uint8_t *>(public_key), reinterpret_cast<uint8_t *>(private_key));
  return result;
}

extern "C" int juno_mlkem_encapsulate(int8_t *ciphertext, int8_t *shared_secret, int8_t *public_key) {
  const int result = PQCP_MLKEM_NATIVE_MLKEM512_enc(
      reinterpret_cast<uint8_t *>(ciphertext), reinterpret_cast<uint8_t *>(shared_secret),
      reinterpret_cast<const uint8_t *>(public_key));
  return result;
}

extern "C" int juno_mlkem_decapsulate(int8_t *shared_secret, int8_t *ciphertext, int8_t *private_key) {
  noInterrupts();
  const int result = PQCP_MLKEM_NATIVE_MLKEM512_dec(
      reinterpret_cast<uint8_t *>(shared_secret), reinterpret_cast<const uint8_t *>(ciphertext),
      reinterpret_cast<const uint8_t *>(private_key));
  interrupts();
  return result;
}
