
using JunoHttpClient = WiFiClient;
static constexpr uint32_t JUNO_HTTP_SERVER_MAX_WORKERS = 2u;
alignas(WiFiServer) static unsigned char juno_http_server_storage[sizeof(WiFiServer)];
static WiFiServer* juno_http_server_instance = nullptr;
static JunoHttpClient juno_http_server_clients[JUNO_HTTP_SERVER_MAX_WORKERS];

static JunoHttpClient& juno_http_server_client(uint32_t slot) {
  return juno_http_server_clients[slot < JUNO_HTTP_SERVER_MAX_WORKERS ? slot : 0u];
}

static void juno_http_server_begin_with_limit(int32_t port, int32_t backlog) {
  uint8_t maxClients = static_cast<uint8_t>(backlog < 1 ? 1 : backlog > 16 ? 16 : backlog);
  juno_http_server_instance = new (juno_http_server_storage)
      WiFiServer(static_cast<uint16_t>(port), maxClients);
  juno_http_server_instance->setNoDelay(true);
  juno_http_server_instance->begin();
}

extern "C" void juno_http_server_begin(int32_t port) {
  juno_http_server_begin_with_limit(port, 4);
}

extern "C" void juno_http_server_begin_with_backlog(int32_t port, int32_t backlog) {
  juno_http_server_begin_with_limit(port, backlog);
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

static void juno_http_server_transport_release(uint32_t) {
}

static void juno_http_server_transport_flush(uint32_t slot) {
  juno_http_server_client(slot).flush();
}
