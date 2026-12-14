// Numbered hardware serial ports: port n is the core's Serial n. The cores give their ports different classes (UART,
// HardwareSerial), so each operation is a functor applied to the selected instance. A port the core lacks behaves as
// a line where nothing arrives: begin and write do nothing, available returns 0 and read -1.
struct JunoUartBegin {
  int32_t baud;

  template <typename Port> int32_t operator()(Port& port) const {
    port.begin(static_cast<unsigned long>(baud));
    return 0;
  }
};

// Opens the port on chosen RX and TX pins where the core can route them; a core with fixed pins ignores them.
struct JunoUartBeginPins {
  int32_t baud;
  int32_t rx;
  int32_t tx;

  template <typename Port> int32_t operator()(Port& port) const {
    (void) rx;
    (void) tx;
    ${JUNO_UART_BEGIN_ON_PINS}
    return 0;
  }
};

struct JunoUartAvailable {
  template <typename Port> int32_t operator()(Port& port) const {
    return static_cast<int32_t>(port.available());
  }
};

struct JunoUartRead {
  template <typename Port> int32_t operator()(Port& port) const {
    return static_cast<int32_t>(port.read());
  }
};

struct JunoUartWrite {
  int8_t* data;
  int32_t length;

  template <typename Port> int32_t operator()(Port& port) const {
    return static_cast<int32_t>(port.write(reinterpret_cast<const uint8_t*>(data), static_cast<size_t>(length)));
  }
};

template <typename Action> static int32_t juno_uart_apply(int32_t port, const Action& action, int32_t missing) {
  switch (port) {
${JUNO_UART_CASES}    default:
      return missing;
  }
}

extern "C" void juno_uart_begin(int32_t port, int32_t baud) {
  juno_uart_apply(port, JunoUartBegin{baud}, 0);
}

extern "C" void juno_uart_begin_pins(int32_t port, int32_t baud, int32_t rx, int32_t tx) {
  juno_uart_apply(port, JunoUartBeginPins{baud, rx, tx}, 0);
}

extern "C" int32_t juno_uart_available(int32_t port) {
  return juno_uart_apply(port, JunoUartAvailable{}, 0);
}

extern "C" int32_t juno_uart_read(int32_t port) {
  return juno_uart_apply(port, JunoUartRead{}, -1);
}

extern "C" void juno_uart_write(int32_t port, int32_t value) {
  int8_t byte = static_cast<int8_t>(value);
  juno_uart_apply(port, JunoUartWrite{&byte, 1}, 0);
}

extern "C" int32_t juno_uart_write_buffer(int32_t port, int8_t* data, int32_t length) {
  return juno_uart_apply(port, JunoUartWrite{data, length}, 0);
}
