#include <cassert>
#include <cstdint>
#include <cstring>
#include <string>

// A clock that only moves when the runtime waits, so a test can count the waits a write makes and the time they took.
static unsigned long clockMillis = 0;
static int waits = 0;
static unsigned long millis() { return clockMillis; }
static void juno_io_wait(uint32_t millisToWait) {
  waits++;
  clockMillis += millisToWait;
}
static void juno_io_offload(void (*job)(void*), void* argument) { job(argument); }

// Records what reaches the client and how often the transport was flushed; a broken client takes no bytes, and a
// stalled one takes none until `stalledTries` writes have come back empty.
struct RecordingClient {
  std::string sent;
  int transportFlushes = 0;
  bool broken = false;
  bool stopped = false;
  bool peerClosed = false;
  bool flushFails = false;
  int stalledTries = 0;
  size_t write(const uint8_t* payload, size_t length) {
    if (broken) return 0;
    if (stalledTries > 0) {
      stalledTries--;
      return 0;
    }
    sent.append(reinterpret_cast<const char*>(payload), length);
    return length;
  }
  void stop() { stopped = true; }
};

using JunoHttpClient = RecordingClient;
static RecordingClient client;
// The transport can tell that the client has closed its end; writes go through the client's own write().
static bool juno_http_server_transport_peer_closed(RecordingClient& recording) { return recording.peerClosed; }
static JunoHttpClient& juno_http_server_client(uint32_t) { return client; }
static uint32_t juno_http_server_current_slot() { return 0; }
static bool juno_http_server_transport_flush(uint32_t) {
  client.transportFlushes++;
  return !client.flushFails;
}
static void juno_http_server_release() {}
static unsigned long juno_http_server_keep_alive_idle_ms() { return 5000; }

static uint8_t juno_http_server_response_buffer[512];
static int32_t juno_http_server_response_length = 0;
static bool juno_http_server_response_open = false;
static bool juno_http_server_response_failed = false;
static bool juno_http_server_response_keep_alive = false;
static bool juno_http_server_response_unbounded = false;
static bool juno_http_server_request_keep_alive = false;

static constexpr int32_t JUNO_SOCKET_IO = 1;
static int raised = 0;
static void juno_socket_raise(int32_t, const char*) { raised++; }

static void (*writeHook)(int32_t, const uint8_t*, int32_t, int32_t) = nullptr;
static void (*byteHook)(int32_t, int32_t) = nullptr;
static void (*closeHook)(int32_t) = nullptr;
static void (*flushHook)(int32_t) = nullptr;

extern "C" void juno_socket_register_output_stream(int32_t, void (*write)(int32_t, const uint8_t*, int32_t, int32_t),
    void (*writeByte)(int32_t, int32_t), void (*close)(int32_t), void (*flush)(int32_t)) {
  writeHook = write;
  byteHook = writeByte;
  closeHook = close;
  flushHook = flush;
}

// HTTP_SERVER_RESPONSE

static void writeText(const char* text) {
  writeHook(1, reinterpret_cast<const uint8_t*>(text), 0, static_cast<int32_t>(std::strlen(text)));
}

int main() {
  juno_http_server_response_stream(1);
  assert(flushHook != nullptr);

  // An open-ended response (length 0) holds its head and small writes until something sends them...
  juno_http_server_response_begin(200, "text/event-stream", 0);
  writeText("data: 1\n\n");
  assert(client.sent.empty());

  // ...and flush() sends the head and the event at once, without waiting for the buffer to fill.
  flushHook(1);
  assert(client.sent.find("Content-Type: text/event-stream\r\n") != std::string::npos);
  assert(client.sent.find("Content-Length") == std::string::npos);
  assert(client.sent.size() >= 9 && client.sent.compare(client.sent.size() - 9, 9, "data: 1\n\n") == 0);
  assert(client.transportFlushes == 1);
  assert(raised == 0);

  // Each later event leaves on its own flush; a flush with nothing buffered sends nothing.
  size_t before = client.sent.size();
  byteHook(1, ':');
  byteHook(1, '\n');
  byteHook(1, '\n');
  flushHook(1);
  assert(client.sent.size() == before + 3);
  flushHook(1);
  assert(client.sent.size() == before + 3);

  // A client that takes nothing for a moment gets its bytes once it takes them again, without a failure.
  before = client.sent.size();
  client.stalledTries = 3;
  waits = 0;
  writeText("data: slow\n\n");
  flushHook(1);
  assert(raised == 0);
  assert(client.sent.size() == before + 12);
  assert(waits == 3);

  // A client that has gone makes the flush raise IOException, so the handler's loop ends and the worker is freed. The
  // tries in between wait through the runtime (letting the other threads run), never with a plain delay.
  client.broken = true;
  waits = 0;
  unsigned long brokenAt = clockMillis;
  writeText("data: 2\n\n");
  flushHook(1);
  assert(raised == 1);
  assert(waits == (JUNO_HTTP_SERVER_WRITE_STALL_MS_VALUE > 7 ? static_cast<int>(JUNO_HTTP_SERVER_WRITE_STALL_MS_VALUE) : 7));
  assert(clockMillis - brokenAt >= JUNO_HTTP_SERVER_WRITE_STALL_MS_VALUE);

  // Closing ends the response; a flush after it does nothing.
  closeHook(1);
  assert(client.stopped);
  flushHook(1);
  assert(raised == 1);

  // A stream whose client has closed its end ends at its next flush, before writing to it: writes to such a client can
  // succeed for a while before one fails.
  client = RecordingClient();
  juno_http_server_response_begin(200, "text/event-stream", 0);
  writeText("data: 3\n\n");
  flushHook(1);
  before = client.sent.size();
  client.peerClosed = true;
  writeText("data: 4\n\n");
  flushHook(1);
  assert(raised == 2);
  assert(client.sent.size() == before);
  closeHook(1);
  assert(client.stopped);

  // A transport that sends only when flushed (TLS) reports there that the client has gone, and the flush raises.
  client = RecordingClient();
  juno_http_server_response_begin(200, "text/event-stream", 0);
  writeText("data: 5\n\n");
  flushHook(1);
  assert(raised == 2);
  client.flushFails = true;
  writeText("data: 6\n\n");
  flushHook(1);
  assert(raised == 3);
  closeHook(1);

  // A response with a length is not cut short by the check: the client may have finished sending and still be reading.
  client = RecordingClient();
  client.peerClosed = true;
  juno_http_server_response_begin(200, "text/plain", 2);
  writeText("ok");
  flushHook(1);
  assert(raised == 3);
  assert(client.sent.size() >= 2 && client.sent.compare(client.sent.size() - 2, 2, "ok") == 0);
  closeHook(1);
  return 0;
}
