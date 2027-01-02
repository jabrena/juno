package io.github.jabrena.juno.backend.runtime.spi;

import io.github.jabrena.juno.backend.runtime.RuntimeShim;

/**
 * An optional part of the generated runtime shim, recorded while lowering the program's IR and
 * consulted by {@link RuntimeShim} so each include and helper block is emitted only when some
 * generated code actually calls into it.
 *
 * @since 0.1.0
 */
public enum ShimFeature {
    /** {@code LedMatrix}: the board's {@code Arduino_LED_Matrix} library, with the core-bundled header. */
    LED_MATRIX,
    /** Shared one-time initialization for M5Stack Cardputer peripherals. */
    M5_DEVICE,
    /** The M5Stack Cardputer's built-in color display. */
    M5_DISPLAY,
    /** The M5Stack Cardputer's built-in keyboard. */
    M5_KEYBOARD,
    /** The M5Stack Cardputer's built-in speaker. */
    M5_AUDIO,
    /** The Chain Captain's onboard microphone. */
    M5_MICROPHONE,
    /** The CoreP4X's two microphones, captured together. */
    M5_STEREO_MICROPHONE,
    /** The CoreP4X's touch panel. */
    M5_TOUCH,
    /** The Chain Captain's PMIC-managed power button. */
    M5_BUTTON,
    /** The M5Stack Cardputer's built-in battery. */
    M5_BATTERY,
    /** The M5Stack Cardputer's internal I2C bus ({@code m5::In_I2C}), shared with its keyboard and caps. */
    M5_INTERNAL_I2C,
    M5_RTC,
    MOUSE,
    SERVO,
    /** {@code NativeBluetoothLe}: the board's BLE central (scan, connect, one characteristic) over the core's BLE library. */
    BLUETOOTH_LE,
    /** {@code BluetoothLe.scan}: the list of every advertising device, over {@link #BLUETOOTH_LE}'s central. */
    BLUETOOTH_LE_SCAN,
    /** {@code BluetoothLe.advertise}: the board's own advertisement, over {@link #BLUETOOTH_LE}'s radio. */
    BLUETOOTH_LE_ADVERTISING,
    /** {@code NativeBluetoothKeyboard}: a BLE HID keyboard (HID over GATT) over the core's BLE library. */
    BLUETOOTH_KEYBOARD,
    /** {@code NativeBluetoothHidHost}: the host of a BLE input device over the core's BLE library. */
    BLUETOOTH_HID_HOST,
    /** {@code NativeOta}: over-the-air firmware updates (ESP-IDF OTA on the ESP32 cores, the bootloader on Mbed). */
    OTA,
    /** {@code MCU.getCamera()}: the AI Thinker ESP32-CAM's OV2640 through the core's {@code esp_camera} driver. */
    CAMERA,
    /** Explicit external-memory byte buffers on boards with PSRAM or SDRAM. */
    PSRAM,
    /** {@code ParallelBus}: eight data pins and a strobe, written through the core's GPIO port registers. */
    PARALLEL_BUS,
    /** {@code Infrared}: bit-banged framed bytes over a 38 kHz IR receiver and LED, no library. */
    INFRARED,
    /** {@code I2c}: register access on the primary {@code Wire} bus, with the core-bundled library. */
    I2C,
    /** {@code NativeI2cBus}: register access on one of the core's numbered {@code Wire} buses, chosen at run time. */
    I2C_BUS,
    /** {@code NativeUart}: one of the core's numbered hardware serial ports ({@code Serial1}...), chosen at run time. */
    UART,
    /** Portenta H7's NXP SE050C2 through Arduino's SE05X library. */
    SE050,
    /** {@code NativeUsbHost}: the board's full-speed USB controller in host mode, through the core's USB host library. */
    USB_HOST,

    /** Named secrets in an ESP32 board's non-volatile storage, through the core's Preferences library. */
    NVS,
    /** Named secrets behind Juno's TrustZone secure firmware on the Pico 2 W, through its gateway. */
    PICO_TRUSTZONE,
    /** Named secrets in an AVR UNO's on-chip EEPROM, through the core's EEPROM library. */
    EEPROM,
    /** {@code Spi}: full-duplex byte transfers on the primary {@code SPI} bus, with the core-bundled library. */
    SPI,
    /** Runtime parsing and board-specific resolution of {@code Gpio.digitalPin}/{@code analogPin} names. */
    GPIO_PIN_LOOKUP,
    /** {@code Gpio.pulseIn}: one pulse timed by the core's {@code pulseIn}, so a thread switch cannot stretch it. */
    GPIO_PULSE_IN,
    WIFI,
    UDP,
    /** Caller-owned, single-connection TCP transport. */
    TCP,
    /** {@code java.net} datagram handles ({@code InetAddress}, {@code DatagramPacket}, {@code DatagramSocket}) over UDP. */
    DATAGRAM,
    /** {@code java.net.Socket} and its {@code OutputStream}/{@code InputStream} over one caller-owned TCP connection. */
    SOCKET,
    /** Board-side {@code InputStream}s, such as an HTTP server's request body: {@code common/streams.cpp}. */
    INPUT_STREAMS,
    /** Telling a program's own {@code InputStream} objects from runtime handles: {@code common/program-streams.cpp}. */
    PROGRAM_INPUT_STREAMS,
    SD,
    /** {@code java.io.RandomAccessFile} over the SD open-file table; raises JDK exceptions, so it needs {@link #EXCEPTIONS}. */
    RANDOM_ACCESS_FILE,
    LONG,
    FLOAT,
    DOUBLE,
    HTTP,
    HTTPS,
    HTTPS_REQUEST_TEXT,
    HTTP_REQUEST_TEXT,
    HTTPS_REQUEST_TEXT_BODY,
    HTTP_REQUEST_TEXT_BODY,
    /** {@code BodyHandlers.ofInputStream()}: {@code common/http-response-stream.cpp}, a body read from its connection. */
    HTTP_RESPONSE_STREAM,
    HTTPS_RESPONSE_OPEN,
    HTTP_RESPONSE_OPEN,
    HTTP_TIMEOUT,
    HTTPS_TRUSTED_CERTIFICATE,
    HTTPS_SPKI_PINNING,
    HTTP_SERVER,
    HTTP_SERVER_HEADERS,
    /** {@code HttpExchange.getRequestBody()}: {@code common/http-server-request-body.cpp} over the streams table. */
    HTTP_SERVER_REQUEST_BODY,
    /** {@code HttpExchange}'s response: {@code common/http-server-response.cpp}, written straight to the client. */
    HTTP_SERVER_RESPONSE,
    SMTP,
    SMTP_TLS,
    POP3,
    RUNTIME_STRINGS,
    STRING_FROM_BYTES,
    STRING_BUILDER,
    /** The board-side {@code java.lang.System.arraycopy} subset used by primitive collections. */
    SYSTEM_ARRAYCOPY,
    MEMORY,
    /** {@code BoardMemory}'s external-memory figures: read from the PSRAM/SDRAM runtime, or zero without one. */
    MEMORY_EXTERNAL,
    /** {@code BoardMemory.flashUsedBytes()}/{@code flashCapacityBytes()}, answered by each core's linker layout. */
    FLASH,
    /** {@code SdCard.totalKiB()}/{@code freeKiB()}, on top of {@link #SD}. */
    SD_CAPACITY,
    RANDOM,
    EXCEPTIONS,
    /** Preemptive {@code java.lang.Thread} runtime: scheduler, preemption tick, per-thread stacks, collector roots. */
    THREADS,
    /** A reachable ordinary {@code Runnable} entry point, as opposed to task-only scheduler use. */
    THREAD_ENTRY,
    /** A reachable structured {@code Callable} entry point. */
    TASK_CALLABLE_ENTRY,
    /** JDK 27 structured scopes layered on the thread runtime; their subtasks are preemptive threads. */
    STRUCTURED_TASKS,
    /** {@code java.lang.ScopedValue} bindings: a per-thread binding stack, inherited by forked subtasks. */
    SCOPED_VALUES,
    /** A reachable {@code ScopedValue.CallableOp} entry point behind {@code Carrier.call}. */
    SCOPED_CALL_ENTRY,
    /** {@code java.time.Duration}: a one-word handle holding milliseconds, for scope and HTTP timeouts. */
    DURATION,
    /** {@code MCU.reboot(int)}: the core's reset. */
    REBOOT,
    /** {@code java.util.UUID}: immutable 128-bit values stored in arena blocks. */
    UUID,
    /** A board-native cryptographic random source used by {@code UUID.randomUUID()}. */
    UUID_RANDOM,
    /** {@code java.time.LocalDateTime}: immutable calendar values represented by one-word handles. */
    LOCAL_DATE_TIME,
    /** Internet-backed UTC synchronization used by {@code LocalDateTime.now()}. */
    LOCAL_DATE_TIME_NOW,
    /** The internet clock's SNTP exchange, on its own UDP socket. */
    SNTP,
    /** SD-loaded {@code application.properties} can override the internet clock's SNTP server and port. */
    LOCAL_DATE_TIME_CONFIG,
    /** {@code java.math.BigInteger}/{@code BigDecimal}/{@code MathContext}: immutable arena blocks. */
    BIG_NUMBERS,
    /** {@code BigDecimal.valueOf(double)}, which formats the double with the runtime-string helpers. */
    BIG_DECIMAL_DOUBLE,
    /** {@code Thread.sleep}/{@code Thread.yield} in a program that creates no thread. */
    THREAD_BASICS,
    /** {@code AtomicInteger}/{@code AtomicBoolean}/{@code AtomicLong} cells in the arena. */
    ATOMICS,
    /** AVR only: {@code int} multiply, divide, remainder and variable shifts, which have no 32-bit instruction there. */
    AVR_INT_HELPERS,
    /** {@code HttpServer.beginTls}: the HTTP server's connections wrapped in a TLS server session. */
    HTTPS_SERVER,
    /** {@code MCU.getLanguageModel()}: the int8 row kernels of the Java JLM1 engine, over PSRAM buffers. */
    LANGUAGE_MODEL,
    /** {@code Serial.write(int)}: one raw byte, emitted only for a program that writes bytes. */
    SERIAL_WRITE,
    /** {@code MCU.getDecisionModel()}: the JDM1 evaluator, which works on whichever model it was pointed at. */
    DECISION_MODEL,
    /** {@code DecisionModel.begin()}: the JDM1 file named by {@code juno.dm.model}, linked in as a flash table. */
    DECISION_MODEL_LINKED,
    /** {@code DecisionModel.begin(SdCard, String)}: pointing the evaluator at a JDM1 copy in a PSRAM buffer. */
    DECISION_MODEL_PSRAM,
    /**
     * Spills the registers to the stack ({@code CoreRuntime.registerSpill}: the Xtensa register windows, or the
     * callee-saved registers on Thumb-2) before each conservative stack scan, and on a carrier that leaves Java while
     * another one may collect ({@code juno_java_pause}), for a code generator that keeps references in registers
     * across calls (the LLVM backend); the assembly backends keep every value in a stack slot and need no spill.
     */
    REGISTER_SPILL
}
