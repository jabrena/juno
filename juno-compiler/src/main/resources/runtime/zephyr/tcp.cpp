#ifndef JUNO_BRIDGE_TCP_CLIENT
#define JUNO_BRIDGE_TCP_CLIENT
// A read asks the router for as many bytes as this buffer has room for, and the reply must fit the bridge's 256-byte
// message: a byte of 0x80 or more takes two there, so 112 bytes and the header fit whatever the data is.
static constexpr size_t JUNO_BRIDGE_READ_BYTES = 112u;
// The same limit for one write.
static constexpr size_t JUNO_BRIDGE_WRITE_BYTES = 112u;

static void juno_bridge_close(uint32_t connection) {
  String message = "";
  if (connection != 0u) Bridge.call("tcp/close", connection).result(message);
}

// The bridge's client with the results and waits of an Arduino Client.
class JunoTcpClient : public BridgeTCPClient<JUNO_BRIDGE_READ_BYTES> {
 public:
  JunoTcpClient() : BridgeTCPClient<JUNO_BRIDGE_READ_BYTES>(Bridge) {
  }

  void stop() override {
    start();
    BridgeTCPClient<JUNO_BRIDGE_READ_BYTES>::stop();
    // The bridge's client counts as connected still when Linux no longer knew the connection.
    _connected = false;
    uint8_t unread;
    while (read(&unread, 1u) == 1) {
    }
  }

  // Asks Linux only once every buffered byte has been read: the bridge's client asks on each call, and a request read
  // one byte at a time would pay a round trip for each.
  int available() override {
    if (buffered == 0) buffered = BridgeTCPClient<JUNO_BRIDGE_READ_BYTES>::available();
    return buffered;
  }

  int read() override {
    uint8_t value;
    return read(&value, 1u) == 1 ? value : -1;
  }

  int read(uint8_t* target, size_t length) override {
    int count = BridgeTCPClient<JUNO_BRIDGE_READ_BYTES>::read(target, length);
    buffered = count < buffered ? buffered - count : 0;
    return count;
  }

  int connect(IPAddress address, uint16_t port) override {
    start();
    // The bridge's client returns 0 for a connection, an Arduino Client 1.
    return BridgeTCPClient<JUNO_BRIDGE_READ_BYTES>::connect(address, port) == 0 ? 1 : 0;
  }

  // Takes over a connection the router accepted for a server.
  void attach(uint32_t accepted) {
    start();
    connection_id = accepted;
    _connected = true;
  }

  using BridgeTCPClient<JUNO_BRIDGE_READ_BYTES>::write;

  size_t write(const uint8_t* payload, size_t length) override {
    size_t written = 0u;
    while (written < length) {
      size_t left = length - written;
      size_t chunk = left < JUNO_BRIDGE_WRITE_BYTES ? left : JUNO_BRIDGE_WRITE_BYTES;
      size_t accepted = BridgeTCPClient<JUNO_BRIDGE_READ_BYTES>::write(payload + written, chunk);
      if (accepted == 0u) break;
      written += accepted;
    }
    return written;
  }

  // The bridge would wait this long in Linux on every poll, even with data already buffered; the caller has a deadline
  // of its own.
  void setTimeout(uint32_t) {
  }

 private:
  bool started = false;
  int buffered = 0;

  void start() {
    if (started) return;
    started = true;
    juno_bridge_start();
    begin();
  }
};
#endif
