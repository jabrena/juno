
// BluetoothLe.scan: listen to every advertising device for a while, without connecting, and keep a bounded list of
// the devices heard (address, advertised name, latest signal strength, manufacturer data), strongest first. It runs over the same
// central, guard and wait as the BLE central above, through the core's BLEDevice and BLE names (BleNames).

static const int JUNO_BLE_SCAN_SLOTS = 24;
static const int JUNO_BLE_SCAN_ADDRESS_BYTES = 18;
static const int JUNO_BLE_SCAN_NAME_BYTES = 32;
// A whole legacy advertisement's payload: no manufacturer data can be longer.
static const int JUNO_BLE_SCAN_MANUFACTURER_BYTES = 31;

struct JunoBleScanned {
  char address[JUNO_BLE_SCAN_ADDRESS_BYTES];
  char name[JUNO_BLE_SCAN_NAME_BYTES];
  int32_t rssi;
  uint8_t manufacturer[JUNO_BLE_SCAN_MANUFACTURER_BYTES];
  int32_t manufacturerLength;
};

static JunoBleScanned juno_ble_scanned[JUNO_BLE_SCAN_SLOTS];
static int32_t juno_ble_scanned_count = 0;

static void juno_ble_scan_copy(char* destination, const char* source, int32_t capacity) {
  int32_t i = 0;
  while (source != nullptr && source[i] != '\0' && i < capacity - 1) {
    destination[i] = source[i];
    i++;
  }
  destination[i] = '\0';
}

// The report's manufacturer data, when it carries some: an advertisement and its scan response usually differ, and only
// one of them carries the data, so a report without any keeps what an earlier one brought.
static void juno_ble_scan_keep_manufacturer(JunoBleScanned& slot, BLEDevice& candidate) {
  int32_t length = candidate.manufacturerDataLength();
  if (length <= 0) {
    return;
  }
  int32_t wanted = length < JUNO_BLE_SCAN_MANUFACTURER_BYTES ? length : JUNO_BLE_SCAN_MANUFACTURER_BYTES;
  slot.manufacturerLength = candidate.manufacturerData(slot.manufacturer, wanted);
}

// A device already listed takes the newest signal strength, and its name once one is heard (a name often arrives only
// in the scan response, after the first advertisement); a new device takes a free slot, if any is left.
static void juno_ble_scan_record(BLEDevice& candidate, const char* address, const char* name, int32_t rssi) {
  if (address == nullptr || address[0] == '\0') {
    return;
  }
  for (int32_t i = 0; i < juno_ble_scanned_count; i++) {
    if (strcmp(juno_ble_scanned[i].address, address) == 0) {
      juno_ble_scanned[i].rssi = rssi;
      if (juno_ble_scanned[i].name[0] == '\0') {
        juno_ble_scan_copy(juno_ble_scanned[i].name, name, JUNO_BLE_SCAN_NAME_BYTES);
      }
      juno_ble_scan_keep_manufacturer(juno_ble_scanned[i], candidate);
      return;
    }
  }
  if (juno_ble_scanned_count == JUNO_BLE_SCAN_SLOTS) {
    return;
  }
  JunoBleScanned& slot = juno_ble_scanned[juno_ble_scanned_count++];
  juno_ble_scan_copy(slot.address, address, JUNO_BLE_SCAN_ADDRESS_BYTES);
  juno_ble_scan_copy(slot.name, name, JUNO_BLE_SCAN_NAME_BYTES);
  slot.rssi = rssi;
  slot.manufacturerLength = 0;
  juno_ble_scan_keep_manufacturer(slot, candidate);
}

// Strongest first; an insertion sort keeps devices of equal strength in the order they were heard.
static void juno_ble_scan_sort() {
  for (int32_t i = 1; i < juno_ble_scanned_count; i++) {
    JunoBleScanned moving = juno_ble_scanned[i];
    int32_t j = i - 1;
    while (j >= 0 && juno_ble_scanned[j].rssi < moving.rssi) {
      juno_ble_scanned[j + 1] = juno_ble_scanned[j];
      j--;
    }
    juno_ble_scanned[j + 1] = moving;
  }
}

static int32_t juno_ble_scan_copy_out(const char* text, uint8_t* buffer, int32_t capacity) {
  if (buffer == nullptr) {
    return 0;
  }
  int32_t count = 0;
  while (text[count] != '\0' && count < capacity) {
    buffer[count] = static_cast<uint8_t>(text[count]);
    count++;
  }
  return count;
}

extern "C" int32_t juno_ble_scan(int32_t durationMillis) {
  JunoBleGuard juno_ble_guard;
  juno_ble_scanned_count = 0;
  if (!juno_ble_started) {
    if (!BLE.begin()) {
      return -1;
    }
    juno_ble_started = true;
  }
  // With duplicates, so each device's signal strength stays current and a late scan response still brings its name.
  if (!BLE.scan(true)) {
    return -1;
  }
  uint32_t duration = durationMillis > 0 ? static_cast<uint32_t>(durationMillis) : 0;
  uint32_t started = millis();
  // Once the window closes, the reports already waiting are still read, but at most a list's worth of them, so a busy
  // channel cannot hold the call open.
  int32_t late = 0;
  while (true) {
    bool open = millis() - started < duration;
    if (!open && late++ >= JUNO_BLE_SCAN_SLOTS) {
      break;
    }
    BLEDevice candidate = BLE.available();
    if (!candidate) {
      if (!open) {
        break;
      }
      juno_ble_wait();
      continue;
    }
    String address = candidate.address();
    String name = candidate.localName();
    juno_ble_scan_record(candidate, address.c_str(), name.c_str(), candidate.rssi());
  }
  BLE.stopScan();
  juno_ble_scan_sort();
  return juno_ble_scanned_count;
}

extern "C" int32_t juno_ble_scanned_address(int32_t index, uint8_t* buffer, int32_t capacity) {
  JunoBleGuard juno_ble_guard;
  if (index < 0 || index >= juno_ble_scanned_count) {
    return 0;
  }
  return juno_ble_scan_copy_out(juno_ble_scanned[index].address, buffer, capacity);
}

extern "C" int32_t juno_ble_scanned_name(int32_t index, uint8_t* buffer, int32_t capacity) {
  JunoBleGuard juno_ble_guard;
  if (index < 0 || index >= juno_ble_scanned_count) {
    return 0;
  }
  return juno_ble_scan_copy_out(juno_ble_scanned[index].name, buffer, capacity);
}

extern "C" int32_t juno_ble_scanned_rssi(int32_t index) {
  JunoBleGuard juno_ble_guard;
  if (index < 0 || index >= juno_ble_scanned_count) {
    return 0;
  }
  return juno_ble_scanned[index].rssi;
}

extern "C" int32_t juno_ble_scanned_manufacturer_data(int32_t index, uint8_t* buffer, int32_t capacity) {
  JunoBleGuard juno_ble_guard;
  if (index < 0 || index >= juno_ble_scanned_count || buffer == nullptr) {
    return 0;
  }
  const JunoBleScanned& slot = juno_ble_scanned[index];
  int32_t count = slot.manufacturerLength < capacity ? slot.manufacturerLength : capacity;
  for (int32_t i = 0; i < count; i++) {
    buffer[i] = slot.manufacturer[i];
  }
  return count;
}
