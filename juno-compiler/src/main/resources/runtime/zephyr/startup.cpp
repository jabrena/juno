#include <soc.h>
#include <string.h>
#include <zephyr/kernel.h>

// The router in Linux keeps a restarted board's sockets. The new program could not open their ports again, and the late
// answer to an accept the old one was waiting on, which nothing waits for now, stops the bridge for good, and Serial with
// it. So the number of each socket stays at the end of the backup SRAM, which a restart and an upload leave alone (the
// backup registers are cleared), for the next program to close it.
static constexpr uint32_t JUNO_KEPT_LISTENER = 0u;
static constexpr uint32_t JUNO_KEPT_UDP = 1u;
static constexpr uint32_t JUNO_KEPT_SNTP = 2u;
static constexpr uint32_t JUNO_KEPT_SLOTS = 3u;
static constexpr uint32_t JUNO_BRIDGE_MESSAGE_BYTES = 256u;
static constexpr uint32_t JUNO_KEPT_MARK = 0x4A550000u;  // "JU", above the 16-bit number

static volatile uint32_t& juno_bridge_kept(uint32_t slot) {
  RCC->AHB1ENR |= RCC_AHB1ENR_BKPSRAMEN;
  (void) RCC->AHB1ENR;
  return *reinterpret_cast<volatile uint32_t*>(DT_REG_ADDR(DT_NODELABEL(backup_sram))
      + DT_REG_SIZE(DT_NODELABEL(backup_sram)) - (slot + 1u) * sizeof(uint32_t));
}

static void juno_bridge_remember(uint32_t slot, uint32_t number) {
  juno_bridge_kept(slot) = number <= 0xFFFFu ? JUNO_KEPT_MARK | number : 0u;
}

static void juno_bridge_forget(uint32_t slot) {
  juno_bridge_kept(slot) = 0u;
}

// Sent before the bridge runs, straight on its serial port: every answer is thrown away, that of the old accept included.
static void juno_bridge_close_old_sockets() {
  bool closing = false;
  for (uint32_t slot = 0u; slot < JUNO_KEPT_SLOTS; slot++) {
    uint32_t kept = juno_bridge_kept(slot);
    if ((kept & 0xFFFF0000u) != JUNO_KEPT_MARK) continue;
    juno_bridge_forget(slot);
    if (!closing) {
      closing = true;
      ARDUINO_ROUTER_SERIAL.begin(115200);
      // Text first, as the bridge's own greeting does: it ends a message the old program may have left half sent. As
      // long as the bridge's longest message, or the rest of that one would take in the requests below as well.
      for (uint32_t sent = 0u; sent < JUNO_BRIDGE_MESSAGE_BYTES; sent++) ARDUINO_ROUTER_SERIAL.print(" ");
    }
    // A MessagePack-RPC request: [0, slot, method, [number]].
    const char* method = slot == JUNO_KEPT_LISTENER ? "tcp/closeListener" : "udp/close";
    const uint8_t head[] = {0x94, 0x00, static_cast<uint8_t>(slot), static_cast<uint8_t>(0xA0u | strlen(method))};
    const uint8_t tail[] = {0x91, 0xCD, static_cast<uint8_t>(kept >> 8), static_cast<uint8_t>(kept)};
    ARDUINO_ROUTER_SERIAL.write(head, sizeof(head));
    ARDUINO_ROUTER_SERIAL.print(method);
    ARDUINO_ROUTER_SERIAL.write(tail, sizeof(tail));
  }
  if (!closing) return;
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
  juno_bridge_close_old_sockets();
}

