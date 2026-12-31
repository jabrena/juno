// The host of a Bluetooth LE input device (HID over GATT), behind NativeBluetoothHidHost: find a device by its name,
// connect, pair, and subscribe to every input report. Reports arrive on the BLE task and wait in a queue for the
// program, because a press can last only some 20 ms.
static const int JUNO_BLE_HID_HOST_QUEUE = 32;
static const int JUNO_BLE_HID_HOST_BYTES = 21;
static const int JUNO_BLE_HID_HOST_REPORTS = 12;
static const int JUNO_BLE_HID_HOST_NAME_BYTES = 32;

struct JunoBleHidHostReport {
  uint8_t bytes[JUNO_BLE_HID_HOST_BYTES];
  uint8_t length;
};
static portMUX_TYPE juno_ble_hid_host_mux = portMUX_INITIALIZER_UNLOCKED;
static JunoBleHidHostReport juno_ble_hid_host_queue[JUNO_BLE_HID_HOST_QUEUE];
static int32_t juno_ble_hid_host_head = 0;
static int32_t juno_ble_hid_host_count = 0;

// Each subscribed characteristic's handle and the report identifier from its Report Reference descriptor.
static uint16_t juno_ble_hid_host_handles[JUNO_BLE_HID_HOST_REPORTS];
static uint8_t juno_ble_hid_host_ids[JUNO_BLE_HID_HOST_REPORTS];
static int32_t juno_ble_hid_host_reports = 0;

static char juno_ble_hid_host_name[JUNO_BLE_HID_HOST_NAME_BYTES];
static BLEAdvertisedDevice* volatile juno_ble_hid_host_found = nullptr;
static BLEClient* juno_ble_hid_host_client = nullptr;

static void juno_ble_hid_host_on_report(BLERemoteCharacteristic* characteristic, uint8_t* data, size_t length,
    bool isNotify) {
  static_cast<void>(isNotify);
  uint16_t handle = characteristic->getHandle();
  uint8_t id = 0;
  for (int32_t i = 0; i < juno_ble_hid_host_reports; i++) {
    if (juno_ble_hid_host_handles[i] == handle) id = juno_ble_hid_host_ids[i];
  }
  size_t kept = length < JUNO_BLE_HID_HOST_BYTES - 1 ? length : JUNO_BLE_HID_HOST_BYTES - 1;
  portENTER_CRITICAL(&juno_ble_hid_host_mux);
  if (juno_ble_hid_host_count < JUNO_BLE_HID_HOST_QUEUE) {
    JunoBleHidHostReport& report =
        juno_ble_hid_host_queue[(juno_ble_hid_host_head + juno_ble_hid_host_count) % JUNO_BLE_HID_HOST_QUEUE];
    report.bytes[0] = id;
    memcpy(report.bytes + 1, data, kept);
    report.length = static_cast<uint8_t>(kept + 1);
    juno_ble_hid_host_count++;
  }
  portEXIT_CRITICAL(&juno_ble_hid_host_mux);
}

class JunoBleHidHostScanCallbacks : public BLEAdvertisedDeviceCallbacks {
 public:
  void onResult(BLEAdvertisedDevice advertised) override {
    if (juno_ble_hid_host_found != nullptr || !advertised.haveName()) return;
    auto name = advertised.getName();
    if (strcmp(name.c_str(), juno_ble_hid_host_name) != 0) return;
    juno_ble_hid_host_found = new BLEAdvertisedDevice(advertised);
  }
};
static JunoBleHidHostScanCallbacks juno_ble_hid_host_scan_callbacks;

static bool juno_ble_hid_host_begin() {
  if (juno_ble_hid_host_client != nullptr) return true;
  if (!juno_add_on_begin()) return false;
  BLEDevice::init("juno");
  // Pair without a passkey, and remember the device: input devices only send reports over an encrypted link.
  BLESecurity::setCapability(ESP_IO_CAP_NONE);
  BLESecurity::setAuthenticationMode(true, false, true);
  juno_ble_hid_host_client = BLEDevice::createClient();
  return juno_ble_hid_host_client != nullptr;
}

static bool juno_ble_hid_host_expired(uint32_t started, int32_t timeoutMillis) {
  return timeoutMillis > 0 && millis() - started >= static_cast<uint32_t>(timeoutMillis);
}

// Waiting for the device to advertise can take all of the timeout, so it sleeps as a Java thread does: a native delay
// would keep this carrier, and with it every other thread placed there, such as a worker of the web server.
static void juno_ble_hid_host_wait(JunoNativeCall& call) {
  juno_native_return(call);
  juno_io_wait(10);
  juno_native_leave(call);
}

static bool juno_ble_hid_host_find(uint32_t started, int32_t timeoutMillis, JunoNativeCall& call) {
  delete juno_ble_hid_host_found;
  juno_ble_hid_host_found = nullptr;
  BLEScan* scan = BLEDevice::getScan();
  scan->clearResults();
  scan->setActiveScan(true);
  // With duplicates: a device's name often comes in a later report than its first one.
  scan->setAdvertisedDeviceCallbacks(&juno_ble_hid_host_scan_callbacks, true);
  scan->start(0, nullptr, false);
  while (juno_ble_hid_host_found == nullptr && !juno_ble_hid_host_expired(started, timeoutMillis)) {
    juno_ble_hid_host_wait(call);
  }
  scan->stop();
  scan->clearResults();
  // The scanner is shared: while it reports duplicates it keeps no results for BluetoothLe.scan().
  scan->setAdvertisedDeviceCallbacks(nullptr, false);
  return juno_ble_hid_host_found != nullptr;
}

static bool juno_ble_hid_host_subscribe() {
  if (!juno_ble_hid_host_client->secureConnection()) return false;
  BLERemoteService* hid = juno_ble_hid_host_client->getService(BLEUUID(static_cast<uint16_t>(0x1812)));
  if (hid == nullptr) return false;
  juno_ble_hid_host_reports = 0;
  for (auto& entry : *hid->getCharacteristicsByHandle()) {
    BLERemoteCharacteristic* report = entry.second;
    if (!report->canNotify() || !report->getUUID().equals(BLEUUID(static_cast<uint16_t>(0x2A4D)))) continue;
    if (juno_ble_hid_host_reports == JUNO_BLE_HID_HOST_REPORTS) break;
    uint8_t id = 0;
    BLERemoteDescriptor* reference = report->getDescriptor(BLEUUID(static_cast<uint16_t>(0x2908)));
    if (reference != nullptr) {
      auto value = reference->readValue();
      if (value.length() > 0) id = static_cast<uint8_t>(value.c_str()[0]);
    }
    juno_ble_hid_host_handles[juno_ble_hid_host_reports] = report->getHandle();
    juno_ble_hid_host_ids[juno_ble_hid_host_reports] = id;
    juno_ble_hid_host_reports++;
    report->registerForNotify(juno_ble_hid_host_on_report);
  }
  return juno_ble_hid_host_reports > 0;
}

static bool juno_ble_hid_host_open(int32_t timeoutMillis, JunoNativeCall& call) {
  if (!juno_ble_hid_host_begin()) return false;
  if (juno_ble_hid_host_client->isConnected()) juno_ble_hid_host_client->disconnect();
  uint32_t started = millis();
  while (!juno_ble_hid_host_expired(started, timeoutMillis)) {
    if (!juno_ble_hid_host_find(started, timeoutMillis, call)) return false;
    portENTER_CRITICAL(&juno_ble_hid_host_mux);
    juno_ble_hid_host_count = 0;
    portEXIT_CRITICAL(&juno_ble_hid_host_mux);
    if (juno_ble_hid_host_client->connectTimeout(juno_ble_hid_host_found, 5000)) {
      if (juno_ble_hid_host_subscribe()) return true;
      juno_ble_hid_host_client->disconnect();
    }
    delay(200);
  }
  return false;
}

extern "C" int32_t juno_ble_hid_host_connect(const char* name, int32_t timeoutMillis) {
  JunoIoGuard guard(JUNO_IO_BLE);
  strlcpy(juno_ble_hid_host_name, name, sizeof(juno_ble_hid_host_name));
  // Pairing takes seconds inside the BLE library, so the other threads run meanwhile where they can.
  JunoNativeCall call;
  juno_native_leave(call);
  bool connected = juno_ble_hid_host_open(timeoutMillis, call);
  juno_native_return(call);
  return connected ? 1 : 0;
}

extern "C" int32_t juno_ble_hid_host_is_connected() {
  return juno_ble_hid_host_client != nullptr && juno_ble_hid_host_client->isConnected() ? 1 : 0;
}

extern "C" int32_t juno_ble_hid_host_read(uint8_t* report, int32_t capacity) {
  int32_t copied = 0;
  portENTER_CRITICAL(&juno_ble_hid_host_mux);
  if (juno_ble_hid_host_count > 0) {
    const JunoBleHidHostReport& oldest = juno_ble_hid_host_queue[juno_ble_hid_host_head];
    copied = capacity < oldest.length ? capacity : oldest.length;
    for (int32_t i = 0; i < copied; i++) report[i] = oldest.bytes[i];
    juno_ble_hid_host_head = (juno_ble_hid_host_head + 1) % JUNO_BLE_HID_HOST_QUEUE;
    juno_ble_hid_host_count--;
  }
  portEXIT_CRITICAL(&juno_ble_hid_host_mux);
  return copied;
}

extern "C" void juno_ble_hid_host_disconnect() {
  JunoIoGuard guard(JUNO_IO_BLE);
  if (juno_ble_hid_host_client != nullptr) juno_ble_hid_host_client->disconnect();
}
