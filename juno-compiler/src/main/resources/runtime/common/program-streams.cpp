
// Whether an InputStream is an object of a class in the arena, rather than a runtime handle (an SD card file's slot, a
// classpath resource): only an object can belong to a stream class of the program's own.
extern "C" int32_t juno_input_stream_is_object(int32_t handle) {
  uintptr_t pointer = static_cast<uintptr_t>(static_cast<uint32_t>(handle));
  uintptr_t base = reinterpret_cast<uintptr_t>(juno_arena);
  if (pointer < base + 4u || pointer >= base + juno_arena_used || ((pointer - base) & 3u) != 0u) return 0;
  return juno_gc_is_block_start(static_cast<uint32_t>(pointer - base - 4u)) ? 1 : 0;
}
