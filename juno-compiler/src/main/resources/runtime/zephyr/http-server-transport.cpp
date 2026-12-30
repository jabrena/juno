
// The listener lives in Linux, behind the router. Its tcp/accept answers only once a client connects, and since version
// 0.7.0 the router does nothing else for the board meanwhile, not even Serial. So a small Zephyr thread only asks for a
// client when one is sure to be there: first it opens and closes a connection of its own to the port. What it accepts is
// a client that came before, or its own connection, which has ended and is dropped.
using JunoHttpClient = JunoTcpClient;
static constexpr uint32_t JUNO_HTTP_SERVER_MAX_WORKERS = 1u;
static constexpr int32_t JUNO_HTTP_ACCEPT_PAUSE_MS = 100;
K_THREAD_STACK_DEFINE(juno_http_acceptor_stack, 4096);
static struct k_thread juno_http_acceptor_thread;

class JunoBridgeServer {
 public:
  bool begin(uint16_t listeningPort) {
    juno_bridge_start();
    port = listeningPort;
    String address = "0.0.0.0";
    if (!Bridge.call("tcp/listen", address, port).result(listener)) return false;
    juno_bridge_remember(JUNO_KEPT_LISTENER, listener);
    if (!threadStarted) {
      threadStarted = true;
      k_thread_create(&juno_http_acceptor_thread, juno_http_acceptor_stack,
          K_THREAD_STACK_SIZEOF(juno_http_acceptor_stack), acceptLoop, this, nullptr, nullptr,
          UPDATE_THREAD_PRIORITY, 0, K_NO_WAIT);
    }
    ownQueued = false;
    state = WAITING;
    return true;
  }

  // Whether a client is connected and waits for a worker.
  bool hasClient() const {
    return state == ACCEPTED;
  }

  // The client a worker answers.
  JunoHttpClient& client() {
    return *serving;
  }

  // Hands the waiting client over, with what it has sent already, and has the thread look for the next one. The two
  // objects change places: a copy would break the kernel lock inside.
  bool take() {
    if (state != ACCEPTED) return false;
    JunoHttpClient* served = serving;
    serving = waiting;
    waiting = served;
    state = WAITING;
    return true;
  }

  void end() {
    state = state == WAITING ? ENDING : state;
    while (state == ENDING) k_msleep(1);
    if (state == ACCEPTED) waiting->stop();
    state = IDLE;
    String message = "";
    Bridge.call("tcp/closeListener", listener).result(message);
    juno_bridge_forget(JUNO_KEPT_LISTENER);
  }

 private:
  enum State { IDLE, WAITING, ENDING, ACCEPTED };

  volatile State state = IDLE;
  bool threadStarted = false;
  bool ownQueued = false;
  uint16_t port = 0u;
  uint32_t listener = 0u;
  JunoHttpClient clients[JUNO_HTTP_SERVER_MAX_WORKERS + 1u];
  JunoHttpClient* serving = &clients[0];
  JunoHttpClient* waiting = &clients[1];

  static void acceptLoop(void* argument, void*, void*) {
    auto* server = static_cast<JunoBridgeServer*>(argument);
    while (true) {
      if (server->state == WAITING && server->accept()) {
        server->state = ACCEPTED;
      } else {
        if (server->state == ENDING) server->state = IDLE;
        k_msleep(JUNO_HTTP_ACCEPT_PAUSE_MS);
      }
      // A client waits here until a worker takes it.
      while (server->state == ACCEPTED) k_msleep(2);
    }
  }

  // Whether a client was in the queue. It leaves at most one connection of its own there, behind that client.
  bool accept() {
    if (!ownQueued && !queueOwn()) return false;
    uint32_t connection = 0u;
    if (!Bridge.call("tcp/accept", listener).result(connection)) return false;
    waiting->attach(connection);
    waiting->available();
    if (waiting->connected()) return true;
    waiting->stop();
    juno_bridge_close(connection);
    // Its own, or a client that has left: then its own is still queued, and the queue only holds one more.
    ownQueued = false;
    return false;
  }

  bool queueOwn() {
    String address = "127.0.0.1";
    uint32_t connection = 0u;
    if (!Bridge.call("tcp/connect", address, port).result(connection)) return false;
    juno_bridge_close(connection);
    ownQueued = true;
    return true;
  }
};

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
