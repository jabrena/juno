static const char* juno_runtime_trusted_ca = nullptr;

// A null certificate restores Linux's root certificates.
extern "C" int32_t juno_http_set_trusted_certificate(const uint8_t* certificate, int32_t length) {
  if (certificate == nullptr) {
    juno_runtime_trusted_ca = nullptr;
    juno_tls_set_error(JUNO_TLS_OK);
    return 1;
  }
  if (!juno_https_pem_certificate_chain(certificate, length)) {
    juno_tls_set_error(JUNO_TLS_ERROR_INVALID_TRUST);
    return 0;
  }
  juno_runtime_trusted_ca = reinterpret_cast<const char*>(certificate);
  juno_tls_set_error(JUNO_TLS_OK);
  return 1;
}
extern "C" int32_t juno_http_set_spki_pins(const uint8_t*, int32_t, const uint8_t*, int32_t) {
  return 0;
}
