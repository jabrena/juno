#include <cassert>
#include <cerrno>
#include <csignal>
#include <cstdint>
#include <cstring>
#include <arpa/inet.h>
#include <fcntl.h>
#include <netinet/in.h>
#include <new>
#include <sys/socket.h>
#include <unistd.h>

// Just enough of the ESP32 WiFi library for the transport: a client is a socket descriptor, as lwIP's are.
struct WiFiClient {
  int socket = -1;
  int fd() const { return socket; }
  // The transport must never ask these: on the Arduino core 2.0.x they read a stale errno.
  bool connected() { assert(false); return false; }
  explicit operator bool() const { assert(false); return false; }
  void flush() {}
  void stop() {}
};

// The listener hands out the connection queued on it, once.
static int queuedSocket = -1;
struct WiFiServer {
  WiFiServer(uint16_t, uint8_t) {}
  void setNoDelay(bool) {}
  void begin() {}
  WiFiClient available() {
    WiFiClient accepted;
    accepted.socket = queuedSocket;
    queuedSocket = -1;
    return accepted;
  }
};

// ESP32_HTTP_SERVER_TRANSPORT

int main() {
  std::signal(SIGPIPE, SIG_IGN);
  // A loopback TCP connection: the board's end is the accepted socket, as the server's client is.
  int listener = socket(AF_INET, SOCK_STREAM, 0);
  sockaddr_in address = {};
  address.sin_family = AF_INET;
  address.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
  assert(bind(listener, reinterpret_cast<sockaddr*>(&address), sizeof(address)) == 0);
  assert(listen(listener, 1) == 0);
  socklen_t addressLength = sizeof(address);
  assert(getsockname(listener, reinterpret_cast<sockaddr*>(&address), &addressLength) == 0);
  // Small fixed buffers, as lwIP's are: the host would otherwise grow them as the test fills them.
  int small = 8192;
  int peer = socket(AF_INET, SOCK_STREAM, 0);
  assert(setsockopt(peer, SOL_SOCKET, SO_RCVBUF, &small, sizeof(small)) == 0);
  assert(connect(peer, reinterpret_cast<sockaddr*>(&address), sizeof(address)) == 0);
  WiFiClient client;
  client.socket = accept(listener, nullptr, nullptr);
  assert(client.socket >= 0);
  assert(setsockopt(client.socket, SOL_SOCKET, SO_SNDBUF, &small, sizeof(small)) == 0);
  // lwIP's send() honours MSG_DONTWAIT; macOS's ignores it on TCP, so the host socket is made non-blocking instead.
  assert(fcntl(client.socket, F_SETFL, fcntl(client.socket, F_GETFL) | O_NONBLOCK) == 0);
  close(listener);

  // An open connection with nothing to read has not been closed, and a write hands its bytes over at once.
  assert(!juno_http_server_transport_peer_closed(client));
  assert(juno_http_server_transport_connected(client));
  const uint8_t event[] = {'d', 'a', 't', 'a', '\n', '\n'};
  assert(juno_http_server_transport_write(client, event, sizeof(event)) == static_cast<int32_t>(sizeof(event)));

  // A client that stops reading fills the socket: the write takes what fits, then 0, and never waits for room.
  uint8_t block[4096];
  std::memset(block, 'x', sizeof(block));
  int32_t taken;
  do {
    taken = juno_http_server_transport_write(client, block, sizeof(block));
    assert(taken >= 0);
  } while (taken > 0);
  assert(juno_http_server_transport_write(client, block, sizeof(block)) == 0);

  // A pipelined request waiting to be read means the client is still there.
  const uint8_t request[] = {'G', 'E', 'T'};
  assert(write(peer, request, sizeof(request)) == static_cast<ssize_t>(sizeof(request)));
  usleep(50000);
  assert(!juno_http_server_transport_peer_closed(client));

  // Whatever errno the task last left, as the Arduino core 2.0.x's connected() would read it, the socket decides.
  errno = ENOTCONN;
  assert(juno_http_server_transport_connected(client));
  assert(errno == ENOTCONN);
  uint8_t drained[sizeof(request)];
  assert(recv(client.socket, drained, sizeof(drained), 0) == static_cast<ssize_t>(sizeof(drained)));

  // A client that has closed its end has finished, even before writes to it start failing.
  assert(shutdown(peer, SHUT_WR) == 0);
  usleep(50000);
  assert(juno_http_server_transport_peer_closed(client));
  assert(!juno_http_server_transport_connected(client));

  // Its unread bytes make the close a reset, after which a write fails instead of being retried.
  close(peer);
  usleep(50000);
  assert(juno_http_server_transport_peer_closed(client));
  assert(juno_http_server_transport_write(client, event, sizeof(event)) == -1);

  // Neither call leaves its errno behind: a core whose connected() reads errno stale would take it as a disconnect.
  errno = 0;
  assert(juno_http_server_transport_peer_closed(client));
  assert(juno_http_server_transport_write(client, event, sizeof(event)) == -1);
  assert(errno == 0);

  // A worker whose client has gone takes the next queued one, whatever errno its last client left behind.
  juno_http_server_begin(80);
  assert(!juno_http_server_next_client(0));
  int queuedPair[2];
  assert(socketpair(AF_UNIX, SOCK_STREAM, 0, queuedPair) == 0);
  queuedSocket = queuedPair[0];
  errno = ENOTCONN;
  assert(juno_http_server_next_client(0));
  assert(juno_http_server_client(0).fd() == queuedPair[0]);
  // ...and keeps serving it while it is open.
  assert(juno_http_server_next_client(0));
  assert(juno_http_server_client(0).fd() == queuedPair[0]);
  close(queuedPair[1]);
  close(queuedPair[0]);

  // A client with no socket is gone.
  close(client.socket);
  WiFiClient none;
  assert(juno_http_server_transport_peer_closed(none));
  assert(!juno_http_server_transport_connected(none));
  assert(juno_http_server_transport_write(none, event, sizeof(event)) == -1);
  return 0;
}
