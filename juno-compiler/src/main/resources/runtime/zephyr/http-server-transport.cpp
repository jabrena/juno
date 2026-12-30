
using JunoHttpClient = JunoTcpClient;
static JunoBridgeServer juno_http_server_bridge;
static JunoBridgeServer* juno_http_server_instance = nullptr;

static JunoHttpClient& juno_http_server_client(uint32_t) {
  return juno_http_server_bridge.client();
}

extern "C" void juno_http_server_begin(int32_t port) {
  juno_http_server_instance = juno_http_server_bridge.begin(static_cast<uint16_t>(port))
      ? &juno_http_server_bridge : nullptr;
}

// Linux sizes the listener's queue itself.
extern "C" void juno_http_server_begin_with_backlog(int32_t port, int32_t) {
  juno_http_server_begin(port);
}

static bool juno_http_server_next_client(uint32_t slot) {
  if (juno_http_server_instance == nullptr) return false;
  return juno_http_server_client(slot).connected() || juno_http_server_instance->take();
}

static void juno_http_server_transport_release(uint32_t slot) {
  juno_http_server_client(slot).stop();
}

static bool juno_http_server_transport_flush(uint32_t) {
  return true;
}
