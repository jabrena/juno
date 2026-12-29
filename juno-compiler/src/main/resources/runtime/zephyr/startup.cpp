#include <soc.h>
#include <zephyr/kernel.h>

// The router in Linux keeps a restarted board's listener, with the accept that was waiting on it. The new program could
// not open the port again, and the late answer to the old accept, which nothing waits for, stops the bridge for good,
// and Serial with it. So the listener's number stays in the last word of the backup SRAM, which a restart and an upload
// leave alone (the backup registers are cleared), for the next program to close it.
static constexpr uint32_t JUNO_BRIDGE_LISTENER_MARK = 0x4A550000u;  // "JU", above the 16-bit number

static volatile uint32_t& juno_bridge_kept_listener() {
  RCC->AHB1ENR |= RCC_AHB1ENR_BKPSRAMEN;
  (void) RCC->AHB1ENR;
  return *reinterpret_cast<volatile uint32_t*>(DT_REG_ADDR(DT_NODELABEL(backup_sram))
      + DT_REG_SIZE(DT_NODELABEL(backup_sram)) - sizeof(uint32_t));
}

static void juno_bridge_remember_listener(uint32_t listener) {
  juno_bridge_kept_listener() = listener <= 0xFFFFu ? JUNO_BRIDGE_LISTENER_MARK | listener : 0u;
}

static void juno_bridge_forget_listener() {
  juno_bridge_kept_listener() = 0u;
}

// Sent before the bridge runs, straight on its serial port: every answer is thrown away, that of the old accept included.
static void juno_bridge_close_old_listener() {
  uint32_t kept = juno_bridge_kept_listener();
  if ((kept & 0xFFFF0000u) != JUNO_BRIDGE_LISTENER_MARK) return;
  juno_bridge_forget_listener();
  ARDUINO_ROUTER_SERIAL.begin(115200);
  // Text first, as the bridge's own greeting does: it ends a message the old program may have left half sent.
  ARDUINO_ROUTER_SERIAL.print("Juno closes its old listener");
  // A MessagePack-RPC request: [0, 0, "tcp/closeListener", [listener]].
  const uint8_t head[] = {0x94, 0x00, 0x00, 0xB1};
  const uint8_t tail[] = {0x91, 0xCD, static_cast<uint8_t>(kept >> 8), static_cast<uint8_t>(kept)};
  ARDUINO_ROUTER_SERIAL.write(head, sizeof(head));
  ARDUINO_ROUTER_SERIAL.print("tcp/closeListener");
  ARDUINO_ROUTER_SERIAL.write(tail, sizeof(tail));
  unsigned long started = millis();
  unsigned long lastByte = started;
  while (millis() - lastByte < 100 && millis() - started < 1000) {
    if (ARDUINO_ROUTER_SERIAL.available()) {
      ARDUINO_ROUTER_SERIAL.read();
      lastByte = millis();
    } else {
      k_msleep(1);
    }
  }
}

// The core calls this before setup(). Serial goes through the bridge too, so a program's first Serial.begin starts it.
void initVariant(void) {
  juno_bridge_close_old_listener();
}

