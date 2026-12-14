#include <errno.h>
#include <lwip/sockets.h>

using JunoHttpClient = WiFiClient;
// WiFiClient::write waits in select() for room in the socket, up to a second at a time and ten times a call, and a
// connection the peer has torn down never shows as writable: one write to a client that had gone took 80 s, holding the
// runtime lock, so every other thread stopped with it (#635). Writes here never wait; the shared response code waits
// between them instead, outside the lock, and gives up once the client has taken nothing for this long.
#define JUNO_HTTP_SERVER_WRITE_STALL_MS 5000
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

static bool juno_http_server_transport_connected(JunoHttpClient& client);

static bool juno_http_server_next_client(uint32_t slot) {
  if (juno_http_server_instance == nullptr) return false;
  JunoHttpClient& client = juno_http_server_client(slot);
  if (juno_http_server_transport_connected(client)) return true;
  WiFiClient accepted = juno_http_server_instance->available();
  // Judged by its socket rather than by WiFiClient's bool, which is connected(): letting `accepted` go closes the
  // connection with its request unread, which resets it.
  if (accepted.fd() < 0) return false;
  client = accepted;
  return true;
}

static void juno_http_server_transport_release(uint32_t) {
}

// Whether the bytes written so far have left: WiFiClient keeps none back, so they have.
static bool juno_http_server_transport_flush(uint32_t slot) {
  juno_http_server_client(slot).flush();
  return true;
}

// WiFiClient::connected() cannot be relied on here. The Arduino core 2.0.x (the Nano ESP32's) reads with a length of 0,
// which succeeds without setting errno, and then judges the connection by whatever errno the task last left: after a
// client hung up, the ENOTCONN its connection left behind made the next client, already queued, count as disconnected
// the moment it was accepted, and it was closed unread, which reset it (#635). The 3.x core peeks a byte instead, but
// counts a client that has closed its end as still connected. So the transport asks the socket itself, and leaves
// errno as it found it for any library code that still reads it.
struct JunoErrnoKeeper {
  int saved = errno;
  ~JunoErrnoKeeper() { errno = saved; }
};

// The bytes the socket took, 0 while its send buffer is full, or -1 once the connection is gone.
static int32_t juno_http_server_transport_write(JunoHttpClient& client, const uint8_t* payload, size_t length) {
  int socket = client.fd();
  if (socket < 0) return -1;
  JunoErrnoKeeper keeper;
  int sent = send(socket, payload, length, MSG_DONTWAIT);
  if (sent >= 0) return sent;
  return errno == EAGAIN || errno == EWOULDBLOCK ? 0 : -1;
}

// Whether the client has finished sending: lwIP reports its FIN as a read of 0 bytes once, and as ENOTCONN after that;
// a reset reads as ECONNRESET. Bytes still waiting to be read (a pipelined request) mean it has not.
static bool juno_http_server_transport_peer_closed(JunoHttpClient& client) {
  int socket = client.fd();
  if (socket < 0) return true;
  JunoErrnoKeeper keeper;
  uint8_t next;
  int peeked = recv(socket, &next, 1, MSG_PEEK | MSG_DONTWAIT);
  if (peeked >= 0) return peeked == 0;
  switch (errno) {
    case ENOTCONN:
    case EPIPE:
    case ECONNRESET:
    case ECONNREFUSED:
    case ECONNABORTED:
      return true;
    default:
      return false;
  }
}

// Connected while the socket is open and the client has not closed it, or has closed it with bytes still to be read.
// The request reader asks only once the client's own buffer is empty, so a request sent just before closing is read.
static bool juno_http_server_transport_connected(JunoHttpClient& client) {
  return client.fd() >= 0 && !juno_http_server_transport_peer_closed(client);
}
