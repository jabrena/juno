// The host of a Bluetooth LE input device (HID over GATT), behind NativeBluetoothHidHost, on the UNO Q. Its radio
// belongs to Linux, whose router hands over the raw controller one packet at a time, so this is a small host of its own:
// ArduinoBLE cannot start a pairing, which input devices ask for. It finds a device by its name, connects, pairs without
// a passkey, and subscribes to every input report. Linux has no Bluetooth between connect and disconnect.
static const int JUNO_BLE_HID_HOST_QUEUE = 32;
static const int JUNO_BLE_HID_HOST_BYTES = 21;
static const int JUNO_BLE_HID_HOST_REPORTS = 12;
static const int JUNO_BLE_HID_HOST_NAME_BYTES = 32;
static const int JUNO_BLE_HID_HOST_MESSAGE_BYTES = 128;
static const uint32_t JUNO_BLE_HID_HOST_COMMAND_MILLIS = 2000u;
static const uint32_t JUNO_BLE_HID_HOST_REPLY_MILLIS = 5000u;
static const uint32_t JUNO_BLE_HID_HOST_SCAN_MILLIS = 3000u;
// How long isConnected() may answer from the last packets before it asks the radio again.
static const uint32_t JUNO_BLE_HID_HOST_FRESH_MILLIS = 50u;

static const uint16_t JUNO_L2CAP_ATT = 4u;
static const uint16_t JUNO_L2CAP_SIGNALING = 5u;
static const uint16_t JUNO_L2CAP_SMP = 6u;

struct JunoBleHidHostReport {
  uint8_t bytes[JUNO_BLE_HID_HOST_BYTES];
  uint8_t length;
};
static JunoBleHidHostReport juno_ble_hid_host_queue[JUNO_BLE_HID_HOST_QUEUE];
static int32_t juno_ble_hid_host_head = 0;
static int32_t juno_ble_hid_host_count = 0;

// Each subscribed characteristic's handle and the report identifier from its Report Reference descriptor.
static uint16_t juno_ble_hid_host_handles[JUNO_BLE_HID_HOST_REPORTS];
static uint8_t juno_ble_hid_host_ids[JUNO_BLE_HID_HOST_REPORTS];
static int32_t juno_ble_hid_host_reports = 0;

static char juno_ble_hid_host_name[JUNO_BLE_HID_HOST_NAME_BYTES];
static bool juno_ble_hid_host_opened = false;
static uint32_t juno_ble_hid_host_pumped = 0u;

// The controller's answer to the last command, and the connection its events describe.
struct JunoBleHidHostLink {
  uint16_t command;
  int32_t commandStatus;
  uint8_t commandResult[16];
  bool found;
  uint8_t peerType;
  uint8_t peer[6];
  int32_t connectStatus;
  bool connected;
  uint16_t handle;
  int32_t encryptStatus;
  bool updateWanted;
  uint8_t update[8];
};
static JunoBleHidHostLink juno_ble_hid_host_link;

// One L2CAP message being put together, and the last ATT response and pairing message.
struct JunoBleHidHostMessage {
  uint8_t bytes[JUNO_BLE_HID_HOST_MESSAGE_BYTES];
  int32_t length;
};
static JunoBleHidHostMessage juno_ble_hid_host_incoming;
static JunoBleHidHostMessage juno_ble_hid_host_response;
static JunoBleHidHostMessage juno_ble_hid_host_pairing;

static uint16_t juno_ble_hid_host_u16(const uint8_t* bytes) {
  return static_cast<uint16_t>(bytes[0] | bytes[1] << 8);
}

static void juno_ble_hid_host_put_u16(uint8_t* bytes, uint16_t value) {
  bytes[0] = static_cast<uint8_t>(value);
  bytes[1] = static_cast<uint8_t>(value >> 8);
}

static void juno_ble_hid_host_keep(JunoBleHidHostMessage& message, const uint8_t* bytes, int32_t length) {
  message.length = length < JUNO_BLE_HID_HOST_MESSAGE_BYTES ? length : JUNO_BLE_HID_HOST_MESSAGE_BYTES;
  memcpy(message.bytes, bytes, message.length);
}

// A message of at most 23 bytes, which every controller sends as one packet.
static void juno_ble_hid_host_send(uint16_t channel, const uint8_t* payload, uint8_t length) {
  uint8_t packet[9 + 23];
  packet[0] = 0x02;
  juno_ble_hid_host_put_u16(packet + 1, juno_ble_hid_host_link.handle);
  juno_ble_hid_host_put_u16(packet + 3, static_cast<uint16_t>(length + 4u));
  juno_ble_hid_host_put_u16(packet + 5, length);
  juno_ble_hid_host_put_u16(packet + 7, channel);
  memcpy(packet + 9, payload, length);
  RouterBridge::HCI.send(packet, 9u + length);
}

static void juno_ble_hid_host_send_command(uint16_t command, const uint8_t* parameters, uint8_t length) {
  uint8_t packet[4 + 32];
  packet[0] = 0x01;
  juno_ble_hid_host_put_u16(packet + 1, command);
  packet[3] = length;
  if (length > 0u) memcpy(packet + 4, parameters, length);
  RouterBridge::HCI.send(packet, 4u + length);
}

static void juno_ble_hid_host_on_report(uint16_t handle, const uint8_t* data, int32_t length) {
  int32_t report = 0;
  while (report < juno_ble_hid_host_reports && juno_ble_hid_host_handles[report] != handle) report++;
  if (report == juno_ble_hid_host_reports || juno_ble_hid_host_count == JUNO_BLE_HID_HOST_QUEUE) return;
  JunoBleHidHostReport& queued =
      juno_ble_hid_host_queue[(juno_ble_hid_host_head + juno_ble_hid_host_count) % JUNO_BLE_HID_HOST_QUEUE];
  int32_t kept = length < JUNO_BLE_HID_HOST_BYTES - 1 ? length : JUNO_BLE_HID_HOST_BYTES - 1;
  queued.bytes[0] = juno_ble_hid_host_ids[report];
  memcpy(queued.bytes + 1, data, kept);
  queued.length = static_cast<uint8_t>(kept + 1);
  juno_ble_hid_host_count++;
}

static void juno_ble_hid_host_on_att(const uint8_t* message, int32_t length) {
  uint8_t operation = message[0];
  if (operation == 0x1B || operation == 0x1D) {
    if (length >= 3) juno_ble_hid_host_on_report(juno_ble_hid_host_u16(message + 1), message + 3, length - 3);
    const uint8_t confirmation = 0x1E;
    if (operation == 0x1D) juno_ble_hid_host_send(JUNO_L2CAP_ATT, &confirmation, 1u);
  } else if ((operation & 1u) != 0u) {
    juno_ble_hid_host_keep(juno_ble_hid_host_response, message, length);
  } else if (operation == 0x02) {
    const uint8_t transfer[3] = {0x03, 23, 0};
    juno_ble_hid_host_send(JUNO_L2CAP_ATT, transfer, 3u);
  } else if ((operation & 0x40u) == 0u && operation != 0x1E) {
    // The device may ask for this side's attributes; it has none.
    const uint8_t refusal[5] = {0x01, operation, 0, 0, 0x06};
    juno_ble_hid_host_send(JUNO_L2CAP_ATT, refusal, 5u);
  }
}

static void juno_ble_hid_host_on_signaling(const uint8_t* message, int32_t length) {
  if (message[0] != 0x12 || length < 12) return;
  const uint8_t accepted[6] = {0x13, message[1], 2, 0, 0, 0};
  juno_ble_hid_host_send(JUNO_L2CAP_SIGNALING, accepted, 6u);
  memcpy(juno_ble_hid_host_link.update, message + 4, 8);
  juno_ble_hid_host_link.updateWanted = true;
}

static void juno_ble_hid_host_on_data(const uint8_t* packet, int32_t length) {
  JunoBleHidHostMessage& incoming = juno_ble_hid_host_incoming;
  if (length < 5) return;
  // The packet boundary flag: 1 continues the message before.
  if ((packet[2] >> 4 & 3) != 1) incoming.length = 0;
  int32_t kept = length - 5;
  if (kept > JUNO_BLE_HID_HOST_MESSAGE_BYTES - incoming.length) kept = JUNO_BLE_HID_HOST_MESSAGE_BYTES - incoming.length;
  memcpy(incoming.bytes + incoming.length, packet + 5, kept);
  incoming.length += kept;
  if (incoming.length < 5) return;
  int32_t size = juno_ble_hid_host_u16(incoming.bytes);
  if (size == 0 || incoming.length < size + 4) return;
  incoming.length = 0;
  uint16_t channel = juno_ble_hid_host_u16(incoming.bytes + 2);
  if (channel == JUNO_L2CAP_ATT) {
    juno_ble_hid_host_on_att(incoming.bytes + 4, size);
  } else if (channel == JUNO_L2CAP_SIGNALING) {
    juno_ble_hid_host_on_signaling(incoming.bytes + 4, size);
  } else if (channel == JUNO_L2CAP_SMP && incoming.bytes[4] <= 0x05) {
    // Later messages hand over keys for a next connection; this host pairs anew each time.
    juno_ble_hid_host_keep(juno_ble_hid_host_pairing, incoming.bytes + 4, size);
  }
}

static void juno_ble_hid_host_on_advertisement(const uint8_t* report, int32_t length) {
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  // Type, address type, address, data length, data, signal strength.
  if (link.found || length < 9 || length < 9 + report[8]) return;
  const uint8_t* data = report + 9;
  int32_t nameLength = static_cast<int32_t>(strlen(juno_ble_hid_host_name));
  for (int32_t i = 0; i + 1 < report[8] && data[i] != 0u; i += data[i] + 1) {
    bool name = data[i + 1] == 0x08 || data[i + 1] == 0x09;
    if (name && data[i] == nameLength + 1 && i + 2 + nameLength <= report[8]
        && memcmp(data + i + 2, juno_ble_hid_host_name, nameLength) == 0) {
      link.peerType = report[1];
      memcpy(link.peer, report + 2, 6);
      link.found = true;
      return;
    }
  }
}

static void juno_ble_hid_host_on_event(const uint8_t* packet, int32_t length) {
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  const uint8_t* event = packet + 3;
  int32_t size = length - 3;
  if (packet[1] == 0x0E && size >= 4) {
    int32_t result = size - 4 < 16 ? size - 4 : 16;
    memcpy(link.commandResult, event + 4, result);
    link.commandStatus = event[3];
    link.command = juno_ble_hid_host_u16(event + 1);
  } else if (packet[1] == 0x0F && size >= 4) {
    link.commandStatus = event[0];
    link.command = juno_ble_hid_host_u16(event + 2);
  } else if (packet[1] == 0x05 && size >= 3 && juno_ble_hid_host_u16(event + 1) == link.handle) {
    link.connected = false;
  } else if (packet[1] == 0x08 && size >= 4) {
    link.encryptStatus = event[0] == 0u && event[3] == 0u ? 0xFF : event[0];
  } else if (packet[1] == 0x3E && size >= 5 && event[0] == 0x01) {
    link.handle = static_cast<uint16_t>(juno_ble_hid_host_u16(event + 2) & 0x0FFFu);
    link.connected = event[1] == 0u;
    link.connectStatus = event[1];
  } else if (packet[1] == 0x3E && size >= 2 && event[0] == 0x02) {
    juno_ble_hid_host_on_advertisement(event + 2, size - 2);
  }
}

// Takes one packet from the radio, if one is waiting: a round trip through Linux of some 10 ms either way.
static bool juno_ble_hid_host_pump() {
  uint8_t packet[258];
  juno_ble_hid_host_pumped = millis();
  int length = RouterBridge::HCI.recv(packet, sizeof(packet));
  if (length < 4) return false;
  if (packet[0] == 0x04) {
    juno_ble_hid_host_on_event(packet, length);
  } else if (packet[0] == 0x02) {
    juno_ble_hid_host_on_data(packet, length);
  }
  return true;
}

// Whether the controller accepted a command.
static bool juno_ble_hid_host_command(uint16_t command, const uint8_t* parameters, uint8_t length) {
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  link.command = 0u;
  juno_ble_hid_host_send_command(command, parameters, length);
  uint32_t started = millis();
  while (link.command != command && millis() - started < JUNO_BLE_HID_HOST_COMMAND_MILLIS) juno_ble_hid_host_pump();
  return link.command == command && link.commandStatus == 0;
}

static bool juno_ble_hid_host_expired(uint32_t started, int32_t timeoutMillis) {
  return timeoutMillis > 0 && millis() - started >= static_cast<uint32_t>(timeoutMillis);
}

static void juno_ble_hid_host_close() {
  if (!juno_ble_hid_host_opened) return;
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  if (link.connected) {
    uint8_t parameters[3] = {0, 0, 0x13};
    juno_ble_hid_host_put_u16(parameters, link.handle);
    juno_ble_hid_host_command(0x0406, parameters, 3u);
    uint32_t started = millis();
    while (link.connected && millis() - started < JUNO_BLE_HID_HOST_COMMAND_MILLIS) juno_ble_hid_host_pump();
    link.connected = false;
  }
  RouterBridge::HCI.end();
  juno_ble_hid_host_opened = false;
}

static bool juno_ble_hid_host_open_radio() {
  if (!juno_ble_hid_host_opened) {
    if (!juno_bridge_start()) return false;
    RouterBridge::HCI.begin("hci0");
    // Its own result is not set when Linux refuses; a closed radio takes no data.
    uint8_t packet[258];
    if (RouterBridge::HCI.recv(packet, sizeof(packet)) < 0) return false;
    juno_ble_hid_host_opened = true;
  }
  memset(&juno_ble_hid_host_link, 0, sizeof(juno_ble_hid_host_link));
  juno_ble_hid_host_incoming.length = 0;
  // Every event a connection needs, and the LE ones.
  const uint8_t events[8] = {0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0x1F, 0xFF, 0x3F};
  return juno_ble_hid_host_command(0x0C03, nullptr, 0u) && juno_ble_hid_host_command(0x0C01, events, 8u);
}

static bool juno_ble_hid_host_scan(bool enabled) {
  // The controller leaves repeated advertisements out: each packet takes some 10 ms to fetch, and in a busy room more
  // than that arrive.
  const uint8_t parameters[2] = {enabled ? uint8_t(1) : uint8_t(0), 1};
  return juno_ble_hid_host_command(0x200C, parameters, 2u);
}

static bool juno_ble_hid_host_find(uint32_t started, int32_t timeoutMillis) {
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  link.found = false;
  // An active scan, 30 ms in every 60 ms: a device may tell its name only when asked.
  const uint8_t parameters[7] = {1, 0x60, 0, 0x30, 0, 0, 0};
  if (!juno_ble_hid_host_command(0x200B, parameters, 7u)) return false;
  while (!link.found && !juno_ble_hid_host_expired(started, timeoutMillis)) {
    // Scanning again now and then makes the controller report again what it has already reported.
    if (!juno_ble_hid_host_scan(true)) return false;
    uint32_t round = millis();
    while (!link.found && millis() - round < JUNO_BLE_HID_HOST_SCAN_MILLIS
        && !juno_ble_hid_host_expired(started, timeoutMillis)) {
      juno_ble_hid_host_pump();
    }
    if (!juno_ble_hid_host_scan(false)) return false;
  }
  return link.found;
}

static bool juno_ble_hid_host_connect_found() {
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  // Interval 20 to 30 ms, no latency, lost after 4 s.
  uint8_t parameters[25] = {0x60, 0, 0x60, 0, 0, link.peerType, 0, 0, 0, 0, 0, 0, 0,
      0x10, 0, 0x18, 0, 0, 0, 0x90, 0x01, 0, 0, 0, 0};
  memcpy(parameters + 6, link.peer, 6);
  link.connectStatus = -1;
  juno_ble_hid_host_incoming.length = 0;
  if (!juno_ble_hid_host_command(0x200D, parameters, 25u)) return false;
  uint32_t started = millis();
  while (link.connectStatus < 0 && millis() - started < JUNO_BLE_HID_HOST_REPLY_MILLIS) juno_ble_hid_host_pump();
  if (link.connectStatus < 0) {
    juno_ble_hid_host_command(0x200E, nullptr, 0u);
    started = millis();
    while (link.connectStatus < 0 && millis() - started < JUNO_BLE_HID_HOST_COMMAND_MILLIS) juno_ble_hid_host_pump();
  }
  return link.connected;
}

// AES-128 in the controller: every value has its least significant byte first, as Bluetooth sends them.
static bool juno_ble_hid_host_encrypt(const uint8_t* key, const uint8_t* plain, uint8_t* encrypted) {
  uint8_t parameters[32];
  memcpy(parameters, key, 16);
  memcpy(parameters + 16, plain, 16);
  if (!juno_ble_hid_host_command(0x2017, parameters, 32u)) return false;
  memcpy(encrypted, juno_ble_hid_host_link.commandResult, 16);
  return true;
}

static bool juno_ble_hid_host_random(uint8_t* bytes) {
  for (int32_t i = 0; i < 16; i += 8) {
    if (!juno_ble_hid_host_command(0x2018, nullptr, 0u)) return false;
    memcpy(bytes + i, juno_ble_hid_host_link.commandResult, 8);
  }
  return true;
}

// The pairing's confirm value, c1: both sides prove they chose their random number before seeing the other's. The
// temporary key is zero, because a device without a display or keys has no passkey to share.
static bool juno_ble_hid_host_confirm(const uint8_t* random, const uint8_t* request, const uint8_t* response,
    const uint8_t* own, uint8_t* confirm) {
  const JunoBleHidHostLink& link = juno_ble_hid_host_link;
  const uint8_t key[16] = {};
  uint8_t first[16];
  first[0] = 0u;
  first[1] = link.peerType;
  memcpy(first + 2, request, 7);
  memcpy(first + 9, response, 7);
  uint8_t second[16] = {};
  memcpy(second, link.peer, 6);
  memcpy(second + 6, own, 6);
  for (int32_t i = 0; i < 16; i++) first[i] ^= random[i];
  if (!juno_ble_hid_host_encrypt(key, first, first)) return false;
  for (int32_t i = 0; i < 16; i++) first[i] ^= second[i];
  return juno_ble_hid_host_encrypt(key, first, confirm);
}

// Sends a pairing message and waits for the answer with this code; the device may refuse with 0x05.
static bool juno_ble_hid_host_pairing_step(const uint8_t* message, uint8_t length, uint8_t answer, int32_t answerLength) {
  juno_ble_hid_host_pairing.length = 0;
  juno_ble_hid_host_send(JUNO_L2CAP_SMP, message, length);
  uint32_t started = millis();
  while (juno_ble_hid_host_pairing.length == 0 && juno_ble_hid_host_link.connected
      && millis() - started < JUNO_BLE_HID_HOST_REPLY_MILLIS) {
    juno_ble_hid_host_pump();
  }
  return juno_ble_hid_host_pairing.length >= answerLength && juno_ble_hid_host_pairing.bytes[0] == answer;
}

// LE legacy pairing without a passkey ("Just Works"), then an encrypted link.
static bool juno_ble_hid_host_pair() {
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  uint8_t own[6];
  if (!juno_ble_hid_host_command(0x1009, nullptr, 0u)) return false;
  memcpy(own, link.commandResult, 6);
  // No input or output, no out-of-band data, bonding, 16-byte key, and the device's own key.
  const uint8_t request[7] = {0x01, 0x03, 0x00, 0x01, 16, 0x00, 0x01};
  if (!juno_ble_hid_host_pairing_step(request, 7u, 0x02, 7)) return false;
  uint8_t response[7];
  memcpy(response, juno_ble_hid_host_pairing.bytes, 7);
  uint8_t keyBytes = response[4] < 16u ? response[4] : uint8_t(16);
  if (keyBytes < 7u) return false;

  uint8_t message[17];
  uint8_t random[16];
  message[0] = 0x03;
  if (!juno_ble_hid_host_random(random)
      || !juno_ble_hid_host_confirm(random, request, response, own, message + 1)
      || !juno_ble_hid_host_pairing_step(message, 17u, 0x03, 17)) {
    return false;
  }
  uint8_t promised[16];
  memcpy(promised, juno_ble_hid_host_pairing.bytes + 1, 16);
  message[0] = 0x04;
  memcpy(message + 1, random, 16);
  if (!juno_ble_hid_host_pairing_step(message, 17u, 0x04, 17)) return false;
  uint8_t theirs[16];
  memcpy(theirs, juno_ble_hid_host_pairing.bytes + 1, 16);
  uint8_t confirm[16];
  if (!juno_ble_hid_host_confirm(theirs, request, response, own, confirm)) return false;
  if (memcmp(confirm, promised, 16) != 0) {
    const uint8_t failed[2] = {0x05, 0x04};
    juno_ble_hid_host_send(JUNO_L2CAP_SMP, failed, 2u);
    return false;
  }

  // The short-term key, s1: half of each random number, encrypted. It opens this connection only.
  const uint8_t zero[16] = {};
  uint8_t halves[16];
  memcpy(halves, random, 8);
  memcpy(halves + 8, theirs, 8);
  uint8_t start[28] = {};
  juno_ble_hid_host_put_u16(start, link.handle);
  if (!juno_ble_hid_host_encrypt(zero, halves, start + 12)) return false;
  memset(start + 12 + keyBytes, 0, 16u - keyBytes);
  link.encryptStatus = -1;
  if (!juno_ble_hid_host_command(0x2019, start, 28u)) return false;
  uint32_t started = millis();
  while (link.encryptStatus < 0 && link.connected && millis() - started < JUNO_BLE_HID_HOST_REPLY_MILLIS) {
    juno_ble_hid_host_pump();
  }
  return link.connected && link.encryptStatus == 0;
}

// Sends an ATT request and waits for its response; an error, such as one ending a list, is false.
static bool juno_ble_hid_host_request(const uint8_t* message, uint8_t length) {
  JunoBleHidHostMessage& response = juno_ble_hid_host_response;
  response.length = 0;
  juno_ble_hid_host_send(JUNO_L2CAP_ATT, message, length);
  uint32_t started = millis();
  while (response.length == 0 && juno_ble_hid_host_link.connected
      && millis() - started < JUNO_BLE_HID_HOST_REPLY_MILLIS) {
    juno_ble_hid_host_pump();
  }
  return response.length > 0 && response.bytes[0] == message[0] + 1;
}

static void juno_ble_hid_host_range(uint8_t* request, uint8_t operation, uint16_t first, uint16_t last) {
  request[0] = operation;
  juno_ble_hid_host_put_u16(request + 1, first);
  juno_ble_hid_host_put_u16(request + 3, last);
}

// Subscribes to one report characteristic, whose descriptors are the handles after its value, up to last.
static void juno_ble_hid_host_subscribe_to(uint16_t value, uint16_t last) {
  const JunoBleHidHostMessage& response = juno_ble_hid_host_response;
  uint16_t configuration = 0u;
  uint16_t reference = 0u;
  uint16_t next = static_cast<uint16_t>(value + 1u);
  while (next > value && next <= last) {
    uint8_t request[5];
    juno_ble_hid_host_range(request, 0x04, next, last);
    // Format 1: pairs of a handle and a 16-bit UUID.
    if (!juno_ble_hid_host_request(request, 5u) || response.length < 6 || response.bytes[1] != 1u) break;
    for (int32_t i = 2; i + 4 <= response.length; i += 4) {
      uint16_t handle = juno_ble_hid_host_u16(response.bytes + i);
      uint16_t uuid = juno_ble_hid_host_u16(response.bytes + i + 2);
      if (uuid == 0x2902u) configuration = handle;
      if (uuid == 0x2908u) reference = handle;
      next = static_cast<uint16_t>(handle + 1u);
    }
  }
  if (configuration == 0u || juno_ble_hid_host_reports == JUNO_BLE_HID_HOST_REPORTS) return;
  uint8_t id = 0u;
  if (reference != 0u) {
    uint8_t read[3] = {0x0A, 0, 0};
    juno_ble_hid_host_put_u16(read + 1, reference);
    if (juno_ble_hid_host_request(read, 3u) && response.length > 1) id = response.bytes[1];
  }
  // Known before the subscription, whose first report may come at once.
  juno_ble_hid_host_handles[juno_ble_hid_host_reports] = value;
  juno_ble_hid_host_ids[juno_ble_hid_host_reports] = id;
  juno_ble_hid_host_reports++;
  uint8_t subscribe[5] = {0x12, 0, 0, 1, 0};
  juno_ble_hid_host_put_u16(subscribe + 1, configuration);
  if (!juno_ble_hid_host_request(subscribe, 5u)) juno_ble_hid_host_reports--;
}

static bool juno_ble_hid_host_subscribe() {
  const JunoBleHidHostMessage& response = juno_ble_hid_host_response;
  juno_ble_hid_host_reports = 0;
  // The HID service, 0x1812, by its UUID.
  uint8_t service[9];
  juno_ble_hid_host_range(service, 0x06, 1u, 0xFFFFu);
  juno_ble_hid_host_put_u16(service + 5, 0x2800u);
  juno_ble_hid_host_put_u16(service + 7, 0x1812u);
  if (!juno_ble_hid_host_request(service, 9u) || response.length < 5) return false;
  uint16_t next = juno_ble_hid_host_u16(response.bytes + 1);
  uint16_t last = juno_ble_hid_host_u16(response.bytes + 3);

  // Its characteristics first: a report's descriptors end where the next characteristic starts.
  uint16_t values[JUNO_BLE_HID_HOST_REPORTS];
  uint16_t ends[JUNO_BLE_HID_HOST_REPORTS];
  int32_t count = 0;
  bool open = false;
  while (next != 0u && next <= last) {
    uint8_t characteristics[7];
    juno_ble_hid_host_range(characteristics, 0x08, next, last);
    juno_ble_hid_host_put_u16(characteristics + 5, 0x2803u);
    if (!juno_ble_hid_host_request(characteristics, 7u) || response.length < 9 || response.bytes[1] < 7u) break;
    int32_t size = response.bytes[1];
    for (int32_t i = 2; i + size <= response.length; i += size) {
      // Declaration handle, properties, value handle, UUID.
      uint16_t declaration = juno_ble_hid_host_u16(response.bytes + i);
      if (open) ends[count - 1] = static_cast<uint16_t>(declaration - 1u);
      open = size == 7 && (response.bytes[i + 2] & 0x10u) != 0u && count < JUNO_BLE_HID_HOST_REPORTS
          && juno_ble_hid_host_u16(response.bytes + i + 5) == 0x2A4Du;
      if (open) {
        values[count] = juno_ble_hid_host_u16(response.bytes + i + 3);
        ends[count] = last;
        count++;
      }
      next = static_cast<uint16_t>(declaration + 1u);
    }
  }
  for (int32_t i = 0; i < count; i++) juno_ble_hid_host_subscribe_to(values[i], ends[i]);
  return juno_ble_hid_host_link.connected && juno_ble_hid_host_reports > 0;
}

static bool juno_ble_hid_host_open(int32_t timeoutMillis) {
  uint32_t started = millis();
  juno_ble_hid_host_close();
  while (!juno_ble_hid_host_expired(started, timeoutMillis)) {
    if (!juno_ble_hid_host_open_radio() || !juno_ble_hid_host_find(started, timeoutMillis)) break;
    juno_ble_hid_host_count = 0;
    if (juno_ble_hid_host_connect_found()) {
      // A device that refuses to pair may still send its reports in the clear, as some remotes do.
      juno_ble_hid_host_pair();
      if (juno_ble_hid_host_link.connected && juno_ble_hid_host_subscribe()) return true;
    }
    juno_ble_hid_host_close();
    delay(200);
  }
  juno_ble_hid_host_close();
  return false;
}

extern "C" int32_t juno_ble_hid_host_connect(const char* name, int32_t timeoutMillis) {
  JunoIoGuard guard(JUNO_IO_BLE);
  int32_t length = 0;
  while (name[length] != '\0' && length < JUNO_BLE_HID_HOST_NAME_BYTES - 1) {
    juno_ble_hid_host_name[length] = name[length];
    length++;
  }
  juno_ble_hid_host_name[length] = '\0';
  // Finding and pairing take seconds, so the other threads run meanwhile.
  JunoNativeCall call;
  juno_native_leave(call);
  bool connected = juno_ble_hid_host_open(timeoutMillis);
  juno_native_return(call);
  return connected ? 1 : 0;
}

// Fetches what the radio has, up to one queue: between two calls more than one report may have arrived.
static void juno_ble_hid_host_update() {
  JunoBleHidHostLink& link = juno_ble_hid_host_link;
  if (link.updateWanted) {
    link.updateWanted = false;
    uint8_t parameters[14] = {};
    juno_ble_hid_host_put_u16(parameters, link.handle);
    memcpy(parameters + 2, link.update, 8);
    juno_ble_hid_host_command(0x2013, parameters, 14u);
  }
  for (int32_t i = 0; i < JUNO_BLE_HID_HOST_QUEUE && link.connected && juno_ble_hid_host_pump(); i++) {
    if (juno_ble_hid_host_count > 0) return;
  }
}

extern "C" int32_t juno_ble_hid_host_is_connected() {
  JunoIoGuard guard(JUNO_IO_BLE);
  if (juno_ble_hid_host_link.connected
      && millis() - juno_ble_hid_host_pumped >= JUNO_BLE_HID_HOST_FRESH_MILLIS) {
    juno_ble_hid_host_update();
  }
  return juno_ble_hid_host_link.connected ? 1 : 0;
}

extern "C" int32_t juno_ble_hid_host_read(uint8_t* report, int32_t capacity) {
  JunoIoGuard guard(JUNO_IO_BLE);
  if (juno_ble_hid_host_count == 0 && juno_ble_hid_host_link.connected) juno_ble_hid_host_update();
  if (juno_ble_hid_host_count == 0) return 0;
  const JunoBleHidHostReport& oldest = juno_ble_hid_host_queue[juno_ble_hid_host_head];
  int32_t copied = capacity < oldest.length ? capacity : oldest.length;
  for (int32_t i = 0; i < copied; i++) report[i] = oldest.bytes[i];
  juno_ble_hid_host_head = (juno_ble_hid_host_head + 1) % JUNO_BLE_HID_HOST_QUEUE;
  juno_ble_hid_host_count--;
  return copied;
}

extern "C" void juno_ble_hid_host_disconnect() {
  JunoIoGuard guard(JUNO_IO_BLE);
  juno_ble_hid_host_close();
}
