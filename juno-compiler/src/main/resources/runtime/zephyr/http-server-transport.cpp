// The listener lives in Linux, behind the router. Its tcp/accept answers only once a client connects, and waiting for
// that answer would hold every Juno thread, so a small Zephyr thread waits instead and Juno's threads look at what it
// has got.
using JunoHttpClient = JunoTcpClient;
static constexpr uint32_t JUNO_HTTP_SERVER_MAX_WORKERS = 1u;
K_THREAD_STACK_DEFINE(juno_http_acceptor_stack, 4096);
static struct k_thread juno_http_acceptor_thread;

class JunoBridgeServer {
 public:
  bool begin(uint16_t port) {
    juno_bridge_start();
    String address = "0.0.0.0";
    if (!Bridge.call("tcp/listen", address, port).result(listener)) return false;
    juno_bridge_remember_listener(listener);
    if (!threadStarted) {
      threadStarted = true;
      k_thread_create(&juno_http_acceptor_thread, juno_http_acceptor_stack,
          K_THREAD_STACK_SIZEOF(juno_http_acceptor_stack), acceptLoop, this, nullptr, nullptr,
          UPDATE_THREAD_PRIORITY, 0, K_NO_WAIT);
    }
    state = WAITING;
    return true;
  }

  // Whether a client is connected and waits for a worker.
  bool hasClient() const {
    return state == ACCEPTED;
  }

  // Hands the waiting client over and has the thread wait for the next one.
  bool take(JunoHttpClient& client) {
    if (state == FAILED) state = WAITING;
    if (state != ACCEPTED) return false;
    client.attach(connection);
    state = WAITING;
    return true;
  }

  // Closing the listener makes the accept under way fail, which leaves the thread idle for a later begin().
  void end() {
    String message = "";
    Bridge.call("tcp/closeListener", listener).result(message);
    juno_bridge_forget_listener();
    while (state == WAITING) k_msleep(1);
    if (state == ACCEPTED) Bridge.call("tcp/close", connection).result(message);
    state = IDLE;
  }

 private:
  enum State { IDLE, WAITING, ACCEPTED, FAILED };

  volatile State state = IDLE;
  bool threadStarted = false;
  uint32_t listener = 0u;
  uint32_t connection = 0u;

  static void acceptLoop(void* argument, void*, void*) {
    auto* server = static_cast<JunoBridgeServer*>(argument);
    while (true) {
      if (server->state == WAITING) {
        server->state = Bridge.call("tcp/accept", server->listener).result(server->connection) ? ACCEPTED : FAILED;
      }
      k_msleep(2);
    }
  }
};

static JunoBridgeServer juno_http_server_bridge;
static JunoBridgeServer* juno_http_server_instance = nullptr;
static JunoHttpClient juno_http_server_clients[JUNO_HTTP_SERVER_MAX_WORKERS];

static JunoHttpClient& juno_http_server_client(uint32_t slot) {
  return juno_http_server_clients[slot < JUNO_HTTP_SERVER_MAX_WORKERS ? slot : 0u];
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
  JunoHttpClient& client = juno_http_server_client(slot);
  return client.connected() || juno_http_server_instance->take(client);
}

static void juno_http_server_transport_release(uint32_t slot) {
  juno_http_server_client(slot).stop();
}

static bool juno_http_server_transport_flush(uint32_t) {
  return true;
}
