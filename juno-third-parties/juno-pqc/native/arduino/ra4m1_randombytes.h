/*
 * Copyright (c) 2026 Juan Antonio Breña Moral
 * SPDX-License-Identifier: Apache-2.0
 */

#ifndef JUNO_PQC_RA4M1_RANDOMBYTES_H
#define JUNO_PQC_RA4M1_RANDOMBYTES_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/** Fill out with random bytes from the RA4M1 SCE5 TRNG. */
int juno_ra4m1_randombytes(uint8_t *out, size_t outlen);

/** Provider callback used by mlkem-native and mldsa-native. */
int randombytes(uint8_t *out, size_t outlen);

#ifdef __cplusplus
}
#endif

#endif
