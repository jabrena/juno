
using JunoHttpClient = WiFiClient;
alignas(WiFiServer) static unsigned char juno_http_server_storage[sizeof(WiFiServer)];
static WiFiServer* juno_http_server_instance = nullptr;
static JunoHttpClient juno_http_server_client;

extern "C" void juno_http_server_begin(int32_t port) {
  juno_http_server_instance = new (juno_http_server_storage) WiFiServer(static_cast<uint16_t>(port));
  juno_http_server_instance->begin();
}

// WiFiS3 exposes no backlog overload; the modem owns the listener queue and applies its platform default.
extern "C" void juno_http_server_begin_with_backlog(int32_t port, int32_t) {
  juno_http_server_begin(port);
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
  // WiFiS3's WiFiClient is a handle to the modem-side socket. Clear the static handle after every response so the next
  // available() call cannot reuse a closed client while the coprocessor is finishing its teardown.
  juno_http_server_client.stop();
  juno_http_server_client = JunoHttpClient();
}
