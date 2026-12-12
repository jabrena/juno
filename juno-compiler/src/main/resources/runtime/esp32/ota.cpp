
// Over-the-air firmware updates: the image is written into the inactive application slot through the core's Update
// library, hashed with SHA-256 as it arrives, and made the boot image only when the digest matches. A program that uses
// Ota confirms each image it boots after an update itself: verifyRollbackLater() keeps the core from confirming it at
// startup, so a restart before juno_ota_confirm() makes the bootloader return to the previous image.

static const int32_t JUNO_OTA_OK = 0;
static const int32_t JUNO_OTA_ERROR_SIZE = -1;
static const int32_t JUNO_OTA_ERROR_NOT_STARTED = -2;
static const int32_t JUNO_OTA_ERROR_WRITE = -3;
static const int32_t JUNO_OTA_ERROR_CHECKSUM = -4;
static const int32_t JUNO_OTA_ERROR_IMAGE = -5;

static bool juno_ota_open = false;
static mbedtls_sha256_context juno_ota_sha;

extern "C" bool verifyRollbackLater() {
  return true;
}

static void juno_ota_close() {
  if (juno_ota_open) {
    Update.abort();
    mbedtls_sha256_free(&juno_ota_sha);
    juno_ota_open = false;
  }
}

extern "C" int32_t juno_ota_begin(int32_t size) {
  juno_ota_close();
  if (size <= 0) {
    return JUNO_OTA_ERROR_SIZE;
  }
  if (!Update.begin((size_t) size, U_FLASH)) {
    return Update.getError() == UPDATE_ERROR_SIZE ? JUNO_OTA_ERROR_SIZE : JUNO_OTA_ERROR_WRITE;
  }
  mbedtls_sha256_init(&juno_ota_sha);
#if MBEDTLS_VERSION_MAJOR >= 3
  mbedtls_sha256_starts(&juno_ota_sha, 0);
#else
  mbedtls_sha256_starts_ret(&juno_ota_sha, 0);
#endif
  juno_ota_open = true;
  return JUNO_OTA_OK;
}

extern "C" int32_t juno_ota_write(uint8_t* buffer, int32_t length) {
  if (!juno_ota_open) {
    return JUNO_OTA_ERROR_NOT_STARTED;
  }
  if (buffer == nullptr || length <= 0) {
    return 0;
  }
  size_t written = Update.write(buffer, (size_t) length);
  if (written != (size_t) length) {
    juno_ota_close();
    return JUNO_OTA_ERROR_WRITE;
  }
#if MBEDTLS_VERSION_MAJOR >= 3
  mbedtls_sha256_update(&juno_ota_sha, buffer, (size_t) length);
#else
  mbedtls_sha256_update_ret(&juno_ota_sha, buffer, (size_t) length);
#endif
  return length;
}

static int juno_ota_hex_digit(char digit) {
  if (digit >= '0' && digit <= '9') return digit - '0';
  if (digit >= 'a' && digit <= 'f') return digit - 'a' + 10;
  if (digit >= 'A' && digit <= 'F') return digit - 'A' + 10;
  return -1;
}

static bool juno_ota_digest_matches(const uint8_t* digest, const char* expected) {
  if (expected == nullptr) {
    return false;
  }
  for (int i = 0; i < 32; i++) {
    int high = juno_ota_hex_digit(expected[2 * i]);
    int low = high < 0 ? -1 : juno_ota_hex_digit(expected[2 * i + 1]);
    if (low < 0 || digest[i] != (uint8_t) ((high << 4) | low)) {
      return false;
    }
  }
  return expected[64] == '\0';
}

extern "C" int32_t juno_ota_end(const char* sha256) {
  if (!juno_ota_open) {
    return JUNO_OTA_ERROR_NOT_STARTED;
  }
  uint8_t digest[32];
#if MBEDTLS_VERSION_MAJOR >= 3
  mbedtls_sha256_finish(&juno_ota_sha, digest);
#else
  mbedtls_sha256_finish_ret(&juno_ota_sha, digest);
#endif
  if (!Update.isFinished()) {
    juno_ota_close();
    return JUNO_OTA_ERROR_IMAGE;
  }
  if (!juno_ota_digest_matches(digest, sha256)) {
    juno_ota_close();
    return JUNO_OTA_ERROR_CHECKSUM;
  }
  mbedtls_sha256_free(&juno_ota_sha);
  juno_ota_open = false;
  return Update.end() ? JUNO_OTA_OK : JUNO_OTA_ERROR_IMAGE;
}

extern "C" void juno_ota_abort() {
  juno_ota_close();
}

extern "C" int32_t juno_ota_is_pending_verify() {
  esp_ota_img_states_t state;
  const esp_partition_t* running = esp_ota_get_running_partition();
  return running != nullptr && esp_ota_get_state_partition(running, &state) == ESP_OK
      && state == ESP_OTA_IMG_PENDING_VERIFY ? 1 : 0;
}

extern "C" void juno_ota_confirm() {
  esp_ota_mark_app_valid_cancel_rollback();
}

extern "C" void juno_ota_rollback() {
  esp_ota_mark_app_invalid_rollback_and_reboot();
}

extern "C" void juno_ota_restart() {
  Serial.flush();
  ESP.restart();
}

extern "C" int32_t juno_ota_running_slot() {
  const esp_partition_t* running = esp_ota_get_running_partition();
  if (running == nullptr || running->subtype < ESP_PARTITION_SUBTYPE_APP_OTA_MIN
      || running->subtype >= ESP_PARTITION_SUBTYPE_APP_OTA_MAX) {
    return -1;
  }
  return (int32_t) (running->subtype - ESP_PARTITION_SUBTYPE_APP_OTA_MIN);
}
