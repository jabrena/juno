#include <utility>
// A BLE central with the calls the LEGO runtime makes on ArduinoBLE, over the core's BLE library. Scan results and
// notifications arrive on the BLE task: they are stored here, and the program's handler runs from poll(), on the
// program's own task.
enum JunoBleEvent { BLEUpdated = 1 };

// The address-type type of the core's BLE library: an enum on the Bluedroid build (Nano ESP32) and uint8_t on the
// NimBLE build (M5Stack core). Both number a public address 0.
using JunoBleAddressType = decltype(std::declval<BLEAdvertisedDevice&>().getAddressType());
static constexpr JunoBleAddressType JUNO_BLE_ADDRESS_PUBLIC = static_cast<JunoBleAddressType>(0);

// The address bytes in display order ("90:84:2b:..."), which is what BLEAddress's byte constructor takes on both builds.
// getNative() cannot be used: the NimBLE build keeps its bytes reversed, and its constructor reverses them again.
template <typename Text>
static void juno_ble_address_from_text(const Text& text, uint8_t* out) {
  const char* digits = text.c_str();
  for (int i = 0; i < 6; i++) {
    out[i] = static_cast<uint8_t>(strtoul(digits + i * 3, nullptr, 16));
  }
}

class JunoBLEDevice;
class JunoBLECharacteristic;
typedef void (*JunoBleHandler)(JunoBLEDevice device, JunoBLECharacteristic characteristic);

static const int JUNO_BLE_BYTES = 32;
static const int JUNO_BLE_QUEUE = 8;

static portMUX_TYPE juno_ble_mux = portMUX_INITIALIZER_UNLOCKED;
static bool juno_ble_begun = false;
static std::string juno_ble_scan_uuid;

// The latest advertisement that matched the scan's service UUID, handed out once by available().
static bool juno_ble_found = false;
static uint8_t juno_ble_found_address[6];
static JunoBleAddressType juno_ble_found_type = JUNO_BLE_ADDRESS_PUBLIC;
static uint8_t juno_ble_found_manufacturer[JUNO_BLE_BYTES];
static int32_t juno_ble_found_manufacturer_length = 0;

// BluetoothLe.scan's mode, started by scan(): every advertisement, whatever its services, waits in a small queue for
// available(), with its name and signal strength; a full queue drops the newest one, which a later report brings back.
static const int JUNO_BLE_ADVERTISED_NAME_BYTES = 32;
static const int JUNO_BLE_ADVERTISED_QUEUE = 16;
struct JunoBleAdvertised {
  uint8_t address[6];
  JunoBleAddressType type;
  char name[JUNO_BLE_ADVERTISED_NAME_BYTES];
  int32_t rssi;
  uint8_t manufacturer[JUNO_BLE_BYTES];
  int32_t manufacturerLength;
};
static bool juno_ble_scan_all = false;
static JunoBleAdvertised juno_ble_advertised_queue[JUNO_BLE_ADVERTISED_QUEUE];
static int32_t juno_ble_advertised_head = 0;
static int32_t juno_ble_advertised_count = 0;

// One hub at a time: its client, the service the program discovered on it, and the characteristic that notifies.
static BLEClient* juno_ble_client = nullptr;
static BLERemoteService* juno_ble_service = nullptr;
static BLERemoteCharacteristic* juno_ble_notifying = nullptr;
static JunoBleHandler juno_ble_handler = nullptr;

// Notifications waiting for poll(), oldest first; a full queue drops the newest one.
static uint8_t juno_ble_notify_queue[JUNO_BLE_QUEUE][JUNO_BLE_BYTES];
static int32_t juno_ble_notify_queue_length[JUNO_BLE_QUEUE];
static int32_t juno_ble_notify_queue_head = 0;
static int32_t juno_ble_notify_queue_count = 0;
// The notification the handler is reading.
static uint8_t juno_ble_value[JUNO_BLE_BYTES];
static int32_t juno_ble_value_length = 0;

static void juno_ble_on_notify(BLERemoteCharacteristic* characteristic, uint8_t* data, size_t length, bool isNotify) {
  static_cast<void>(characteristic);
  static_cast<void>(isNotify);
  portENTER_CRITICAL(&juno_ble_mux);
  if (juno_ble_notify_queue_count < JUNO_BLE_QUEUE) {
    int32_t slot = (juno_ble_notify_queue_head + juno_ble_notify_queue_count) % JUNO_BLE_QUEUE;
    int32_t stored = length < JUNO_BLE_BYTES ? static_cast<int32_t>(length) : JUNO_BLE_BYTES;
    memcpy(juno_ble_notify_queue[slot], data, stored);
    juno_ble_notify_queue_length[slot] = stored;
    juno_ble_notify_queue_count++;
  }
  portEXIT_CRITICAL(&juno_ble_mux);
}

class JunoBLECharacteristic {
 public:
  BLERemoteCharacteristic* remote = nullptr;

  explicit operator bool() const {
    return remote != nullptr;
  }

  bool subscribe() {
    if (remote == nullptr) return false;
    juno_ble_notifying = remote;
    remote->registerForNotify(juno_ble_on_notify);
    return true;
  }

  const uint8_t* value() const {
    return juno_ble_value;
  }

  int valueLength() const {
    return juno_ble_value_length;
  }

  void writeValue(const uint8_t* data, int length, bool withResponse) {
    if (remote == nullptr) return;
    remote->writeValue(const_cast<uint8_t*>(data), static_cast<size_t>(length), withResponse);
  }

  void setEventHandler(int event, JunoBleHandler handler) {
    if (event == BLEUpdated) juno_ble_handler = handler;
  }
};

class JunoBLEDevice {
 public:
  bool valid = false;
  uint8_t addressBytes[6] = {0, 0, 0, 0, 0, 0};
  JunoBleAddressType addressType = JUNO_BLE_ADDRESS_PUBLIC;
  uint8_t manufacturer[JUNO_BLE_BYTES] = {};
  int32_t manufacturerLength = 0;
  char name[JUNO_BLE_ADVERTISED_NAME_BYTES] = {};
  int32_t signal = 0;

  explicit operator bool() const {
    return valid;
  }

  // The address as ArduinoBLE writes it: lower-case hex pairs, colon-separated, in display order.
  String address() const {
    char text[18];
    snprintf(text, sizeof(text), "%02x:%02x:%02x:%02x:%02x:%02x", addressBytes[0], addressBytes[1], addressBytes[2],
             addressBytes[3], addressBytes[4], addressBytes[5]);
    return String(text);
  }

  String localName() const {
    return String(name);
  }

  int rssi() const {
    return signal;
  }

  int manufacturerDataLength() const {
    return manufacturerLength;
  }

  int manufacturerData(uint8_t* buffer, int length) const {
    int32_t copied = manufacturerLength < length ? manufacturerLength : length;
    for (int32_t i = 0; i < copied; i++) {
      buffer[i] = manufacturer[i];
    }
    return copied;
  }

  bool connect() {
    if (!valid) return false;
    if (juno_ble_client == nullptr) juno_ble_client = BLEDevice::createClient();
    return juno_ble_client->connect(BLEAddress(addressBytes), addressType);
  }

  bool discoverService(const char* uuid) {
    if (juno_ble_client == nullptr || !juno_ble_client->isConnected()) return false;
    juno_ble_service = juno_ble_client->getService(uuid);
    return juno_ble_service != nullptr;
  }

  JunoBLECharacteristic characteristic(const char* uuid) {
    JunoBLECharacteristic found;
    if (juno_ble_service != nullptr) {
      found.remote = juno_ble_service->getCharacteristic(uuid);
    }
    return found;
  }

  void disconnect() {
    if (juno_ble_client != nullptr) juno_ble_client->disconnect();
    juno_ble_service = nullptr;
    juno_ble_notifying = nullptr;
  }

  bool connected() const {
    return juno_ble_client != nullptr && juno_ble_client->isConnected();
  }
};

class JunoBleScanCallbacks : public BLEAdvertisedDeviceCallbacks {
 public:
  void onResult(BLEAdvertisedDevice advertised) override {
    if (juno_ble_scan_all) {
      queueAdvertised(advertised);
      return;
    }
    if (!advertised.isAdvertisingService(BLEUUID(juno_ble_scan_uuid.c_str()))) return;
    std::string manufacturer;
    if (advertised.haveManufacturerData()) {
      auto data = advertised.getManufacturerData();
      manufacturer.assign(data.c_str(), data.length());
    }
    portENTER_CRITICAL(&juno_ble_mux);
    juno_ble_address_from_text(advertised.getAddress().toString(), juno_ble_found_address);
    juno_ble_found_type = advertised.getAddressType();
    int32_t stored = manufacturer.size() < JUNO_BLE_BYTES ? static_cast<int32_t>(manufacturer.size()) : JUNO_BLE_BYTES;
    memcpy(juno_ble_found_manufacturer, manufacturer.data(), stored);
    juno_ble_found_manufacturer_length = stored;
    juno_ble_found = true;
    portEXIT_CRITICAL(&juno_ble_mux);
  }

 private:
  static void queueAdvertised(BLEAdvertisedDevice& advertised) {
    JunoBleAdvertised heard = {};
    juno_ble_address_from_text(advertised.getAddress().toString(), heard.address);
    heard.type = advertised.getAddressType();
    heard.rssi = advertised.haveRSSI() ? advertised.getRSSI() : 0;
    if (advertised.haveName()) {
      auto name = advertised.getName();
      size_t length = name.length() < JUNO_BLE_ADVERTISED_NAME_BYTES - 1 ? name.length()
                                                                         : JUNO_BLE_ADVERTISED_NAME_BYTES - 1;
      memcpy(heard.name, name.c_str(), length);
      heard.name[length] = '\0';
    }
    if (advertised.haveManufacturerData()) {
      auto data = advertised.getManufacturerData();
      int32_t stored = data.length() < JUNO_BLE_BYTES ? static_cast<int32_t>(data.length()) : JUNO_BLE_BYTES;
      memcpy(heard.manufacturer, data.c_str(), stored);
      heard.manufacturerLength = stored;
    }
    portENTER_CRITICAL(&juno_ble_mux);
    if (juno_ble_advertised_count < JUNO_BLE_ADVERTISED_QUEUE) {
      int32_t slot = (juno_ble_advertised_head + juno_ble_advertised_count) % JUNO_BLE_ADVERTISED_QUEUE;
      juno_ble_advertised_queue[slot] = heard;
      juno_ble_advertised_count++;
    }
    portEXIT_CRITICAL(&juno_ble_mux);
  }
};

static JunoBleScanCallbacks juno_ble_scan_callbacks;

class JunoBLEBle {
 public:
  bool begin() {${JUNO_BLE_BEGIN_GUARD}
    if (!juno_ble_begun) {
      BLEDevice::init("juno");
      juno_ble_begun = true;
    }
    return true;
  }

  // Hands the queued notifications to the handler, on the calling task.
  void poll() {
    while (true) {
      bool queued = false;
      portENTER_CRITICAL(&juno_ble_mux);
      if (juno_ble_notify_queue_count > 0) {
        int32_t length = juno_ble_notify_queue_length[juno_ble_notify_queue_head];
        memcpy(juno_ble_value, juno_ble_notify_queue[juno_ble_notify_queue_head], length);
        juno_ble_value_length = length;
        juno_ble_notify_queue_head = (juno_ble_notify_queue_head + 1) % JUNO_BLE_QUEUE;
        juno_ble_notify_queue_count--;
        queued = true;
      }
      portEXIT_CRITICAL(&juno_ble_mux);
      if (!queued) return;
      if (juno_ble_handler != nullptr && juno_ble_notifying != nullptr) {
        JunoBLEDevice hub;
        hub.valid = true;
        JunoBLECharacteristic characteristic;
        characteristic.remote = juno_ble_notifying;
        juno_ble_handler(hub, characteristic);
      }
    }
  }

  void scanForUuid(const char* uuid) {
    juno_ble_scan_uuid = uuid;
    portENTER_CRITICAL(&juno_ble_mux);
    juno_ble_scan_all = false;
    juno_ble_found = false;
    portEXIT_CRITICAL(&juno_ble_mux);
    BLEScan* scan = BLEDevice::getScan();
    scan->setActiveScan(true);
    scan->setAdvertisedDeviceCallbacks(&juno_ble_scan_callbacks, false);
    // ArduinoBLE scans until stopScan(); zero gives the ESP32 controller the same lifetime.
    scan->start(0, nullptr, false);
  }

  // Every advertisement from now until stopScan(), whatever its services, for BluetoothLe.scan. A report per
  // advertisement when withDuplicates, so signal strengths stay current.
  int scan(bool withDuplicates) {
    portENTER_CRITICAL(&juno_ble_mux);
    juno_ble_scan_all = true;
    juno_ble_advertised_head = 0;
    juno_ble_advertised_count = 0;
    juno_ble_found = false;
    portEXIT_CRITICAL(&juno_ble_mux);
    BLEScan* scan = BLEDevice::getScan();
    scan->clearResults();
    scan->setActiveScan(true);
    scan->setAdvertisedDeviceCallbacks(&juno_ble_scan_callbacks, withDuplicates);
    scan->start(0, nullptr, false);
    return 1;
  }

  // The advertisement found since the last call, or an invalid device when there is none.
  JunoBLEDevice available() {
    JunoBLEDevice device;
    portENTER_CRITICAL(&juno_ble_mux);
    if (juno_ble_scan_all) {
      if (juno_ble_advertised_count > 0) {
        const JunoBleAdvertised& heard = juno_ble_advertised_queue[juno_ble_advertised_head];
        device.valid = true;
        memcpy(device.addressBytes, heard.address, 6);
        device.addressType = heard.type;
        memcpy(device.name, heard.name, JUNO_BLE_ADVERTISED_NAME_BYTES);
        device.signal = heard.rssi;
        memcpy(device.manufacturer, heard.manufacturer, heard.manufacturerLength);
        device.manufacturerLength = heard.manufacturerLength;
        juno_ble_advertised_head = (juno_ble_advertised_head + 1) % JUNO_BLE_ADVERTISED_QUEUE;
        juno_ble_advertised_count--;
      }
    } else if (juno_ble_found) {
      device.valid = true;
      memcpy(device.addressBytes, juno_ble_found_address, 6);
      device.addressType = juno_ble_found_type;
      memcpy(device.manufacturer, juno_ble_found_manufacturer, juno_ble_found_manufacturer_length);
      device.manufacturerLength = juno_ble_found_manufacturer_length;
      juno_ble_found = false;
    }
    portEXIT_CRITICAL(&juno_ble_mux);
    // The shared runtime can wait indefinitely in connect(0), without any Java loop backedge.
    // Block briefly outside the critical section so the RTOS can run its other tasks.
    if (!device.valid) delay(1);
    return device;
  }

  void stopScan() {
    BLEScan* scan = BLEDevice::getScan();
    scan->stop();
    if (juno_ble_scan_all) {
      // The scan-all mode keeps no results of the library's own; the next scanForUuid starts from an empty list.
      scan->clearResults();
      portENTER_CRITICAL(&juno_ble_mux);
      juno_ble_scan_all = false;
      juno_ble_advertised_count = 0;
      portEXIT_CRITICAL(&juno_ble_mux);
    }
  }
};

static JunoBLEBle juno_ble;
