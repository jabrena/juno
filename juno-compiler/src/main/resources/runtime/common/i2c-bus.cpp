// Numbered I2C buses: bus n is the core's Wire n (Wire, Wire1, ...). The cores give their buses different classes
// (TwoWire, MbedI2C), so each operation is a functor applied to the selected instance. A bus the core lacks behaves as
// a device that never answers: begin does nothing and every transfer returns -1.
struct JunoI2cBusWriteRegister {
  int32_t address;
  int32_t reg;
  int32_t value;

  template <typename Wire> int32_t operator()(Wire& wire) const {
    wire.beginTransmission(static_cast<uint8_t>(address));
    wire.write(static_cast<uint8_t>(reg));
    wire.write(static_cast<uint8_t>(value));
    return wire.endTransmission() == 0 ? 0 : -1;
  }
};

// Reads count (1 or 2) bytes from reg, little endian; -1 if the device did not answer.
struct JunoI2cBusReadRegister {
  int32_t address;
  int32_t reg;
  uint8_t count;

  template <typename Wire> int32_t operator()(Wire& wire) const {
    wire.beginTransmission(static_cast<uint8_t>(address));
    wire.write(static_cast<uint8_t>(reg));
    if (wire.endTransmission(false) != 0) {
      return -1;
    }
    if (wire.requestFrom(static_cast<uint8_t>(address), count) != count) {
      return -1;
    }
    int32_t value = 0;
    for (uint8_t i = 0; i < count; i++) {
      value |= static_cast<int32_t>(wire.read() & 0xFF) << (8 * i);
    }
    return value;
  }
};

// Sends length bytes with no register address; length 0 only probes the address. Returns length, or -1.
struct JunoI2cBusWrite {
  int32_t address;
  int8_t* data;
  int32_t length;

  template <typename Wire> int32_t operator()(Wire& wire) const {
    wire.beginTransmission(static_cast<uint8_t>(address));
    for (int32_t i = 0; i < length; i++) {
      wire.write(static_cast<uint8_t>(data[i]));
    }
    return wire.endTransmission() == 0 ? length : -1;
  }
};

// Fills length bytes of buffer from the device; -1 if it did not answer, leaving buffer untouched.
struct JunoI2cBusRead {
  int32_t address;
  int8_t* buffer;
  int32_t length;

  template <typename Wire> int32_t operator()(Wire& wire) const {
    if (wire.requestFrom(static_cast<uint8_t>(address), static_cast<uint8_t>(length)) != length) {
      return -1;
    }
    for (int32_t i = 0; i < length; i++) {
      buffer[i] = static_cast<int8_t>(wire.read());
    }
    return length;
  }
};

template <typename Action> static int32_t juno_i2c_bus_apply(int32_t bus, const Action& action) {
  switch (bus) {
${JUNO_I2C_BUS_CASES}    default:
      return -1;
  }
}

extern "C" void juno_i2c_bus_begin(int32_t bus) {
  switch (bus) {
${JUNO_I2C_BUS_BEGIN_CASES}    default:
      break;
  }
}

extern "C" void juno_i2c_bus_write_register(int32_t bus, int32_t address, int32_t reg, int32_t value) {
  juno_i2c_bus_apply(bus, JunoI2cBusWriteRegister{address, reg, value});
}

extern "C" int32_t juno_i2c_bus_read_register(int32_t bus, int32_t address, int32_t reg) {
  return juno_i2c_bus_apply(bus, JunoI2cBusReadRegister{address, reg, 1});
}

extern "C" int32_t juno_i2c_bus_read_register16(int32_t bus, int32_t address, int32_t reg) {
  return juno_i2c_bus_apply(bus, JunoI2cBusReadRegister{address, reg, 2});
}

extern "C" int32_t juno_i2c_bus_write(int32_t bus, int32_t address, int8_t* data, int32_t length) {
  return juno_i2c_bus_apply(bus, JunoI2cBusWrite{address, data, length});
}

extern "C" int32_t juno_i2c_bus_read(int32_t bus, int32_t address, int8_t* buffer, int32_t length) {
  return juno_i2c_bus_apply(bus, JunoI2cBusRead{address, buffer, length});
}
