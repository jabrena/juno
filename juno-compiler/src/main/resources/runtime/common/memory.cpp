
extern "C" int32_t juno_memory_arena_used() {
  return static_cast<int32_t>(juno_arena_used);
}

extern "C" int32_t juno_memory_arena_allocated() {
  return static_cast<int32_t>(juno_arena_allocated);
}

// Collects now, as an allocation that does not fit would, then sums the blocks the sweep kept: the bytes still
// reachable, headers included. Generated code calls it under the runtime lock like any shim call, and with several
// carriers the collection stops the others first, exactly as an allocation-triggered one does.
extern "C" int32_t juno_memory_arena_live() {
  juno_gc_collect();
  uint32_t live = 0;
  uint32_t cursor = 0;
  while (cursor < juno_arena_used) {
    uint32_t header = *juno_gc_header_at(cursor);
    uint32_t size = juno_gc_block_size(header);
    if ((header & JUNO_GC_FREE_BIT) == 0u) live += 4u + size;
    cursor += 4u + size;
  }
  return static_cast<int32_t>(live);
}

extern "C" int32_t juno_memory_arena_capacity() {
  return static_cast<int32_t>(sizeof(juno_arena));
}
