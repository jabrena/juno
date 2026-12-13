// A caller-supplied trust store must contain at least one complete PEM certificate. The TLS libraries perform the
// cryptographic parsing later; this inexpensive boundary check prevents an empty or truncated buffer from replacing a
// working trust store and makes the native setter's boolean result meaningful.
static bool juno_https_pem_certificate_chain(const uint8_t* pem, int32_t length) {
  static const char beginMarker[] = "-----BEGIN CERTIFICATE-----";
  static const char endMarker[] = "-----END CERTIFICATE-----";
  const int32_t beginLength = static_cast<int32_t>(sizeof(beginMarker) - 1);
  const int32_t endLength = static_cast<int32_t>(sizeof(endMarker) - 1);
  if (pem == nullptr || length <= 0) return false;
  int32_t position = 0;
  int32_t certificates = 0;
  while (position < length) {
    int32_t begin = -1;
    for (int32_t candidate = position; candidate + beginLength <= length; candidate++) {
      bool matches = true;
      for (int32_t index = 0; index < beginLength; index++) {
        if (pem[candidate + index] != static_cast<uint8_t>(beginMarker[index])) {
          matches = false;
          break;
        }
      }
      if (matches) {
        begin = candidate;
        break;
      }
    }
    if (begin < 0) break;
    int32_t end = -1;
    int32_t content = begin + beginLength;
    for (int32_t candidate = content; candidate + endLength <= length; candidate++) {
      bool matches = true;
      for (int32_t index = 0; index < endLength; index++) {
        if (pem[candidate + index] != static_cast<uint8_t>(endMarker[index])) {
          matches = false;
          break;
        }
      }
      if (matches) {
        end = candidate;
        break;
      }
    }
    if (end < 0 || end == content) return false;
    certificates++;
    position = end + endLength;
  }
  return certificates > 0;
}
