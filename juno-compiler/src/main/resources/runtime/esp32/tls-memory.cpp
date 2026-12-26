
// The core's Mbed TLS allocates in internal memory only, where a client's two 16 KiB record buffers soon find no
// contiguous room beside Wi-Fi, a web server and a program's own data, so every handshake fails. Large blocks come
// from PSRAM first; small ones, which the crypto hardware works on, from internal memory first. Each falls back to the
// other, so a board without PSRAM allocates as before. heap_caps_free takes a block of either.
#include <esp_heap_caps.h>
#include <mbedtls/platform.h>
static constexpr size_t JUNO_TLS_LARGE_BLOCK = 4096u;
static constexpr uint32_t JUNO_TLS_INTERNAL_CAPS = MALLOC_CAP_INTERNAL | MALLOC_CAP_8BIT;
static constexpr uint32_t JUNO_TLS_EXTERNAL_CAPS = MALLOC_CAP_SPIRAM | MALLOC_CAP_8BIT;

static void* juno_esp_tls_calloc(size_t count, size_t size) {
  size_t bytes = 0u;
  if (__builtin_mul_overflow(count, size, &bytes)) return nullptr;
  const bool large = bytes >= JUNO_TLS_LARGE_BLOCK;
  void* block = heap_caps_calloc(1u, bytes, large ? JUNO_TLS_EXTERNAL_CAPS : JUNO_TLS_INTERNAL_CAPS);
  return block != nullptr ? block
                          : heap_caps_calloc(1u, bytes, large ? JUNO_TLS_INTERNAL_CAPS : JUNO_TLS_EXTERNAL_CAPS);
}

static void juno_esp_tls_memory() {
  static bool installed = false;
  if (installed) return;
  installed = mbedtls_platform_set_calloc_free(juno_esp_tls_calloc, heap_caps_free) == 0;
}
