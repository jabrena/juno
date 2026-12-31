#include <cassert>
#include <cstdint>
#include <cstring>
#include <string>
#include <vector>

static unsigned long now = 0;
static unsigned long millis() { return now; }
static void juno_io_wait(int delay) { now += delay; }

enum { JUNO_IO_NETWORK = 1 };
struct JunoIoGuard {
  JunoIoGuard(int, void*, void (*)(void*)) {}
};
static void juno_io_offload(void (*job)(void*), void* argument) { job(argument); }

// Delivers the request in segments, with an empty gap after each one. Like the UNO R4 WiFi's modem link, a gap can
// also report the peer as not connected once, and a read can fail once, while the peer is still sending.
class SegmentedClient {
  std::vector<std::string> segments;
  size_t segment = 0;
  size_t cursor = 0;
  bool gap = false;
  bool flaky;
  bool failedRead = false;
public:
  bool stopped = false;
  SegmentedClient() : flaky(false) {}
  SegmentedClient(std::vector<std::string> parts, bool flakyLink) : segments(parts), flaky(flakyLink) {}
  int available() {
    if (gap) {
      gap = false;
      return 0;
    }
    if (segment >= segments.size()) return 0;
    return static_cast<int>(segments[segment].size() - cursor);
  }
  // A kept-open connection whose client has gone quiet: no data, but still connected.
  bool holdOpen = false;
  bool connected() {
    if (segment >= segments.size()) return holdOpen;
    return !flaky;
  }
  int read() {
    if (flaky && !failedRead) {
      failedRead = true;
      return -1;
    }
    if (segment >= segments.size()) return -1;
    int value = static_cast<unsigned char>(segments[segment][cursor++]);
    if (cursor == segments[segment].size()) {
      segment++;
      cursor = 0;
      gap = true;
    }
    return value;
  }
  void flush() {}
  void stop() { stopped = true; }
};

using JunoHttpClient = SegmentedClient;
static JunoHttpClient juno_http_server_clients[1];
static bool juno_http_server_has_client = false;
static int releases = 0;
static constexpr uint32_t JUNO_IO_HTTP_FIRST = 1;
static constexpr uint32_t JUNO_HTTP_SERVER_MAX_WORKERS = 1;

static JunoHttpClient& juno_http_server_client(uint32_t) { return juno_http_server_clients[0]; }
// The worker's HTTP lease, kept as the runtime keeps it per thread: accept() takes lease 1, release() drops it.
static uint32_t juno_test_current_device = 0;
static uint32_t juno_http_server_current_device() { return juno_test_current_device; }
static void juno_http_server_set_current_device(uint32_t device) { juno_test_current_device = device; }
static uint32_t juno_http_acquire(void*, void (*)(void*)) { return 1; }
static void juno_http_release(uint32_t) {}
// Another worker's request that lands in the slot the moment it is given back, as it does with two cores.
static const char* juno_test_next_path = nullptr;
static void juno_test_take_slot();
static void juno_http_server_transport_release(uint32_t) {
  releases++;
  if (juno_test_next_path != nullptr) juno_test_take_slot();
}

static bool juno_http_server_next_client(uint32_t) { return juno_http_server_has_client; }

// The listener: whether another client is queued, as ESP32's and the Pico's WiFiServer::hasClient() report it.
struct FakeServer {
  bool queued = false;
  bool ended = false;
  bool hasClient() { return queued; }
  void end() { ended = true; }
};
static FakeServer juno_http_server_listener;
static FakeServer* juno_http_server_instance = &juno_http_server_listener;

// HTTP_SERVER_ACCEPT

static int32_t accept(std::vector<std::string> segments, bool flaky, uint8_t* body, int32_t capacity,
                      unsigned long startMillis = 0) {
  now = startMillis;
  releases = 0;
  juno_http_server_clients[0] = SegmentedClient(segments, flaky);
  juno_http_server_has_client = true;
  return juno_http_server_accept(body, capacity);
}

// juno_http_server_path()/method() hand back 32-bit board pointers, so a 64-bit host reads the buffers directly.
static const char* path() { return juno_http_server_path_buf; }

static const char* method() { return juno_http_server_method_buf; }

static void juno_test_take_slot() {
  std::strcpy(juno_http_server_states[0].method, "PUT");
  std::strcpy(juno_http_server_states[0].path, juno_test_next_path);
}

int main() {
  uint8_t body[64] = {};
  const std::string uuidPath = "/api/v1/mailbox/0f8fad5b-d9cb-469f-a165-70867728950e";

  // A GET split mid-path, over a link that misreports once, still yields the whole path.
  int32_t length = accept({"GET", " ", uuidPath.substr(0, 20), uuidPath.substr(20) + " HTTP/1.1\r\nHost: a\r\n",
                           "Connection: close\r\n", "\r\n"}, true, body, sizeof(body));
  assert(length == 0);
  assert(std::strcmp(method(), "GET") == 0);
  assert(uuidPath == path());
  assert(!juno_http_server_client(0).stopped);
  assert(juno_http_server_content_length() == -1);

  // A POST body that arrives after its headers is read in full.
  length = accept({"POST /api/v1/mailbox/ HTTP/1.1\r\nContent-Length: 9\r\n\r\n", "{\"a\":", "\"b\"}"}, true,
                  body, sizeof(body));
  assert(length == 9);
  assert(std::memcmp(body, "{\"a\":\"b\"}", 9) == 0);
  assert(juno_http_server_content_length() == 9);

  // An explicit empty body ends at the blank line instead of waiting out the deadline.
  length = accept({"DELETE /x HTTP/1.1\r\nContent-Length: 0\r\n\r\n"}, false, body, sizeof(body));
  assert(length == 0);
  assert(now < 100);

  // No headers at all: the blank line right after the request line ends the request.
  length = accept({"GET / HTTP/1.1\r\n\r\n"}, false, body, sizeof(body));
  assert(length == 0);
  assert(std::strcmp(path(), "/") == 0);

  // A peer that leaves mid-path is dropped, never handed to the program with a partial path.
  length = accept({"GET ", uuidPath.substr(0, 20)}, false, body, sizeof(body));
  assert(length == -1);
  assert(juno_http_server_client(0).stopped);
  assert(releases == 1);
  assert(std::strcmp(path(), "") == 0);

  // Once it gave its slot back, the dropping worker leaves the request alone that another worker reads there.
  juno_test_next_path = "/other";
  length = accept({"GET ", uuidPath.substr(0, 20)}, false, body, sizeof(body));
  assert(length == -1);
  assert(std::strcmp(method(), "PUT") == 0);
  assert(std::strcmp(path(), "/other") == 0);
  juno_test_next_path = nullptr;

  // A peer that leaves before the declared body arrived is dropped too.
  length = accept({"POST / HTTP/1.1\r\nContent-Length: 11\r\n\r\n{\"a\""}, false, body, sizeof(body));
  assert(length == -1);
  assert(juno_http_server_client(0).stopped);

  // HTTP/1.1 keeps the connection open unless the client asks to close it.
  accept({"GET / HTTP/1.1\r\nHost: a\r\n\r\n"}, false, body, sizeof(body));
  assert(juno_http_server_request_keep_alive);
  accept({"GET / HTTP/1.1\r\nConnection: close\r\n\r\n"}, false, body, sizeof(body));
  assert(!juno_http_server_request_keep_alive);
  // HTTP/1.0 (ApacheBench's ab -k) keeps it open only when it asks to, whatever the case of the header.
  accept({"GET / HTTP/1.0\r\nConnection: Keep-Alive\r\n\r\n"}, false, body, sizeof(body));
  assert(juno_http_server_request_keep_alive);
  accept({"GET / HTTP/1.0\r\nHost: a\r\n\r\n"}, false, body, sizeof(body));
  assert(!juno_http_server_request_keep_alive);
  // Neither does an unknown version, even with the header.
  accept({"GET / HTTP/1.10\r\nConnection: keep-alive\r\n\r\n"}, false, body, sizeof(body));
  assert(!juno_http_server_request_keep_alive);

  // Just before millis() wraps around (every ~49.7 days) the wait still lasts: a request split across the wrap is read.
  const unsigned long nearWrap = static_cast<unsigned long>(-1) - 1;
  length = accept({"POST /wrap HTTP/1.1\r\nContent-Length: 4\r\n\r\n", "wr", "ap"}, false, body, sizeof(body),
                  nearWrap);
  assert(length == 4);
  assert(std::memcmp(body, "wrap", 4) == 0);
  assert(std::strcmp(path(), "/wrap") == 0);
  assert(now < nearWrap);

  // A kept-open connection that stays silent holds its worker for the keep-alive limit when nobody else is waiting...
  juno_http_server_listener.queued = false;
  juno_http_server_request_keep_alive = true;
  juno_http_server_clients[0] = SegmentedClient();
  juno_http_server_clients[0].holdOpen = true;
  now = 0;
  assert(juno_http_server_accept(body, sizeof(body)) == -1);
  assert(now >= JUNO_HTTP_SERVER_KEEP_ALIVE_MS && now < JUNO_HTTP_SERVER_KEEP_ALIVE_MS + 50);
  // ...but gives it up at once when another client is queued, so that client need not wait out the limit.
  juno_http_server_listener.queued = true;
  juno_http_server_request_keep_alive = true;
  juno_http_server_clients[0] = SegmentedClient();
  juno_http_server_clients[0].holdOpen = true;
  now = 0;
  assert(juno_http_server_accept(body, sizeof(body)) == -1);
  assert(now < 50);
  assert(juno_http_server_client(0).stopped);
  assert(!juno_http_server_request_keep_alive);
  // A second idle worker keeps its connection while the first one's claim on the queued client stands...
  juno_http_server_request_keep_alive = true;
  juno_http_server_clients[0] = SegmentedClient();
  juno_http_server_clients[0].holdOpen = true;
  assert(juno_http_server_accept(body, sizeof(body)) == -1);
  assert(now >= JUNO_HTTP_SERVER_YIELD_CLAIM_MS);
  // ...and a request on a reused connection is still read while a client is queued.
  juno_http_server_request_keep_alive = true;
  length = accept({"GET /again HTTP/1.1\r\n\r\n"}, false, body, sizeof(body));
  assert(length == 0);
  assert(std::strcmp(path(), "/again") == 0);
  // A connection that was just accepted is never closed for a queued client: it waits the first-request limit.
  juno_http_server_request_keep_alive = false;
  juno_http_server_clients[0] = SegmentedClient();
  juno_http_server_clients[0].holdOpen = true;
  now = 0;
  assert(juno_http_server_accept(body, sizeof(body)) == -1);
  assert(now >= JUNO_HTTP_SERVER_IDLE_MS);
  juno_http_server_listener.queued = false;

  // A worker that stops serving closes the connection it kept open and gives its lease back, once.
  length = accept({"GET /last HTTP/1.1\r\n\r\n"}, false, body, sizeof(body));
  assert(length == 0);
  assert(juno_http_server_request_keep_alive);
  assert(juno_test_current_device == 1u);
  juno_http_server_disconnect();
  assert(juno_http_server_client(0).stopped);
  assert(!juno_http_server_request_keep_alive);
  assert(juno_test_current_device == 0u);
  assert(releases == 1);
  juno_http_server_disconnect();
  assert(releases == 1);
  // Ending the server closes its listener; ending it again, or an idle poll afterwards, touches nothing.
  juno_http_server_end();
  assert(juno_http_server_listener.ended);
  assert(juno_http_server_instance == nullptr);
  juno_http_server_end();
  juno_http_server_instance = &juno_http_server_listener;

#ifdef JUNO_TEST_HEADERS
  // A header is found whatever the case of its name, with the spaces around its value trimmed.
  uint8_t key[16] = {};
  length = accept({"GET /api/v1/mailbox/ HTTP/1.1\r\nHost: a\r\nmailbox-api-key:  1234567890 \r\n", "\r\n"}, true,
                  body, sizeof(body));
  assert(length == 0);
  assert(juno_http_server_header("Mailbox-API-Key", key, sizeof(key)) == 10);
  assert(std::memcmp(key, "1234567890", 10) == 0);
  // A value longer than the caller's buffer is cut to it.
  assert(juno_http_server_header("Mailbox-API-Key", key, 4) == 4);
  // A missing header, or a name that is only a prefix of one, reads as absent.
  assert(juno_http_server_header("Authorization", key, sizeof(key)) == -1);
  assert(juno_http_server_header("Mailbox-API", key, sizeof(key)) == -1);
  // The next request starts from its own headers.
  length = accept({"GET / HTTP/1.1\r\n\r\n"}, false, body, sizeof(body));
  assert(length == 0);
  assert(juno_http_server_header("Mailbox-API-Key", key, sizeof(key)) == -1);
#endif
}
