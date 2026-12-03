// Stable native error categories shared by every Juno TLS client.
static constexpr int32_t JUNO_TLS_OK = 0;
static constexpr int32_t JUNO_TLS_ERROR_UNTRUSTED_ROOT = -20;
static constexpr int32_t JUNO_TLS_ERROR_HOSTNAME_MISMATCH = -21;
static constexpr int32_t JUNO_TLS_ERROR_CERTIFICATE_EXPIRED = -22;
static constexpr int32_t JUNO_TLS_ERROR_CERTIFICATE_NOT_YET_VALID = -23;
static constexpr int32_t JUNO_TLS_ERROR_INVALID_TIME = -24;
static constexpr int32_t JUNO_TLS_ERROR_HANDSHAKE = -25;
static constexpr int32_t JUNO_TLS_ERROR_INVALID_TRUST = -26;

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

static bool juno_tls_accept_time(time_t candidate) {
  if (candidate < JUNO_TLS_MIN_VALID_TIME || candidate < juno_tls_time_lower_bound) return false;
  juno_tls_time_lower_bound = candidate;
  return true;
}
