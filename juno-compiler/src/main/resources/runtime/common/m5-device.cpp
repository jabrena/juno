
static bool juno_m5_started = false;
static bool juno_m5_keyboard_started = false;

static void juno_m5_begin(bool keyboard) {
  if (!juno_m5_started) {
    M5Cardputer.begin(M5.config(), keyboard);
#if defined(ARDUINO_M5STACK_CHAIN_CAPTAIN)
    // Keep a double-click in the program's event stream instead of letting M5PM1 power the board off.
    M5Cardputer.In_I2C.bitOn(0x6E, 0x4A, 0x01, 100000);
#endif
    juno_m5_started = true;
    juno_m5_keyboard_started = keyboard;
  } else if (keyboard && !juno_m5_keyboard_started) {
    M5Cardputer.Keyboard.begin();
    juno_m5_keyboard_started = true;
  }
}
