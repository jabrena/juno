// The ESP32-P4's ECDSA unit wipes a hash the other core has under way: the core's driver locks the ECC and MPI units
// for a verification, but not the SHA unit. The SHA driver then reads a digest of zeros and aborts, so two TLS
// handshakes at a time restart the board. The core links these four functions through --wrap; defining them here
// leaves its own versions out, and verification runs in Mbed TLS, which still multiplies on the ECC unit.
#include <mbedtls/ecdsa.h>

extern "C" int __real_mbedtls_ecdsa_verify_restartable(mbedtls_ecp_group* group, const unsigned char* hash,
    size_t hashLength, const mbedtls_ecp_point* key, const mbedtls_mpi* r, const mbedtls_mpi* s,
    mbedtls_ecdsa_restart_ctx* restart);
extern "C" int __real_mbedtls_ecdsa_read_signature_restartable(mbedtls_ecdsa_context* context,
    const unsigned char* hash, size_t hashLength, const unsigned char* signature, size_t signatureLength,
    mbedtls_ecdsa_restart_ctx* restart);

extern "C" int __wrap_mbedtls_ecdsa_verify_restartable(mbedtls_ecp_group* group, const unsigned char* hash,
    size_t hashLength, const mbedtls_ecp_point* key, const mbedtls_mpi* r, const mbedtls_mpi* s,
    mbedtls_ecdsa_restart_ctx* restart) {
  return __real_mbedtls_ecdsa_verify_restartable(group, hash, hashLength, key, r, s, restart);
}

extern "C" int __wrap_mbedtls_ecdsa_verify(mbedtls_ecp_group* group, const unsigned char* hash, size_t hashLength,
    const mbedtls_ecp_point* key, const mbedtls_mpi* r, const mbedtls_mpi* s) {
  return __real_mbedtls_ecdsa_verify_restartable(group, hash, hashLength, key, r, s, nullptr);
}

extern "C" int __wrap_mbedtls_ecdsa_read_signature_restartable(mbedtls_ecdsa_context* context,
    const unsigned char* hash, size_t hashLength, const unsigned char* signature, size_t signatureLength,
    mbedtls_ecdsa_restart_ctx* restart) {
  return __real_mbedtls_ecdsa_read_signature_restartable(context, hash, hashLength, signature, signatureLength,
      restart);
}

extern "C" int __wrap_mbedtls_ecdsa_read_signature(mbedtls_ecdsa_context* context, const unsigned char* hash,
    size_t hashLength, const unsigned char* signature, size_t signatureLength) {
  return __real_mbedtls_ecdsa_read_signature_restartable(context, hash, hashLength, signature, signatureLength,
      nullptr);
}
