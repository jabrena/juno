// Declarations-only stand-in for the Arduino_RouterBridge library, so the UNO Q's network shims can be syntax-checked
// offline. As in the library, connect() returns 0 for a connection.
#pragma once

#include <stddef.h>
#include <stdint.h>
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
