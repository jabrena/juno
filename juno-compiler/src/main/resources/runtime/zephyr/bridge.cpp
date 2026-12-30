#ifndef JUNO_BRIDGE
#define JUNO_BRIDGE
#include <Arduino_RouterBridge.h>

// Not from a static constructor: Zephyr and Linux are not ready then, and the board hangs at boot. Starting a bridge
// that already runs, as Serial.begin leaves it, would reset the locks its threads hold.
static bool juno_bridge_start() {
  return Bridge || Bridge.begin();
}
#endif
