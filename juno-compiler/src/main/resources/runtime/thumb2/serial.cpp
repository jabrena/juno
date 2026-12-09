${JUNO_LED_MATRIX_FUNCTIONS}extern "C" void juno_serial_begin(int32_t baud) {
  Serial.begin(static_cast<unsigned long>(baud));
#if defined(ARDUINO_ARCH_ESP32) && ARDUINO_USB_CDC_ON_BOOT
  // On an ESP32's USB serial, a write waits for the host to read: up to 2 s each (20 x 100 ms) while the port is
  // closed but the cable still plugged in, which freezes a program that prints. Output nobody reads is dropped instead.
  Serial.setTxTimeoutMs(0);
#endif
}

extern "C" int32_t juno_serial_available() {
  return Serial.available();
}

extern "C" int32_t juno_serial_read() {
  return Serial.read();
}

extern "C" void juno_serial_print(int32_t value) {
  Serial.print(value);
}

extern "C" void juno_serial_println(int32_t value) {
  Serial.println(value);
}

extern "C" void juno_serial_print_long(int64_t value) {
  Serial.print(static_cast<long long>(value));
}

extern "C" void juno_serial_println_long(int64_t value) {
  Serial.println(static_cast<long long>(value));
}

extern "C" JUNO_ASM_ABI void juno_serial_print_float(float value) {
  Serial.print(static_cast<double>(value));
}

extern "C" JUNO_ASM_ABI void juno_serial_println_float(float value) {
  Serial.println(static_cast<double>(value));
}

extern "C" JUNO_ASM_ABI void juno_serial_print_double(double value) {
  Serial.print(value);
}

extern "C" JUNO_ASM_ABI void juno_serial_println_double(double value) {
  Serial.println(value);
}

// A runtime String (e.g. Throwable.getMessage()) may be null; Java prints "null".
extern "C" void juno_serial_print_str(const char* value) {
  Serial.print(value != nullptr ? value : "null");
}

extern "C" void juno_serial_println_str(const char* value) {
  Serial.println(value != nullptr ? value : "null");
}
