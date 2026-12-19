#include <cassert>
#include <cstdint>
#include <cstring>
#include <string>

using portMUX_TYPE = int;
#define portMUX_INITIALIZER_UNLOCKED 0
static bool inCritical = false;
static int waits = 0;
static void portENTER_CRITICAL(portMUX_TYPE*) { assert(!inCritical); inCritical = true; }
static void portEXIT_CRITICAL(portMUX_TYPE*) { assert(inCritical); inCritical = false; }
static void delay(int ms) { assert(!inCritical && ms > 0); waits++; }

// Arduino's String, as far as the adapter uses it.
class String {
  std::string text;
 public:
  String(const char* value) : text(value) {}
  const char* c_str() const { return text.c_str(); }
};

enum esp_ble_addr_type_t { BLE_ADDR_TYPE_PUBLIC, BLE_ADDR_TYPE_RANDOM };
class BLEAddress {
  uint8_t bytes[6] = {1, 2, 3, 4, 5, 6};
 public:
  BLEAddress() = default;
  explicit BLEAddress(uint8_t* address) { memcpy(bytes, address, 6); }
  uint8_t (*getNative())[6] { return &bytes; }
  std::string toString() const {
    char text[18];
    snprintf(text, sizeof(text), "%02x:%02x:%02x:%02x:%02x:%02x", bytes[0], bytes[1], bytes[2], bytes[3], bytes[4], bytes[5]);
    return text;
  }
};
class BLEUUID {
 public:
  std::string value;
  explicit BLEUUID(std::string uuid) : value(uuid) {}
};
class BLERemoteCharacteristic {
 public:
  bool response = true;
  uint8_t written[32] = {};
  size_t size = 0;
  void registerForNotify(void (*)(BLERemoteCharacteristic*, uint8_t*, size_t, bool)) {}
  void writeValue(uint8_t* data, size_t length, bool withResponse) {
    response = withResponse;
    size = length;
    memcpy(written, data, length);
  }
};
class BLERemoteService {
 public:
  BLERemoteCharacteristic remote;
  BLERemoteCharacteristic* getCharacteristic(const char*) { return &remote; }
};
class BLEClient {
 public:
  BLERemoteService service;
  bool connected = false;
  bool connect(BLEAddress, esp_ble_addr_type_t type) {
    assert(type == BLE_ADDR_TYPE_RANDOM);
    connected = true;
    return true;
  }
  bool isConnected() { return connected; }
  BLERemoteService* getService(const char*) { return &service; }
  void disconnect() { connected = false; }
};
class BLEAdvertisedDevice {
 public:
  std::string service;
  std::string name;
  int rssi = 0;
  uint8_t address[6] = {1, 2, 3, 4, 5, 6};
  explicit BLEAdvertisedDevice(std::string uuid) : service(uuid) {}
  BLEAdvertisedDevice(uint8_t last, std::string name, int rssi) : name(name), rssi(rssi) { address[5] = last; }
  bool haveName() { return !name.empty(); }
  std::string getName() { return name; }
  bool haveRSSI() { return true; }
  int getRSSI() { return rssi; }
  bool isAdvertisingService(BLEUUID uuid) { return service == uuid.value; }
  bool haveManufacturerData() { return true; }
  std::string getManufacturerData() { return std::string("\x97\x03\x00\x40", 4); }
  BLEAddress getAddress() { return BLEAddress(address); }
  esp_ble_addr_type_t getAddressType() { return BLE_ADDR_TYPE_RANDOM; }
};
class BLEAdvertisedDeviceCallbacks {
 public:
  virtual void onResult(BLEAdvertisedDevice) = 0;
};
class BLEScanResults {};
class BLEScan {
 public:
  BLEAdvertisedDeviceCallbacks* callbacks = nullptr;
  bool active = false;
  uint32_t duration = 0;
  uint32_t elapsed = 0;
  bool duplicates = false;
  int clears = 0;
  void setActiveScan(bool) {}
  void clearResults() { clears++; }
  void setAdvertisedDeviceCallbacks(BLEAdvertisedDeviceCallbacks* cb, bool wantDuplicates) {
    callbacks = cb;
    duplicates = wantDuplicates;
  }
  bool start(uint32_t seconds, void (*)(BLEScanResults), bool) {
    duration = seconds;
    elapsed = 0;
    active = true;
    return true;
  }
  void advance(uint32_t seconds) {
    elapsed += seconds;
    if (duration != 0 && elapsed >= duration) active = false;
  }
  void advertise(const char* uuid) {
    if (active) callbacks->onResult(BLEAdvertisedDevice(uuid));
  }
  void advertiseDevice(uint8_t last, const char* name, int rssi) {
    if (active) callbacks->onResult(BLEAdvertisedDevice(last, name, rssi));
  }
  void stop() { active = false; }
};
class BLEDevice {
 public:
  static void init(const char*) {}
  static BLEClient* createClient() { static BLEClient client; return &client; }
  static BLEScan* getScan() { static BLEScan scan; return &scan; }
};

// ESP32_BLE

int main() {
  assert(juno_ble.begin());
  juno_ble.scanForUuid("lego-service");
  BLEScan* scan = BLEDevice::getScan();
  assert(!juno_ble.available());
  assert(waits > 0);
  scan->advertise("other-service");
  assert(!juno_ble.available());

  // A hub switched on after the original 30-second scan must still be found.
  scan->advance(45);
  scan->advertise("lego-service");
  JunoBLEDevice hub = juno_ble.available();
  assert(hub);
  assert(!juno_ble.available());
  uint8_t manufacturer[4];
  assert(hub.manufacturerData(manufacturer, 4) == 4);
  assert(manufacturer[0] == 0x97 && manufacturer[1] == 3 && manufacturer[3] == 0x40);
  juno_ble.stopScan();
  assert(!scan->active);
  assert(hub.connect());
  assert(hub.discoverService("lego-service"));
  JunoBLECharacteristic characteristic = hub.characteristic("lego-characteristic");
  uint8_t command[] = {8, 0, 0x81, 0x32, 0x11, 0x51, 0, 9};
  characteristic.writeValue(command, sizeof(command), false);
  assert(!characteristic.remote->response);
  assert(characteristic.remote->size == sizeof(command));
  assert(memcmp(characteristic.remote->written, command, sizeof(command)) == 0);
  characteristic.writeValue(command, sizeof(command), true);
  assert(characteristic.remote->response);
  hub.disconnect();
  assert(!hub.connected());

  // BluetoothLe.scan: every advertiser is reported, whatever its services, with its address, name and RSSI.
  assert(juno_ble.scan(true) == 1);
  assert(scan->active && scan->duplicates);
  scan->advertiseDevice(0x10, "Juno", -42);
  scan->advertiseDevice(0x11, "", -70);
  JunoBLEDevice first = juno_ble.available();
  assert(first);
  assert(strcmp(first.address().c_str(), "01:02:03:04:05:10") == 0);
  assert(strcmp(first.localName().c_str(), "Juno") == 0);
  assert(first.rssi() == -42);
  uint8_t data[8];
  assert(first.manufacturerData(data, 8) == 4 && data[0] == 0x97 && data[1] == 0x03);
  JunoBLEDevice second = juno_ble.available();
  assert(second && second.localName().c_str()[0] == '\0' && second.rssi() == -70);
  assert(!juno_ble.available());
  juno_ble.stopScan();
  assert(!scan->active);
  // A later service scan filters again: an unrelated advertiser is no longer reported.
  juno_ble.scanForUuid("lego-service");
  scan->advertiseDevice(0x12, "Other", -50);
  assert(!juno_ble.available());
  juno_ble.stopScan();
  return 0;
}
