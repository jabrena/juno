// ---- HTTP and HTTPS connections: Linux finds the host, connects and, for HTTPS, does the TLS handshake and checks the
// certificate. The router answers only when that is over, up to two minutes for a host that does not reply, and waiting
// for it would hold every Juno thread. So small Zephyr threads wait instead, one for each request that may be in flight.
static constexpr uint32_t JUNO_BRIDGE_CONNECTORS = 2u;
static constexpr unsigned long JUNO_BRIDGE_CONNECT_MS = 15000;

enum JunoBridgeConnectState : uint32_t {
  JUNO_CONNECT_FREE,
  JUNO_CONNECT_CLAIMED,
  JUNO_CONNECT_WANTED,
  JUNO_CONNECT_DONE,
  JUNO_CONNECT_ABANDONED  // The request gave up: its connection is closed as soon as Linux has it.
};

// Static, and with a copy of the host: a waiting Juno thread's stack is moved away while the others run.
struct JunoBridgeConnector {
  volatile uint32_t state;
  char host[254];
  uint16_t port;
  bool secure;
  const char* trust;
  uint32_t connection;  // 0 when the connection failed; the router counts from 1.

  bool change(uint32_t from, uint32_t to) {
    return __atomic_compare_exchange_n(&state, &from, to, false, __ATOMIC_SEQ_CST, __ATOMIC_SEQ_CST);
  }
};

static JunoBridgeConnector juno_bridge_connectors[JUNO_BRIDGE_CONNECTORS];
K_THREAD_STACK_ARRAY_DEFINE(juno_bridge_connector_stacks, JUNO_BRIDGE_CONNECTORS, 4096);
static struct k_thread juno_bridge_connector_threads[JUNO_BRIDGE_CONNECTORS];
static bool juno_bridge_connectors_started = false;

static uint32_t juno_bridge_open(const JunoBridgeConnector& wanted) {
  String host = wanted.host;
  uint32_t connection = 0u;
  bool connected;
  if (wanted.secure) {
    // Without a certificate of the program's own, Linux checks the server against its system roots.
    String trust = wanted.trust == nullptr ? "" : wanted.trust;
    connected = Bridge.call("tcp/connectSSL", host, wanted.port, trust).result(connection);
  } else {
    connected = Bridge.call("tcp/connect", host, wanted.port).result(connection);
  }
  return connected ? connection : 0u;
}

static void juno_bridge_close(uint32_t connection) {
  String message = "";
  if (connection != 0u) Bridge.call("tcp/close", connection).result(message);
}

static void juno_bridge_connector_loop(void* argument, void*, void*) {
  auto* connector = static_cast<JunoBridgeConnector*>(argument);
  while (true) {
    if (connector->state == JUNO_CONNECT_WANTED) {
      connector->connection = juno_bridge_open(*connector);
      if (!connector->change(JUNO_CONNECT_WANTED, JUNO_CONNECT_DONE)) {
        juno_bridge_close(connector->connection);
        connector->state = JUNO_CONNECT_FREE;
      }
    }
    k_msleep(2);
  }
}

static void juno_bridge_start_connectors() {
  if (juno_bridge_connectors_started) return;
  juno_bridge_connectors_started = true;
  for (uint32_t index = 0u; index < JUNO_BRIDGE_CONNECTORS; index++) {
    k_thread_create(&juno_bridge_connector_threads[index], juno_bridge_connector_stacks[index],
        K_THREAD_STACK_SIZEOF(juno_bridge_connector_stacks[index]), juno_bridge_connector_loop,
        &juno_bridge_connectors[index], nullptr, nullptr, UPDATE_THREAD_PRIORITY, 0, K_NO_WAIT);
  }
}

template <bool Secure>
class JunoBridgeWebClient : public JunoTcpClient {
 public:
  using JunoTcpClient::connect;

  int connect(const char* host, uint16_t port) override {
    if (strlen(host) >= sizeof(connector->host) || !juno_bridge_start()) return 0;
    juno_bridge_start_connectors();
    const unsigned long started = millis();
    while (!claim()) {
      if (millis() - started >= JUNO_BRIDGE_CONNECT_MS) return 0;
      juno_io_wait(1);
    }
    strcpy(connector->host, host);
    connector->port = port;
    connector->secure = Secure;
    connector->trust = trust;
    connector->state = JUNO_CONNECT_WANTED;
    while (connector->state == JUNO_CONNECT_WANTED) {
      if (millis() - started >= JUNO_BRIDGE_CONNECT_MS) {
        giveUp();
        return 0;
      }
      juno_io_wait(1);
      if (connector == nullptr) return 0;  // Another thread stopped this client meanwhile.
    }
    uint32_t connection = connector->connection;
    connector->state = JUNO_CONNECT_FREE;
    connector = nullptr;
    if (connection == 0u) return 0;
    attach(connection);
    return 1;
  }

  void stop() override {
    giveUp();
    JunoTcpClient::stop();
  }

  // The certificates, in PEM, that replace Linux's roots; null keeps those.
  void setCACert(const char* certificates) {
    trust = certificates;
  }

 private:
  JunoBridgeConnector* connector = nullptr;
  const char* trust = nullptr;

  bool claim() {
    for (JunoBridgeConnector& candidate : juno_bridge_connectors) {
      if (candidate.change(JUNO_CONNECT_FREE, JUNO_CONNECT_CLAIMED)) {
        connector = &candidate;
        return true;
      }
    }
    return false;
  }

  void giveUp() {
    if (connector == nullptr) return;
    if (!connector->change(JUNO_CONNECT_WANTED, JUNO_CONNECT_ABANDONED)) {
      if (connector->state == JUNO_CONNECT_DONE) juno_bridge_close(connector->connection);
      connector->state = JUNO_CONNECT_FREE;
    }
    connector = nullptr;
  }
};

using JunoBridgeHttpClient = JunoBridgeWebClient<false>;
using JunoBridgeHttpsClient = JunoBridgeWebClient<true>;
