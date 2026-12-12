// A Bluetooth LE HID keyboard (HID over GATT) over the core's BLE library, behind NativeBluetoothKeyboard. It builds on
// the classes every ESP32 core ships, on both its Bluedroid (Nano ESP32, ESP32-CAM, T-Display-S3) and NimBLE (M5Stack
// Cardputer) builds, so no extra library is needed. One boot-protocol-shaped report (ID 1): a modifier byte, a reserved
// byte and six key slots. Connection events arrive on the BLE task, which only flips a flag and re-advertises.
static const uint8_t juno_ble_keyboard_report_map[] = {
    0x05, 0x01,        // Usage Page (Generic Desktop)
    0x09, 0x06,        // Usage (Keyboard)
    0xA1, 0x01,        // Collection (Application)
    0x85, 0x01,        //   Report ID (1)
    0x05, 0x07,        //   Usage Page (Keyboard/Keypad)
    0x19, 0xE0,        //   Usage Minimum (Left Control)
    0x29, 0xE7,        //   Usage Maximum (Right GUI)
    0x15, 0x00,        //   Logical Minimum (0)
    0x25, 0x01,        //   Logical Maximum (1)
    0x75, 0x01,        //   Report Size (1)
    0x95, 0x08,        //   Report Count (8)
    0x81, 0x02,        //   Input (Data, Variable, Absolute): the modifier bits
    0x95, 0x01,        //   Report Count (1)
    0x75, 0x08,        //   Report Size (8)
    0x81, 0x01,        //   Input (Constant): the reserved byte
    0x95, 0x05,        //   Report Count (5)
    0x75, 0x01,        //   Report Size (1)
    0x05, 0x08,        //   Usage Page (LEDs)
    0x19, 0x01,        //   Usage Minimum (Num Lock)
    0x29, 0x05,        //   Usage Maximum (Kana)
    0x91, 0x02,        //   Output (Data, Variable, Absolute): the host's LEDs
    0x95, 0x01,        //   Report Count (1)
    0x75, 0x03,        //   Report Size (3)
    0x91, 0x01,        //   Output (Constant): LED padding
    0x95, 0x06,        //   Report Count (6)
    0x75, 0x08,        //   Report Size (8)
    0x15, 0x00,        //   Logical Minimum (0)
    0x25, 0x65,        //   Logical Maximum (101)
    0x05, 0x07,        //   Usage Page (Keyboard/Keypad)
    0x19, 0x00,        //   Usage Minimum (0)
    0x29, 0x65,        //   Usage Maximum (101)
    0x81, 0x00,        //   Input (Data, Array, Absolute): the six key slots
    0xC0               // End Collection
};

#if defined(CONFIG_NIMBLE_ENABLED)
#include <host/ble_store.h>
#else
#include <esp_gap_ble_api.h>
#endif

static bool juno_ble_keyboard_begun = false;
static BLEServer* juno_ble_keyboard_server = nullptr;
static volatile bool juno_ble_keyboard_connected = false;
static BLECharacteristic* juno_ble_keyboard_input = nullptr;
// The report as last sent: modifiers, reserved, six key usages.
static uint8_t juno_ble_keyboard_report[8];

class JunoBleKeyboardCallbacks : public BLEServerCallbacks {
 public:
  void onConnect(BLEServer* server) override {
    static_cast<void>(server);
    juno_ble_keyboard_connected = true;
  }

#if defined(CONFIG_NIMBLE_ENABLED)
  // Ask the host to pair (and bond) as soon as it connects, rather than waiting for it to hit an attribute that needs
  // encryption: a HID host only delivers a keyboard's reports over an encrypted, bonded link.
  void onConnect(BLEServer* server, ble_gap_conn_desc* desc) override {
    static_cast<void>(server);
    BLESecurity::startSecurity(desc->conn_handle);
  }
#endif

  void onDisconnect(BLEServer* server) override {
    static_cast<void>(server);
    juno_ble_keyboard_connected = false;
    // Advertise again, so the host reconnects by itself when it comes back in range or wakes up.
    BLEDevice::startAdvertising();
  }
};

static void juno_ble_keyboard_send() {
  if (!juno_ble_keyboard_connected || juno_ble_keyboard_input == nullptr) return;
  juno_ble_keyboard_input->setValue(juno_ble_keyboard_report, sizeof(juno_ble_keyboard_report));
  juno_ble_keyboard_input->notify();
  // Space reports out, so the host sees a quick press and release as two separate reports.
  delay(5);
}

// The US-layout HID usage of a printable ASCII character, with JUNO_BLE_KEYBOARD_SHIFT when it needs Shift; 0 for
// a character no key types. Written out rather than taken from the core's HID keymap header, whose KEY_LEFT_CTRL...
// enumerators collide with the macros of the same names in M5Cardputer's keyboard header.
static const uint8_t JUNO_BLE_KEYBOARD_SHIFT = 0x80;

static uint8_t juno_ble_keyboard_ascii(int32_t c) {
  const uint8_t S = JUNO_BLE_KEYBOARD_SHIFT;
  if (c >= 'a' && c <= 'z') return static_cast<uint8_t>(0x04 + (c - 'a'));
  if (c >= 'A' && c <= 'Z') return static_cast<uint8_t>((0x04 + (c - 'A')) | S);
  if (c >= '1' && c <= '9') return static_cast<uint8_t>(0x1E + (c - '1'));
  switch (c) {
    case '0': return 0x27;
    case '\b': return 0x2A;
    case '\t': return 0x2B;
    case '\n': case '\r': return 0x28;
    case 27: return 0x29;
    case ' ': return 0x2C;
    case '!': return 0x1E | S;
    case '@': return 0x1F | S;
    case '#': return 0x20 | S;
    case '$': return 0x21 | S;
    case '%': return 0x22 | S;
    case '^': return 0x23 | S;
    case '&': return 0x24 | S;
    case '*': return 0x25 | S;
    case '(': return 0x26 | S;
    case ')': return 0x27 | S;
    case '-': return 0x2D;
    case '_': return 0x2D | S;
    case '=': return 0x2E;
    case '+': return 0x2E | S;
    case '[': return 0x2F;
    case '{': return 0x2F | S;
    case ']': return 0x30;
    case '}': return 0x30 | S;
    case '\\': return 0x31;
    case '|': return 0x31 | S;
    case ';': return 0x33;
    case ':': return 0x33 | S;
    case '\'': return 0x34;
    case '"': return 0x34 | S;
    case '`': return 0x35;
    case '~': return 0x35 | S;
    case ',': return 0x36;
    case '<': return 0x36 | S;
    case '.': return 0x37;
    case '>': return 0x37 | S;
    case '/': return 0x38;
    case '?': return 0x38 | S;
    default: return 0;
  }
}

// The Java key code as a HID usage and modifier bits: Arduino Keyboard's encoding, where 0x80..0x87 are the modifiers,
// a value from 0x88 up is a non-printing key's usage plus 136, and a value below 0x80 is ASCII on the US layout.
// Returns false for a code no key types.
static bool juno_ble_keyboard_usage(int32_t key, uint8_t* usage, uint8_t* modifiers) {
  *usage = 0;
  *modifiers = 0;
  if (key >= 0x88 && key <= 0xFF) {
    *usage = static_cast<uint8_t>(key - 0x88);
    return true;
  }
  if (key >= 0x80 && key < 0x88) {
    *modifiers = static_cast<uint8_t>(1u << (key - 0x80));
    return true;
  }
  uint8_t ascii = juno_ble_keyboard_ascii(key);
  if (ascii == 0) return false;
  *usage = static_cast<uint8_t>(ascii & ~JUNO_BLE_KEYBOARD_SHIFT);
  *modifiers = (ascii & JUNO_BLE_KEYBOARD_SHIFT) != 0 ? 0x02 : 0;  // left Shift
  return true;
}

extern "C" void juno_ble_keyboard_begin(const char* name) {
  if (juno_ble_keyboard_begun) return;
  juno_ble_keyboard_begun = true;
  memset(juno_ble_keyboard_report, 0, sizeof(juno_ble_keyboard_report));
  BLEDevice::init(name == nullptr ? "Juno Keyboard" : name);
  BLEServer* server = BLEDevice::createServer();
  juno_ble_keyboard_server = server;
  server->setCallbacks(new JunoBleKeyboardCallbacks());

  BLEHIDDevice* hid = new BLEHIDDevice(server);
  juno_ble_keyboard_input = hid->inputReport(1);
  BLECharacteristic* output = hid->outputReport(1);
#if defined(CONFIG_NIMBLE_ENABLED)
  // macOS creates the keyboard only if the link is already encrypted when it reads the HID service, and never looks
  // again; the NimBLE build leaves every HID attribute readable in the clear, so those reads win the race against
  // pairing. Requiring encryption to read the Report References makes the host pair first, then read them again.
  // (On Bluedroid the reports' encrypted access permissions already do this.)
  const BLEUUID reportReference(static_cast<uint16_t>(0x2908));
  juno_ble_keyboard_input->getDescriptorByUUID(reportReference)->setAccessPermissions(
      ESP_GATT_PERM_READ | ESP_GATT_PERM_READ_ENCRYPTED);
  output->getDescriptorByUUID(reportReference)->setAccessPermissions(ESP_GATT_PERM_READ | ESP_GATT_PERM_READ_ENCRYPTED);
#else
  static_cast<void>(output);
#endif
  static const uint8_t manufacturer[] = {'J', 'u', 'n', 'o'};
  hid->manufacturer()->setValue(const_cast<uint8_t*>(manufacturer), sizeof(manufacturer));
  hid->pnp(0x02, 0xE502, 0xA111, 0x0210);
  hid->hidInfo(0x00, 0x01);
  hid->reportMap(const_cast<uint8_t*>(juno_ble_keyboard_report_map), sizeof(juno_ble_keyboard_report_map));
  hid->startServices();
  hid->setBatteryLevel(100);

  // Hosts only keep a HID device that bonds; no passkey, as a keyboard without a screen pairs.
  BLESecurity* security = new BLESecurity();
#if defined(CONFIG_NIMBLE_ENABLED)
  // Bonding with LE Secure Connections: the plain ESP_LE_AUTH_BOND form would switch Secure Connections off here.
  security->setAuthenticationMode(true, false, true);
#else
  security->setAuthenticationMode(ESP_LE_AUTH_BOND);
#endif

  BLEAdvertising* advertising = server->getAdvertising();
  advertising->setAppearance(HID_KEYBOARD);
  advertising->addServiceUUID(hid->hidService()->getUUID());
  advertising->setScanResponse(false);
  advertising->start();
}

extern "C" int32_t juno_ble_keyboard_is_connected() {
  return juno_ble_keyboard_connected ? 1 : 0;
}

extern "C" void juno_ble_keyboard_press(int32_t key) {
  uint8_t usage;
  uint8_t modifiers;
  if (!juno_ble_keyboard_usage(key, &usage, &modifiers)) return;
  juno_ble_keyboard_report[0] |= modifiers;
  if (usage != 0) {
    int32_t free = -1;
    for (int32_t slot = 2; slot < 8; slot++) {
      if (juno_ble_keyboard_report[slot] == usage) {
        free = -2;
        break;
      }
      if (free == -1 && juno_ble_keyboard_report[slot] == 0) free = slot;
    }
    if (free == -1) return;  // six keys already held
    if (free >= 0) juno_ble_keyboard_report[free] = usage;
  }
  juno_ble_keyboard_send();
}

extern "C" void juno_ble_keyboard_release(int32_t key) {
  uint8_t usage;
  uint8_t modifiers;
  if (!juno_ble_keyboard_usage(key, &usage, &modifiers)) return;
  juno_ble_keyboard_report[0] &= static_cast<uint8_t>(~modifiers);
  if (usage != 0) {
    for (int32_t slot = 2; slot < 8; slot++) {
      if (juno_ble_keyboard_report[slot] == usage) juno_ble_keyboard_report[slot] = 0;
    }
  }
  juno_ble_keyboard_send();
}

extern "C" void juno_ble_keyboard_release_all() {
  memset(juno_ble_keyboard_report, 0, sizeof(juno_ble_keyboard_report));
  juno_ble_keyboard_send();
}

extern "C" void juno_ble_keyboard_write(int32_t key) {
  juno_ble_keyboard_press(key);
  juno_ble_keyboard_release(key);
}

// Drops the host and every bond the board holds, so the next host pairs from scratch. Disconnecting re-advertises
// through the server callbacks.
extern "C" void juno_ble_keyboard_unpair() {
  if (!juno_ble_keyboard_begun) return;
  memset(juno_ble_keyboard_report, 0, sizeof(juno_ble_keyboard_report));
#if defined(CONFIG_NIMBLE_ENABLED)
  for (auto& peer : juno_ble_keyboard_server->getPeerDevices(false)) {
    juno_ble_keyboard_server->disconnect(peer.first);
  }
  ble_store_clear();
#else
  // The Bluedroid build has no server-side disconnect: removing a bonded host's keys and closing its link is ESP-IDF's.
  int count = esp_ble_get_bond_device_num();
  if (count > 0) {
    esp_ble_bond_dev_t* bonded = static_cast<esp_ble_bond_dev_t*>(malloc(sizeof(esp_ble_bond_dev_t) * count));
    if (bonded != nullptr) {
      esp_ble_get_bond_device_list(&count, bonded);
      for (int i = 0; i < count; i++) {
        esp_ble_gap_disconnect(bonded[i].bd_addr);
        esp_ble_remove_bond_device(bonded[i].bd_addr);
      }
      free(bonded);
    }
  }
#endif
}
