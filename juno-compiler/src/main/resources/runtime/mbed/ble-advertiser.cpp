
// BluetoothLe.advertise on ArduinoBLE (the Portenta H7's Murata module through Cordio): the board's own legacy
// advertisement, exactly the flags structure (02 01 06) and then one manufacturer-specific structure with the program's
// bytes, set as ArduinoBLE's raw advertising data so the library adds nothing else (no name, no service UUID). The bytes
// therefore start at byte 15 of the advertising PDU, as on the ESP32 boards: a receiver that decodes the raw radio frame,
// such as a Mould King module, relies on that position. It runs over the BLE central's guard and started flag above.

static const int32_t JUNO_BLE_ADVERTISEMENT_BYTES = 26;
// 20 ms, in 0.625 ms units: a receiver that only hears one channel still gets a copy every few tens of ms.
static const uint16_t JUNO_BLE_ADVERTISING_INTERVAL = 32;
static bool juno_ble_advertising = false;
static uint8_t juno_ble_advertising_bytes[3 + 2 + JUNO_BLE_ADVERTISEMENT_BYTES];

extern "C" int32_t juno_ble_advertise(uint8_t* data, int32_t length) {
  JunoBleGuard juno_ble_guard;
  if (data == nullptr || length < 2 || length > JUNO_BLE_ADVERTISEMENT_BYTES) {
    return 0;
  }
  if (!juno_ble_started) {
    if (!BLE.begin()) {
      return 0;
    }
    juno_ble_started = true;
  }
  juno_ble_advertising_bytes[0] = 0x02;
  juno_ble_advertising_bytes[1] = 0x01;
  juno_ble_advertising_bytes[2] = 0x06;
  juno_ble_advertising_bytes[3] = static_cast<uint8_t>(length + 1);
  juno_ble_advertising_bytes[4] = 0xFF;
  memcpy(juno_ble_advertising_bytes + 5, data, static_cast<size_t>(length));
  // Stopped while the data changes, then started again, so the controller takes the new bytes.
  if (juno_ble_advertising) {
    BLE.stopAdvertise();
  }
  BLEAdvertisingData advertisement;
  advertisement.setRawData(juno_ble_advertising_bytes, 5 + length);
  BLE.setAdvertisingData(advertisement);
  BLE.setAdvertisingInterval(JUNO_BLE_ADVERTISING_INTERVAL);
  juno_ble_advertising = BLE.advertise() == 1;
  juno_ble_poll();
  return juno_ble_advertising ? 1 : 0;
}

extern "C" void juno_ble_stop_advertising() {
  JunoBleGuard juno_ble_guard;
  if (juno_ble_advertising) {
    BLE.stopAdvertise();
    juno_ble_advertising = false;
  }
}
