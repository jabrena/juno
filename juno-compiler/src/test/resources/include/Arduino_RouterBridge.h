// Declarations-only stand-in for the Arduino_RouterBridge library, so the UNO Q's network shims can be syntax-checked
// offline. As in the library, connect() returns 0 for a connection.
#pragma once

#include <stddef.h>
#include <stdint.h>
#include <deque>
#include <functional>
#include <vector>
#include "ArduinoBLE.h"
#include "WiFiUdp.h"

#define UPDATE_THREAD_PRIORITY 5

namespace MsgPack {
template <typename Element>
using arr_t = std::vector<Element>;
}

struct RpcCall {
  template <typename Result>
  bool result(Result&) { return true; }
};

class BridgeClass {
 public:
  bool begin() { return true; }
  operator bool() { return true; }
  template <typename... Args>
  RpcCall call(const char*, Args&&...) { return RpcCall(); }
};

inline BridgeClass Bridge;

class BridgeTCPClientBase {
 protected:
  uint32_t connection_id = 0;
  bool _connected = false;

 public:
  virtual ~BridgeTCPClientBase() = default;
  bool begin() { return true; }
  virtual int connect(IPAddress, uint16_t) { return 0; }
  virtual int connect(const char*, uint16_t) { return 0; }
  virtual size_t write(uint8_t) { return 1; }
  virtual size_t write(const uint8_t*, size_t size) { return size; }
  virtual int available() { return 0; }
  virtual int read() { return -1; }
  virtual int read(uint8_t*, size_t) { return 0; }
  virtual void flush() {}
  virtual void stop() {}
  virtual uint8_t connected() { return _connected; }
  void print(const char*) {}
  void print(int) {}
  void print(char) {}
};

template <size_t BufferSize>
class BridgeTCPClient : public BridgeTCPClientBase {
 public:
  explicit BridgeTCPClient(BridgeClass&) {}
};

struct BridgeUdpMeta {
  String host;
  uint16_t port = 0;
  uint16_t size = 0;
};

// The raw Bluetooth controller: a test answers what the shim sends by queueing packets.
namespace RouterBridge {
struct FakeHci {
  std::function<void(const uint8_t*, size_t)> onSend;
  std::deque<std::vector<uint8_t>> packets;
  bool available_ = true;
  bool opened = false;

  bool begin(const char*) { return opened = available_; }
  void end() { opened = false; }
  int send(const uint8_t* bytes, size_t length) {
    if (!opened) return -1;
    if (onSend) onSend(bytes, length);
    return static_cast<int>(length);
  }
  int recv(uint8_t* bytes, size_t capacity) {
    if (!opened) return -1;
    if (packets.empty()) return 0;
    std::vector<uint8_t> packet = packets.front();
    packets.pop_front();
    size_t count = packet.size() < capacity ? packet.size() : capacity;
    for (size_t i = 0; i < count; i++) bytes[i] = packet[i];
    return static_cast<int>(count);
  }
};
inline FakeHci HCI;
}
