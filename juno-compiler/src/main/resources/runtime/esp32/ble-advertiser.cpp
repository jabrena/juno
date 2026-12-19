
#include <BLEAdvertising.h>
#include <utility>

// BluetoothLe.advertise: the board's own legacy advertisement, exactly the flags structure (02 01 06) and then one
// manufacturer-specific structure with the program's bytes. Nothing else is added (no name, no scan response), so the
// bytes always start at byte 15 of the advertising PDU: a receiver that decodes the raw radio frame, such as a Mould
// King module, relies on that position, since the frame is pre-whitened for it. It runs over the BLE central's adapter,
// guard and started flag above.

// The core's advertising text type: Arduino String on the 3.x BLE library (M5Stack, LILYGO), std::string on 2.0.x
// (Nano ESP32, ESP32-CAM). Both take a pointer and a length, so the bytes may hold zeros.
using JunoBleAdvertisingText = decltype(std::declval<BLEAdvertisementData&>().getPayload());

static const int32_t JUNO_BLE_ADVERTISEMENT_BYTES = 26;
// 20 to 30 ms, in 0.625 ms units: a receiver that only hears one channel still gets a copy every few tens of ms.
static const uint16_t JUNO_BLE_ADVERTISING_MIN_INTERVAL = 32;
static const uint16_t JUNO_BLE_ADVERTISING_MAX_INTERVAL = 48;
static bool juno_ble_advertising = false;

extern "C" int32_t juno_ble_advertise(uint8_t* data, int32_t length) {
  JunoBleGuard juno_ble_guard;
  if (data == nullptr || length < 2 || length > JUNO_BLE_ADVERTISEMENT_BYTES) {
    return 0;
  }
  if (!juno_ble_started) {
    if (!juno_ble.begin()) {
      return 0;
    }
    juno_ble_started = true;
  }
  BLEAdvertisementData advertisement;
  advertisement.setFlags(0x06);
  advertisement.setManufacturerData(
      JunoBleAdvertisingText(reinterpret_cast<const char*>(data), static_cast<size_t>(length)));
  BLEAdvertising* advertising = BLEDevice::getAdvertising();
  // Stopped while the data changes, then started again: both builds take new data that way, whatever their state.
  if (juno_ble_advertising) {
    advertising->stop();
  }
  advertising->setScanResponse(false);
  advertising->setMinInterval(JUNO_BLE_ADVERTISING_MIN_INTERVAL);
  advertising->setMaxInterval(JUNO_BLE_ADVERTISING_MAX_INTERVAL);
  advertising->setAdvertisementData(advertisement);
  advertising->start();
  juno_ble_advertising = true;
  return 1;
}

extern "C" void juno_ble_stop_advertising() {
  JunoBleGuard juno_ble_guard;
  if (juno_ble_advertising) {
    BLEDevice::getAdvertising()->stop();
    juno_ble_advertising = false;
  }
}
