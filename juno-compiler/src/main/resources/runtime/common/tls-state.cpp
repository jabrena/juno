// Stable native error categories shared by every Juno TLS client.
static constexpr int32_t JUNO_TLS_OK = 0;
static constexpr int32_t JUNO_TLS_ERROR_UNTRUSTED_ROOT = -20;
static constexpr int32_t JUNO_TLS_ERROR_HOSTNAME_MISMATCH = -21;
static constexpr int32_t JUNO_TLS_ERROR_CERTIFICATE_EXPIRED = -22;
static constexpr int32_t JUNO_TLS_ERROR_CERTIFICATE_NOT_YET_VALID = -23;
static constexpr int32_t JUNO_TLS_ERROR_INVALID_TIME = -24;
static constexpr int32_t JUNO_TLS_ERROR_HANDSHAKE = -25;
static constexpr int32_t JUNO_TLS_ERROR_INVALID_TRUST = -26;
static constexpr int32_t JUNO_TLS_ERROR_PIN_MISMATCH = -27;

static int32_t juno_tls_last_error = JUNO_TLS_OK;

static void juno_tls_set_error(int32_t error) {
  juno_tls_last_error = error;
}

extern "C" int32_t juno_tls_last_error_code() {
  return juno_tls_last_error;
}

// The lower bound is monotonic for the lifetime of the firmware process. A clock rollback therefore cannot make an
// otherwise valid certificate appear valid again after the board has already observed a later time.
static constexpr time_t JUNO_TLS_MIN_VALID_TIME = 1700000000;
static time_t juno_tls_time_lower_bound = 0;

static const uint8_t* juno_tls_primary_spki_pin = nullptr;
static int32_t juno_tls_primary_spki_pin_length = 0;
static const uint8_t* juno_tls_backup_spki_pin = nullptr;
static int32_t juno_tls_backup_spki_pin_length = 0;

static int juno_tls_base64_value(uint8_t value) {
  if (value >= 'A' && value <= 'Z') return value - 'A';
  if (value >= 'a' && value <= 'z') return value - 'a' + 26;
  if (value >= '0' && value <= '9') return value - '0' + 52;
  if (value == '+') return 62;
  if (value == '/') return 63;
  return -1;
}

static bool juno_tls_spki_pin_matches(const uint8_t* digest, const uint8_t* pin, int32_t length) {
  if (pin == nullptr || (length != 43 && length != 44)) return false;
  uint8_t decoded[32];
  int decodedLength = 0;
  for (int32_t index = 0; index < length && decodedLength < 32;) {
    int a = juno_tls_base64_value(pin[index++]);
    int b = index < length ? juno_tls_base64_value(pin[index++]) : -1;
    if (a < 0 || b < 0) return false;
    decoded[decodedLength++] = static_cast<uint8_t>((a << 2) | (b >> 4));
    if (index >= length || pin[index] == '=') break;
    int c = juno_tls_base64_value(pin[index++]);
    if (c < 0 || decodedLength >= 32) return false;
    decoded[decodedLength++] = static_cast<uint8_t>((b << 4) | (c >> 2));
    if (index >= length || pin[index] == '=') break;
    int d = juno_tls_base64_value(pin[index++]);
    if (d < 0 || decodedLength >= 32) return false;
    decoded[decodedLength++] = static_cast<uint8_t>((c << 6) | d);
  }
  if (decodedLength != 32) return false;
  for (int index = 0; index < 32; index++) {
    if (decoded[index] != digest[index]) return false;
  }
  return true;
}

static bool juno_tls_spki_pinning_configured() {
  return juno_tls_primary_spki_pin != nullptr || juno_tls_backup_spki_pin != nullptr;
}

static bool juno_tls_spki_matches(const uint8_t* digest) {
  return juno_tls_spki_pin_matches(digest, juno_tls_primary_spki_pin, juno_tls_primary_spki_pin_length)
      || juno_tls_spki_pin_matches(digest, juno_tls_backup_spki_pin, juno_tls_backup_spki_pin_length);
}

static bool juno_tls_configure_spki_pins(const uint8_t* primary, int32_t primaryLength,
    const uint8_t* backup, int32_t backupLength) {
  if ((primary == nullptr && primaryLength != 0) || (backup == nullptr && backupLength != 0)
      || (primary != nullptr && primaryLength != 43 && primaryLength != 44)
      || (backup != nullptr && backupLength != 43 && backupLength != 44)) return false;
  if (primary == nullptr && backup == nullptr) {
    juno_tls_primary_spki_pin = nullptr;
    juno_tls_primary_spki_pin_length = 0;
    juno_tls_backup_spki_pin = nullptr;
    juno_tls_backup_spki_pin_length = 0;
    return true;
  }
  juno_tls_primary_spki_pin = primary;
  juno_tls_primary_spki_pin_length = primaryLength;
  juno_tls_backup_spki_pin = backup;
  juno_tls_backup_spki_pin_length = backupLength;
  return true;
}

static bool juno_tls_accept_time(time_t candidate) {
  if (candidate < JUNO_TLS_MIN_VALID_TIME || candidate < juno_tls_time_lower_bound) return false;
  juno_tls_time_lower_bound = candidate;
  return true;
}
