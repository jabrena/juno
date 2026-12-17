
// BoardMemory's external-memory figures on a board without external memory: there is none to report.
extern "C" int32_t juno_memory_external_capacity() {
  return 0;
}

extern "C" int32_t juno_memory_external_free() {
  return 0;
}

extern "C" int32_t juno_memory_external_largest_free_block() {
  return 0;
}
