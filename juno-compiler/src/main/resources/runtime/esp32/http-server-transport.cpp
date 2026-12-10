
using JunoHttpClient = WiFiClient;
alignas(WiFiServer) static unsigned char juno_http_server_storage[sizeof(WiFiServer)];
static WiFiServer* juno_http_server_instance = nullptr;
static JunoHttpClient juno_http_server_client;

static void juno_http_server_begin_with_limit(int32_t port, int32_t backlog) {
  uint8_t maxClients = static_cast<uint8_t>(backlog < 1 ? 1 : backlog > 16 ? 16 : backlog);
  juno_http_server_instance = new (juno_http_server_storage)
      WiFiServer(static_cast<uint16_t>(port), maxClients);
  juno_http_server_instance->begin();
}

extern "C" void juno_http_server_begin(int32_t port) {
  juno_http_server_begin_with_limit(port, 4);
}

extern "C" void juno_http_server_begin_with_backlog(int32_t port, int32_t backlog) {
  juno_http_server_begin_with_limit(port, backlog);
}

static bool juno_http_server_next_client() {
  if (juno_http_server_instance == nullptr) return false;
  if (juno_http_server_client && juno_http_server_client.connected()) return true;
  WiFiClient client = juno_http_server_instance->available();
  if (!client) return false;
  juno_http_server_client = client;
  return true;
}

static void juno_http_server_release() {
}
