
// Over-the-air firmware updates on the Portenta H7, through the Arduino bootloader (version 22 or later). The image is
// written as UPDATE.BIN into the FAT filesystem of the QSPI flash's second MBR partition and hashed with SHA-256 as it
// arrives; when the digest matches, four RTC backup registers tell the bootloader where the image is, and on the next
// reset the bootloader copies it over the application and boots it. The bootloader keeps one application slot, so
// there is no pending-verify state and no previous image to roll back to.

static const int32_t JUNO_OTA_OK = 0;
static const int32_t JUNO_OTA_ERROR_SIZE = -1;
static const int32_t JUNO_OTA_ERROR_NOT_STARTED = -2;
static const int32_t JUNO_OTA_ERROR_WRITE = -3;
static const int32_t JUNO_OTA_ERROR_CHECKSUM = -4;
static const int32_t JUNO_OTA_ERROR_IMAGE = -5;

// The bootloader's handshake: magic, storage type (QSPI flash | FAT | MBR), MBR partition, image length.
static const uint32_t JUNO_OTA_MAGIC = 0x07AA;
static const uint32_t JUNO_OTA_QSPI_FATFS_MBR = (1u << 2) | (1u << 5) | (1u << 7);
static const uint32_t JUNO_OTA_PARTITION = 2;
static const uint32_t JUNO_OTA_BOOTLOADER_VERSION_ADDRESS = 0x08000000 + 0x1F000 + 1;
static const uint32_t JUNO_OTA_MIN_BOOTLOADER = 22;
// The application flash above the 256 KiB bootloader.
static const int32_t JUNO_OTA_MAX_SIZE = 2 * 1024 * 1024 - 256 * 1024;
static const char* const JUNO_OTA_PATH = "/ota/UPDATE.BIN";

static mbed::MBRBlockDevice* juno_ota_partition = nullptr;
static mbed::FATFileSystem* juno_ota_fs = nullptr;
static bool juno_ota_mounted = false;
static FILE* juno_ota_file = nullptr;
static int32_t juno_ota_expected = 0;
static int32_t juno_ota_received = 0;
static mbedtls_sha256_context juno_ota_sha;

static bool juno_ota_mount() {
  if (juno_ota_mounted) {
    return true;
  }
  mbed::BlockDevice* raw = mbed::BlockDevice::get_default_instance();
  if (raw == nullptr || raw->init() != 0) {
    return false;
  }
  if (juno_ota_partition == nullptr) {
    juno_ota_partition = new mbed::MBRBlockDevice(raw, JUNO_OTA_PARTITION);
    juno_ota_fs = new mbed::FATFileSystem("ota");
  }
  juno_ota_mounted = juno_ota_fs->mount(juno_ota_partition) == 0;
  return juno_ota_mounted;
}

static void juno_ota_close() {
  if (juno_ota_file != nullptr) {
    fclose(juno_ota_file);
    juno_ota_file = nullptr;
    mbedtls_sha256_free(&juno_ota_sha);
    remove(JUNO_OTA_PATH);
  }
}

extern "C" int32_t juno_ota_begin(int32_t size) {
  juno_ota_close();
  if (size <= 0 || size > JUNO_OTA_MAX_SIZE) {
    return JUNO_OTA_ERROR_SIZE;
  }
  if (*(volatile uint8_t*) JUNO_OTA_BOOTLOADER_VERSION_ADDRESS < JUNO_OTA_MIN_BOOTLOADER) {
    return JUNO_OTA_ERROR_IMAGE;
  }
  if (!juno_ota_mount()) {
    return JUNO_OTA_ERROR_WRITE;
  }
  juno_ota_file = fopen(JUNO_OTA_PATH, "wb");
  if (juno_ota_file == nullptr) {
    return JUNO_OTA_ERROR_WRITE;
  }
  mbedtls_sha256_init(&juno_ota_sha);
  mbedtls_sha256_starts_ret(&juno_ota_sha, 0);
  juno_ota_expected = size;
  juno_ota_received = 0;
  return JUNO_OTA_OK;
}

extern "C" int32_t juno_ota_write(uint8_t* buffer, int32_t length) {
  if (juno_ota_file == nullptr) {
    return JUNO_OTA_ERROR_NOT_STARTED;
  }
  if (buffer == nullptr || length <= 0) {
    return 0;
  }
  if (length > juno_ota_expected - juno_ota_received
      || fwrite(buffer, 1, (size_t) length, juno_ota_file) != (size_t) length) {
    juno_ota_close();
    return JUNO_OTA_ERROR_WRITE;
  }
  mbedtls_sha256_update_ret(&juno_ota_sha, buffer, (size_t) length);
  juno_ota_received += length;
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
  if (juno_ota_file == nullptr) {
    return JUNO_OTA_ERROR_NOT_STARTED;
  }
  uint8_t digest[32];
  mbedtls_sha256_finish_ret(&juno_ota_sha, digest);
  if (juno_ota_received != juno_ota_expected) {
    juno_ota_close();
    return JUNO_OTA_ERROR_IMAGE;
  }
  if (!juno_ota_digest_matches(digest, sha256)) {
    juno_ota_close();
    return JUNO_OTA_ERROR_CHECKSUM;
  }
  mbedtls_sha256_free(&juno_ota_sha);
  bool flushed = fflush(juno_ota_file) == 0;
  flushed = fclose(juno_ota_file) == 0 && flushed;
  juno_ota_file = nullptr;
  juno_ota_fs->unmount();
  juno_ota_mounted = false;
  if (!flushed) {
    return JUNO_OTA_ERROR_WRITE;
  }
  HAL_PWR_EnableBkUpAccess();
  RTC->BKP0R = JUNO_OTA_MAGIC;
  RTC->BKP1R = JUNO_OTA_QSPI_FATFS_MBR;
  RTC->BKP2R = JUNO_OTA_PARTITION;
  RTC->BKP3R = (uint32_t) juno_ota_expected;
  return JUNO_OTA_OK;
}

extern "C" void juno_ota_abort() {
  juno_ota_close();
}

extern "C" int32_t juno_ota_is_pending_verify() {
  return 0;
}

extern "C" void juno_ota_confirm() {
}

extern "C" void juno_ota_rollback() {
}

extern "C" void juno_ota_restart() {
  Serial.flush();
  delay(100);
  NVIC_SystemReset();
}

extern "C" int32_t juno_ota_running_slot() {
  return -1;
}
