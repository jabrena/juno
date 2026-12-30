#ifndef JUNO_BRIDGE_UDP_CLIENT
#define JUNO_BRIDGE_UDP_CLIENT
// A UDP socket in Linux, with the calls of an Arduino UDP. The library's BridgeUDP keeps its number to itself, so the
// next program could not close it, and its read never ends when Linux stops answering.
class JunoBridgeUdp {
 public:
  explicit JunoBridgeUdp(uint32_t slot) : slot(slot) {
  }

  uint8_t begin(uint16_t port) {
    stop();
    if (!juno_bridge_start()) return 0;
    String everyAddress = "0.0.0.0";
    if (!Bridge.call("udp/connect", everyAddress, port).result(socket)) {
      socket = 0u;
      return 0;
    }
    juno_bridge_remember(slot, socket);
    return 1;
  }

  // Linux joins no group for the sketch, but the socket receives what is broadcast to its port.
  uint8_t beginMulticast(IPAddress, uint16_t port) {
    return begin(port);
  }

  void stop() {
    if (socket == 0u) return;
    String message;
    Bridge.call("udp/close", socket).result(message);
    juno_bridge_forget(slot);
    socket = 0u;
  }

  int beginPacket(IPAddress address, uint16_t port) {
    return beginPacket(address.toString().c_str(), port);
  }

  int beginPacket(const char* name, uint16_t port) {
    String host = name;
    bool begun = false;
    return socket != 0u && Bridge.call("udp/beginPacket", socket, host, port).result(begun) && begun ? 1 : 0;
  }

  // In pieces that fit the bridge's messages; Linux joins them into one datagram.
  size_t write(const uint8_t* payload, size_t length) {
    size_t written = 0u;
    while (written < length) {
      size_t chunk = length - written < PIECE_BYTES ? length - written : PIECE_BYTES;
      MsgPack::arr_t<uint8_t> piece;
      for (size_t index = 0u; index < chunk; index++) piece.push_back(payload[written + index]);
      size_t accepted = 0u;
      if (!Bridge.call("udp/write", socket, piece).result(accepted) || accepted == 0u) break;
      written += accepted;
    }
    return written;
  }

  int endPacket() {
    int sent = 0;
    return Bridge.call("udp/endPacket", socket).result(sent) ? 1 : 0;
  }

  // Waits in Linux for as long as it is told; zero would wait for ever. A new datagram replaces an unread one there.
  int parsePacket(uint32_t waitMillis = 1u) {
    if (socket == 0u) return 0;
    BridgeUdpMeta packet;
    if (!Bridge.call("udp/awaitPacket", socket, waitMillis).result(packet)) return 0;
    if (!source.fromString(packet.host)) source = IPAddress(0, 0, 0, 0);
    sourcePort = packet.port;
    return packet.size;
  }

  int read(uint8_t* target, size_t length) {
    size_t count = 0u;
    while (count < length) {
      size_t wanted = length - count < PIECE_BYTES ? length - count : PIECE_BYTES;
      MsgPack::arr_t<uint8_t> piece;
      if (!Bridge.call("udp/read", socket, wanted, 1u).result(piece) || piece.size() == 0u) break;
      for (size_t index = 0u; index < piece.size() && count < length; index++) target[count++] = piece[index];
    }
    return static_cast<int>(count);
  }

  // Asked only for the bytes a program had no room for, which the next datagram replaces in Linux: there are none here.
  int read() {
    return -1;
  }

  IPAddress remoteIP() {
    return source;
  }

  uint16_t remotePort() {
    return sourcePort;
  }

 private:
  // A byte of 0x80 or more takes two in the bridge's 256-byte messages.
  static constexpr size_t PIECE_BYTES = 112u;

  const uint32_t slot;
  uint32_t socket = 0u;  // The router counts from 1.
  IPAddress source;
  uint16_t sourcePort = 0u;
};
#endif
