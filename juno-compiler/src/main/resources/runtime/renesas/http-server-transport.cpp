
using JunoHttpClient = WiFiClient;
// WiFiS3 has no public socket-buffer or TCP_NODELAY tuning beyond the modem's defaults.
#define JUNO_HTTP_SERVER_RESPONSE_CAPACITY 512
static constexpr uint32_t JUNO_HTTP_SERVER_MAX_WORKERS = 1u;
alignas(WiFiServer) static unsigned char juno_http_server_storage[sizeof(WiFiServer)];
static WiFiServer* juno_http_server_instance = nullptr;
static JunoHttpClient juno_http_server_clients[JUNO_HTTP_SERVER_MAX_WORKERS];

static JunoHttpClient& juno_http_server_client(uint32_t slot) {
  return juno_http_server_clients[slot < JUNO_HTTP_SERVER_MAX_WORKERS ? slot : 0u];
}

extern "C" void juno_http_server_begin(int32_t port) {
  juno_http_server_instance = new (juno_http_server_storage) WiFiServer(static_cast<uint16_t>(port));
  juno_http_server_instance->begin();
}

// WiFiS3 exposes no backlog overload; the modem owns the listener queue and applies its platform default.
extern "C" void juno_http_server_begin_with_backlog(int32_t port, int32_t) {
  juno_http_server_begin(port);
}

static bool juno_http_server_next_client(uint32_t slot) {
  if (juno_http_server_instance == nullptr) return false;
  JunoHttpClient& client = juno_http_server_client(slot);
  if (client && client.connected()) return true;
  WiFiClient accepted = juno_http_server_instance->available();
  if (!accepted) return false;
  client = accepted;
  return true;
}

static void juno_http_server_transport_release(uint32_t slot) {
  // WiFiS3's WiFiClient is a handle to the modem-side socket. Clear the static handle after every response so the next
  // available() call cannot reuse a closed client while the coprocessor is finishing its teardown.
  JunoHttpClient& client = juno_http_server_client(slot);
  client.stop();
  client = JunoHttpClient();
}

static bool juno_http_server_transport_flush(uint32_t slot) {
  juno_http_server_client(slot).flush();
  return true;
}
