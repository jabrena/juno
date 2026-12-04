/*
 * ML-KEM provider boundary. A board-specific approved adapter must replace these fail-closed hooks before
 * Capability.ML_KEM_512 is enabled for that board. Keeping the symbols here makes accidental provider omission a
 * deterministic operation failure rather than an undefined link or a classical-crypto fallback.
 */
extern "C" int32_t juno_mlkem_key_pair(int8_t*, int8_t*) {
  return -1;
}

extern "C" int32_t juno_mlkem_encapsulate(int8_t*, int8_t*, int8_t*) {
  return -1;
}

extern "C" int32_t juno_mlkem_decapsulate(int8_t*, int8_t*, int8_t*) {
  return -1;
}
