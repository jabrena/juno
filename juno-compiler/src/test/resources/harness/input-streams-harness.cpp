#include <cassert>
#include <cstdint>
#include <cstdlib>
#include <cstring>

struct RecordingSerial {
  template <typename Value>
  void print(Value) {}
  template <typename Value>
  void println(Value) {}
};
static RecordingSerial Serial;
[[noreturn]] static void juno_panic() { abort(); }

// INPUT_STREAMS

// The socket and SD runtimes, which the program does not link: no handle of theirs reaches them here.
extern "C" int32_t juno_socket_stream_owns(int32_t) { return 0; }
extern "C" int32_t juno_socket_stream_read(int32_t, uint8_t*, int32_t, int32_t) { return -1; }
extern "C" int32_t juno_sd_file_available(int32_t) { return -2; }
extern "C" int32_t juno_sd_file_read(int32_t) { return -2; }
extern "C" int32_t juno_sd_file_read_bytes(int32_t, uint8_t*, int32_t, int32_t) { return -2; }
extern "C" void juno_sd_file_close(int32_t) {}
extern "C" void juno_http_server_respond_flash(int32_t, const char*, const uint8_t*, int32_t) {}

// LINKED_RESOURCES

static int32_t body_available(int32_t) { return 7; }
static int32_t body_read(int32_t handle) { return handle & 0xFF; }
static int32_t body_read_bytes(int32_t, uint8_t*, int32_t, int32_t) { return 7; }

int main() {
  const char* paths[] = {"/a.txt", "/b.txt", "/c.txt", "/d.txt", "/e.txt"};
  // A page's files, opened before any request body, then again for the next browser.
  for (int round = 0; round < 2; round++) {
    for (int index = 0; index < 5; index++) {
      int32_t handle = juno_resource_open(paths[index]);
      assert(handle != 0);
      assert(juno_input_stream_available(handle) == 2);
      assert(juno_input_stream_read(handle) == 'a' + index);
      uint8_t rest[4] = {};
      assert(juno_input_stream_read_bytes(handle, rest, 0, 4) == 1);
      assert(rest[0] == '!');
      assert(juno_input_stream_read(handle) == -1);
      juno_input_stream_close(handle);
    }
  }
  // Every worker's request body still finds a place.
  for (int32_t body = 0x1000; body < 0x1000 + JUNO_INPUT_STREAM_CAPACITY; body++) {
    juno_input_stream_register(body, body_available, body_read, body_read_bytes);
    assert(juno_input_stream_available(body) == 7);
    assert(juno_input_stream_read(body) == (body & 0xFF));
  }
  assert(juno_resource_open("/missing.txt") == 0);
  assert(juno_input_stream_read(0) == -2);
  return 0;
}
