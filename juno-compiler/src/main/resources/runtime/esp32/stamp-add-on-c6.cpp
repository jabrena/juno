#include <esp32-hal-hosted.h>

// The CoreP4X's Wi-Fi and Bluetooth LE add-on, an ESP32-C6 that the core reaches with ESP-Hosted over SDIO. The core's
// build of ESP-Hosted restarts the board when the C6 does not answer, so it is only started once the C6 has answered a
// probe: SDIO's CMD5, clocked by hand, which every SDIO device answers with the voltages it accepts.
static bool juno_add_on_running = false;

static bool juno_add_on_clock() {
  digitalWrite(BOARD_SDIO_ESP_HOSTED_CLK, LOW);
  delayMicroseconds(3);
  digitalWrite(BOARD_SDIO_ESP_HOSTED_CLK, HIGH);
  bool bit = digitalRead(BOARD_SDIO_ESP_HOSTED_CMD) == HIGH;
  delayMicroseconds(3);
  return bit;
}

static bool juno_add_on_answers() {
  static const uint8_t command[] = {0xFF, 0x45, 0x00, 0x00, 0x00, 0x00, 0x5B};
  pinMode(BOARD_SDIO_ESP_HOSTED_CMD, OUTPUT);
  for (uint8_t value : command) {
    for (int bit = 7; bit >= 0; bit--) {
      digitalWrite(BOARD_SDIO_ESP_HOSTED_CLK, LOW);
      digitalWrite(BOARD_SDIO_ESP_HOSTED_CMD, (value >> bit) & 1);
      delayMicroseconds(3);
      digitalWrite(BOARD_SDIO_ESP_HOSTED_CLK, HIGH);
      delayMicroseconds(3);
    }
  }
  pinMode(BOARD_SDIO_ESP_HOSTED_CMD, INPUT_PULLUP);
  int wait = 0;
  while (juno_add_on_clock()) {
    if (++wait == 64) return false;
  }
  // The start bit has been read; the rest of the header is 0111111, then come the accepted voltages.
  uint32_t header = 0;
  for (int bit = 0; bit < 7; bit++) header = header << 1 | (juno_add_on_clock() ? 1 : 0);
  uint32_t voltages = 0;
  for (int bit = 0; bit < 32; bit++) voltages = voltages << 1 | (juno_add_on_clock() ? 1 : 0);
  for (int bit = 0; bit < 16; bit++) juno_add_on_clock();
  return header == 0x3F && (voltages & 0xFFFFFF) != 0;
}

static bool juno_add_on_begin() {
  if (juno_add_on_running) return true;
  pinMode(BOARD_SDIO_ESP_HOSTED_CLK, OUTPUT);
  for (int pin : {BOARD_SDIO_ESP_HOSTED_CMD, BOARD_SDIO_ESP_HOSTED_D0, BOARD_SDIO_ESP_HOSTED_D1,
                  BOARD_SDIO_ESP_HOSTED_D2, BOARD_SDIO_ESP_HOSTED_D3}) {
    pinMode(pin, INPUT_PULLUP);
  }
  pinMode(BOARD_SDIO_ESP_HOSTED_RESET, OUTPUT);
  digitalWrite(BOARD_SDIO_ESP_HOSTED_RESET, LOW);
  delay(10);
  digitalWrite(BOARD_SDIO_ESP_HOSTED_RESET, HIGH);
  // The C6 needs some hundred milliseconds to start its firmware.
  uint32_t start = millis();
  while (!juno_add_on_answers()) {
    if (millis() - start > 2500) return false;
    delay(50);
  }
  juno_add_on_running = hostedInitWiFi();
  return juno_add_on_running;
}

extern "C" int32_t juno_stamp_add_on_c6_begin() {
  return juno_add_on_begin() ? 1 : 0;
}
