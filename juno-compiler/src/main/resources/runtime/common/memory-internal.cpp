
// BoardMemory's figures of the native heap in internal memory, which Wi-Fi, sockets and TLS use: ESP-IDF tells them;
// the other cores do not, so they read zero.
#if defined(ARDUINO_ARCH_ESP32)
#include <esp_heap_caps.h>
extern "C" int32_t juno_memory_internal_free() {
  return static_cast<int32_t>(heap_caps_get_free_size(MALLOC_CAP_INTERNAL | MALLOC_CAP_8BIT));
}

extern "C" int32_t juno_memory_internal_largest_free_block() {
  return static_cast<int32_t>(heap_caps_get_largest_free_block(MALLOC_CAP_INTERNAL | MALLOC_CAP_8BIT));
}
#else
extern "C" int32_t juno_memory_internal_free() {
  return 0;
}

extern "C" int32_t juno_memory_internal_largest_free_block() {
  return 0;
}
#endif
