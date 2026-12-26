// External model-memory buffers backed by the Portenta H7's 8 MiB SDRAM.
#include <SDRAM.h>
#include <string.h>

static constexpr uint32_t JUNO_PSRAM_TOTAL = 8u * 1024u * 1024u;
static constexpr int32_t JUNO_PSRAM_MAX_HANDLES = 16;
static constexpr uint32_t JUNO_PSRAM_MAX_TOKEN = 0x7fffffffu;

struct JunoPsramSlot {
  void* pointer;
  uint32_t capacity;
  uint32_t token;
};

static JunoPsramSlot juno_psram_slots[JUNO_PSRAM_MAX_HANDLES] = {};
static uint32_t juno_psram_next_token = 1u;
static uint32_t juno_psram_allocated = 0u;
static bool juno_sdram_started = false;

static void juno_sdram_fast_pins(GPIO_TypeDef* port, uint32_t pins) {
  for (uint32_t pin = 0u; pin < 16u; pin++) {
    if ((pins & (1u << pin)) != 0u) port->OSPEEDR |= 3u << (2u * pin);
  }
}

// The Arduino library clocks the SDRAM at 100 MHz over pins it leaves at medium speed. On some boards every second
// 16-bit half then reads back wrong, which corrupts arrays and the allocator's own list. The pins go to the highest
// speed before the allocator writes its first block. They are the ones the library's sdram_init() sets up.
static bool juno_sdram_init() {
  if (juno_sdram_started) return true;
  if (SDRAM.begin(0u) == 0) return false;  // 0: the memory alone, no allocator block yet.
  juno_sdram_fast_pins(GPIOD, 0xC703u);
  juno_sdram_fast_pins(GPIOE, 0xFF83u);
  juno_sdram_fast_pins(GPIOF, 0xF83Fu);
  juno_sdram_fast_pins(GPIOG, 0x8137u);
  juno_sdram_fast_pins(GPIOH, 0x002Cu);
  __DSB();
  juno_sdram_started = SDRAM.begin() != 0;
  return juno_sdram_started;
}

static JunoPsramSlot* juno_psram_find(int32_t handle) {
  if (handle <= 0) return nullptr;
  uint32_t token = static_cast<uint32_t>(handle);
  for (int32_t index = 0; index < JUNO_PSRAM_MAX_HANDLES; index++) {
    JunoPsramSlot& slot = juno_psram_slots[index];
    if (slot.pointer != nullptr && slot.token == token) return &slot;
  }
  return nullptr;
}

static bool juno_psram_range_fits(int32_t offset, int32_t length, uint32_t capacity) {
  if (offset < 0 || length < 0) return false;
  uint32_t start = static_cast<uint32_t>(offset);
  uint32_t count = static_cast<uint32_t>(length);
  return start <= capacity && count <= capacity - start;
}

extern "C" int32_t juno_psram_total_bytes() {
  return juno_sdram_init() ? static_cast<int32_t>(JUNO_PSRAM_TOTAL) : 0;
}

extern "C" int32_t juno_psram_free_bytes() {
  return juno_sdram_init() ? static_cast<int32_t>(JUNO_PSRAM_TOTAL - juno_psram_allocated) : 0;
}

extern "C" int32_t juno_psram_largest_free_block() {
  return juno_psram_free_bytes();
}

extern "C" int32_t juno_psram_allocate(int32_t byte_count) {
  if (byte_count <= 0) return -1;
  if (!juno_sdram_init()) return -2;
  JunoPsramSlot* free_slot = nullptr;
  for (int32_t index = 0; index < JUNO_PSRAM_MAX_HANDLES; index++) {
    if (juno_psram_slots[index].pointer == nullptr) {
      free_slot = &juno_psram_slots[index];
      break;
    }
  }
  if (free_slot == nullptr) return -6;
  if (static_cast<uint32_t>(byte_count) > static_cast<uint32_t>(juno_psram_largest_free_block())) return -3;
  if (juno_psram_next_token == 0u || juno_psram_next_token > JUNO_PSRAM_MAX_TOKEN) return -6;
  void* pointer = SDRAM.malloc(static_cast<size_t>(byte_count));
  if (pointer == nullptr) return -3;
  memset(pointer, 0, static_cast<size_t>(byte_count));
  free_slot->pointer = pointer;
  free_slot->capacity = static_cast<uint32_t>(byte_count);
  free_slot->token = juno_psram_next_token++;
  juno_psram_allocated += static_cast<uint32_t>(byte_count);
  return static_cast<int32_t>(free_slot->token);
}

extern "C" int32_t juno_psram_capacity(int32_t handle) {
  JunoPsramSlot* slot = juno_psram_find(handle);
  return slot == nullptr ? -4 : static_cast<int32_t>(slot->capacity);
}

extern "C" int32_t juno_psram_read_byte(int32_t handle, int32_t offset) {
  JunoPsramSlot* slot = juno_psram_find(handle);
  if (slot == nullptr) return -4;
  if (!juno_psram_range_fits(offset, 1, slot->capacity)) return -5;
  return static_cast<int32_t>(static_cast<uint8_t*>(slot->pointer)[offset]);
}

extern "C" int32_t juno_psram_write_byte(int32_t handle, int32_t offset, int32_t value) {
  JunoPsramSlot* slot = juno_psram_find(handle);
  if (slot == nullptr) return -4;
  if (value < 0 || value > 255) return -1;
  if (!juno_psram_range_fits(offset, 1, slot->capacity)) return -5;
  static_cast<uint8_t*>(slot->pointer)[offset] = static_cast<uint8_t>(value);
  return 0;
}

extern "C" int32_t juno_psram_read(int32_t handle, int32_t source_offset, uint8_t* destination,
                                    int32_t destination_capacity, int32_t destination_offset, int32_t length) {
  JunoPsramSlot* slot = juno_psram_find(handle);
  if (slot == nullptr) return -4;
  if (destination == nullptr || destination_capacity < 0 || !juno_psram_range_fits(source_offset, length, slot->capacity)
      || !juno_psram_range_fits(destination_offset, length, static_cast<uint32_t>(destination_capacity))) return -5;
  if (length > 0) memcpy(destination + destination_offset,
                          static_cast<uint8_t*>(slot->pointer) + source_offset, static_cast<size_t>(length));
  return length;
}

extern "C" int32_t juno_psram_write(int32_t handle, int32_t destination_offset, const uint8_t* source,
                                     int32_t source_capacity, int32_t source_offset, int32_t length) {
  JunoPsramSlot* slot = juno_psram_find(handle);
  if (slot == nullptr) return -4;
  if (source == nullptr || source_capacity < 0 || !juno_psram_range_fits(destination_offset, length, slot->capacity)
      || !juno_psram_range_fits(source_offset, length, static_cast<uint32_t>(source_capacity))) return -5;
  if (length > 0) memcpy(static_cast<uint8_t*>(slot->pointer) + destination_offset,
                          source + source_offset, static_cast<size_t>(length));
  return length;
}

extern "C" int32_t juno_psram_release(int32_t handle) {
  JunoPsramSlot* slot = juno_psram_find(handle);
  if (slot == nullptr) return -4;
  void* pointer = slot->pointer;
  juno_psram_allocated -= slot->capacity;
  slot->pointer = nullptr;
  slot->capacity = 0u;
  slot->token = 0u;
  SDRAM.free(pointer);
  return 0;
}

// ExternalMemory.new*Array: a Java array whose elements live in SDRAM. The block has the arena's array layout (a 4-byte
// length word, then the elements) and the reference points at the first element, so the generated code indexes it and
// reads its length exactly as it does an arena array. The conservative collector ignores every word outside the arena,
// so the array is pinned for the whole run: it is never scanned, moved or freed, and it holds no handle slot.
static constexpr uint32_t JUNO_PSRAM_ARRAY_LENGTH_BYTES = 4u;

extern "C" void* juno_psram_new_array(int32_t length, int32_t element_bytes) {
  if (length < 0 || element_bytes <= 0 || !juno_sdram_init()) return nullptr;
  uint32_t limit = (0x7fffffffu - JUNO_PSRAM_ARRAY_LENGTH_BYTES) / static_cast<uint32_t>(element_bytes);
  if (static_cast<uint32_t>(length) > limit) return nullptr;
  uint32_t bytes = JUNO_PSRAM_ARRAY_LENGTH_BYTES + static_cast<uint32_t>(length) * static_cast<uint32_t>(element_bytes);
  if (bytes > JUNO_PSRAM_TOTAL - juno_psram_allocated) return nullptr;
  uint8_t* block = static_cast<uint8_t*>(SDRAM.malloc(static_cast<size_t>(bytes)));
  if (block == nullptr) return nullptr;
  memset(block, 0, static_cast<size_t>(bytes));
  juno_psram_allocated += bytes;
  *reinterpret_cast<int32_t*>(block) = length;
  return block + JUNO_PSRAM_ARRAY_LENGTH_BYTES;
}
