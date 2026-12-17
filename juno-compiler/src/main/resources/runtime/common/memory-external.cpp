
// BoardMemory's external-memory figures, read from the core's PSRAM/SDRAM runtime emitted before them.
extern "C" int32_t juno_memory_external_capacity() {
  return juno_psram_total_bytes();
}

extern "C" int32_t juno_memory_external_free() {
  return juno_psram_free_bytes();
}

extern "C" int32_t juno_memory_external_largest_free_block() {
  return juno_psram_largest_free_block();
}
