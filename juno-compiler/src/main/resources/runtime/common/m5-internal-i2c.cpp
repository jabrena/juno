// The Cardputer's internal I2C bus, m5::In_I2C, which M5Unified opens in M5Cardputer.begin and shares with the
// keyboard and the Caps on the Cap-Bus (such as Cap LoRa-1262's IO expander). Going through M5Unified's own bus object
// keeps one owner for the I2C peripheral. Every call starts the M5 device first, as the other M5 bindings do.
static const uint32_t JUNO_M5_INTERNAL_I2C_HZ = 400000;

extern "C" void juno_m5_internal_i2c_write_register(int32_t address, int32_t reg, int32_t value) {
  juno_m5_begin(false);
  m5::In_I2C.writeRegister8(static_cast<uint8_t>(address), static_cast<uint8_t>(reg), static_cast<uint8_t>(value),
                            JUNO_M5_INTERNAL_I2C_HZ);
}

// Reads count (1 or 2) bytes from reg, little endian; -1 if the device did not answer.
static int32_t juno_m5_internal_i2c_read_bytes(int32_t address, int32_t reg, size_t count) {
  juno_m5_begin(false);
  uint8_t bytes[2] = {0, 0};
  if (!m5::In_I2C.readRegister(static_cast<uint8_t>(address), static_cast<uint8_t>(reg), bytes, count,
                               JUNO_M5_INTERNAL_I2C_HZ)) {
    return -1;
  }
  return static_cast<int32_t>(bytes[0]) | (count == 2 ? static_cast<int32_t>(bytes[1]) << 8 : 0);
}

extern "C" int32_t juno_m5_internal_i2c_read_register(int32_t address, int32_t reg) {
  return juno_m5_internal_i2c_read_bytes(address, reg, 1);
}

extern "C" int32_t juno_m5_internal_i2c_read_register16(int32_t address, int32_t reg) {
  return juno_m5_internal_i2c_read_bytes(address, reg, 2);
}

// Sends length bytes with no register address; length 0 only probes the address. Returns length, or -1.
extern "C" int32_t juno_m5_internal_i2c_write(int32_t address, int8_t* data, int32_t length) {
  juno_m5_begin(false);
  bool ok = m5::In_I2C.start(static_cast<uint8_t>(address), false, JUNO_M5_INTERNAL_I2C_HZ);
  if (ok && length > 0) {
    ok = m5::In_I2C.write(reinterpret_cast<const uint8_t*>(data), static_cast<size_t>(length));
  }
  return m5::In_I2C.stop() && ok ? length : -1;
}

// Fills length bytes of buffer from the device; -1 if it did not answer.
extern "C" int32_t juno_m5_internal_i2c_read(int32_t address, int8_t* buffer, int32_t length) {
  juno_m5_begin(false);
  if (length <= 0) return 0;
  bool ok = m5::In_I2C.start(static_cast<uint8_t>(address), true, JUNO_M5_INTERNAL_I2C_HZ)
            && m5::In_I2C.read(reinterpret_cast<uint8_t*>(buffer), static_cast<size_t>(length), true);
  return m5::In_I2C.stop() && ok ? length : -1;
}
