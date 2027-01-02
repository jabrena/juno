package io.github.jabrena.juno.board;

/**
 * An optional on-board feature a Juno program can depend on. The linker rejects a program that uses
 * one on any of its declared {@link Board}s that lacks it, so the backend only ever generates code
 * for features the target actually has.
 *
 * @since 0.1.0
 */
public enum Capability {
    CLASS_INHERITANCE("class inheritance and virtual dispatch") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has too little memory for class inheritance and polymorphic dispatch";
        }
    },
    UUID_RANDOM("UUID.randomUUID") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no UUID random-byte runtime provider";
        }
    },
    SECURE_ENTROPY("secure UUID entropy") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no board-native cryptographic entropy source";
        }
    },
    LED_MATRIX("LedMatrix") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard LED matrix";
        }
    },
    /** {@code MCU.getDisplay()}: the Cardputer's or the T-Display-S3's panel, or the LED matrix on the UNO R4 WiFi. */
    DISPLAY("MCU.getDisplay") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no display for MCU.getDisplay";
        }
    },
    /** The color panel behind {@code MCU.getDisplay()}: the M5Stack Cardputer's or the LILYGO T-Display-S3's. */
    M5_DISPLAY("MCU.getDisplay") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no color display panel";
        }
    },
    M5_KEYBOARD("MCU.getKeyboard") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no M5Stack Cardputer keyboard";
        }
    },
    M5_AUDIO("MCU.getAudio") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no M5Stack Cardputer speaker";
        }
    },
    M5_MICROPHONE("MCU.getMicrophones") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard microphone support";
        }
    },
    /** {@code MCU.getTouchScreen()}: the CoreP4X's capacitive panel. */
    TOUCH_SCREEN("MCU.getTouchScreen") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard touch panel for MCU.getTouchScreen";
        }
    },
    M5_BATTERY("MCU.getBattery") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no M5Stack Cardputer battery";
        }
    },
    /** {@code MCU.getAccelerometer()} and {@code MCU.getGyroscope()}: the Chain Captain's and the CoreP4X's. */
    ONBOARD_IMU("MCU.getAccelerometer") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard IMU for MCU.getAccelerometer or MCU.getGyroscope";
        }
    },
    /** {@code MCU.getRtc()}: the RX8130 of the Chain Captain and the CoreP4X. */
    ONBOARD_RTC("MCU.getRtc") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard real-time clock for MCU.getRtc";
        }
    },
    M5_INTERNAL_I2C("CapLora1262") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no M5Stack Cardputer internal I2C bus for a Cap";
        }
    },
    WIFI("Wifi") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard WiFi module";
        }
    },
    WIFI_ACCESS_POINT("Wifi.beginAP") {
        @Override
        public String unsupportedReason(Board board) {
            if (board.supports(WIFI)) {
                return board.displayName() + "'s WiFi library cannot start an access point; join a network with "
                        + "Wifi.begin instead";
            }
            return WIFI.unsupportedReason(board);
        }
    },
    ONBOARD_WIFI("MCU.getWifi") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard Wi-Fi radio";
        }
    },
    /** {@code StampAddOnC6}: the Wi-Fi and Bluetooth LE add-on that fits only the CoreP4X. */
    STAMP_ADD_ON_C6("StampAddOnC6") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no socket for the Stamp-AddOn C6 For P4";
        }
    },
    HTTP_CLIENT("HttpClient") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " does not provide a supported plain-HTTP client";
        }
    },
    HTTPS_CLIENT("HTTPS networking") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " does not provide a supported TLS client";
        }
    },
    JDK_HTTP_CLIENT("java.net.http") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has too little memory for the java.net.http client; the UNO R4 WiFi is the"
                    + " smallest board that runs it";
        }
    },
    JSON("Json, JsonValue and JsonWriter") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has too little memory for JSON support; the UNO R4 WiFi is the smallest"
                    + " board that runs it";
        }
    },
    TLS_EMAIL("Smtp.sendTls and Pop3Client") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " does not provide the TLS email clients";
        }
    },
    HTTP_SERVER("HttpServer") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " does not provide a TCP server stack";
        }
    },
    HTTPS_SERVER("HttpServer.beginTls") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " cannot run a TLS server session (HTTPS needs a supported ESP32 board); "
                    + "use HttpServer.begin for plain HTTP";
        }
    },
    SMTP_STARTTLS("Smtp.send (STARTTLS)") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " cannot upgrade a plain connection to TLS in place (its TLS client only "
                    + "speaks TLS from the first byte); use Smtp.sendTls with implicit TLS, usually port 465";
        }
    },
    BLUETOOTH_LE("BluetoothLe") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + (board.supports(STAMP_ADD_ON_C6)
                    ? " has no Bluetooth LE of its own; with the Stamp-AddOn C6 it only scans, through "
                            + "new StampAddOnC6().getBluetoothLe(), and reads input devices"
                    : " has no Bluetooth LE adapter reachable through ArduinoBLE");
        }
    },
    /** {@code BluetoothLe.scan} and the {@code scanned*} methods, which list the devices that advertise nearby. */
    BLUETOOTH_SCAN("BluetoothLe.scan") {
        @Override
        public String unsupportedReason(Board board) {
            return BLUETOOTH_LE.unsupportedReason(board);
        }
    },
    /** {@code BluetoothLe.advertise}: the board broadcasts its own manufacturer data as a legacy advertisement. */
    BLUETOOTH_ADVERTISING("BluetoothLe.advertise") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " cannot broadcast its own BLE advertisement; only the ESP32 boards' BLE "
                    + "library and the Portenta H7's ArduinoBLE send raw advertising data";
        }
    },
    /** {@code MCU.getBluetoothKeyboard()}: a HID-over-GATT keyboard on the core's BLE library. */
    BLUETOOTH_HID("BluetoothKeyboard") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " cannot act as a Bluetooth LE HID keyboard; only the ESP32 boards' BLE "
                    + "library provides the HID service";
        }
    },
    /** {@code BluetoothHidHost}: the board pairs with a Bluetooth LE input device and reads its reports. */
    BLUETOOTH_HID_HOST("BluetoothHidHost") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " cannot read a Bluetooth LE input device; only the UNO Q can, and "
                    + "the M5Stack CoreP4X through new StampAddOnC6().getBluetoothHidHost()";
        }
    },
    /**
     * {@code MCU.getOta()}: over-the-air firmware updates, into a second application slot with rollback on the ESP32
     * boards, or through the bootloader's QSPI update file on the Portenta H7.
     */
    OTA("Ota") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no over-the-air firmware updates; only the LILYGO T-Display-S3, the "
                    + "M5Stack Cardputer, the M5Stack Chain Captain, the M5Stack CoreP4X and the Portenta H7 have them";
        }
    },
    CAMERA("MCU.getCamera") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard camera; only the AI Thinker ESP32-CAM has one";
        }
    },
    ONBOARD_SD_CARD("MCU.getSdCard") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no onboard SD-card socket";
        }
    },
    PSRAM("explicit PSRAM buffers") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " is outside Juno's explicit external-model-memory support";
        }
    },
    /**
     * {@code ExternalMemory.newByteArray}/{@code newShortArray}/{@code newIntArray}: Java arrays whose elements the
     * generated code reads and writes directly in external memory. The original ESP32 is left out: its PSRAM needs a
     * cache workaround the C compiler applies but Juno's generated assembly does not.
     */
    EXTERNAL_ARRAYS("ExternalMemory.new*Array") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " cannot place Java arrays in external memory";
        }
    },
    WATCHDOG("@Watchdog") {
        @Override
        public String unsupportedReason(Board board) {
            if (board == Board.UNO_Q) {
                return "UNO Q's Zephyr firmware does not enable its watchdog subsystem";
            }
            return board.displayName() + "'s " + board.core().displayName() + " core has no WDT library";
        }
    },
    /** {@code PortentaHatCarrier.getUsbHost()}: a USB host port the board's own controller drives. */
    USB_HOST("PortentaHatCarrier.getUsbHost") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no USB host port of its own; use a UsbHostShield";
        }
    },
    USB_HID("Mouse") {
        @Override
        public String unsupportedReason(Board board) {
            if (board == Board.UNO_Q) {
                return "UNO Q's Zephyr core has no HID.h, which the Mouse library needs";
            }
            return board.displayName() + " has no native USB port to act as a HID device";
        }
    },
    STRUCTURED_CONCURRENCY("StructuredTaskScope, ScopedValue and locks") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no room for per-task stacks and the thread scheduler";
        }
    },
    BIG_NUMBERS("java.math") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + " has no room for the arbitrary-precision runtime";
        }
    },
    DOUBLE_MATH("double-precision Math functions (sin, cos, tan, asin, acos, atan, atan2, exp, log, log10, pow, cbrt, hypot)") {
        @Override
        public String unsupportedReason(Board board) {
            return board.displayName() + "'s " + board.core().displayName()
                    + " toolchain only has single-precision libm, which would silently change the results";
        }
    };

    private final String apiName;

    Capability(String apiName) {
        this.apiName = apiName;
    }

    /** The Java-facing API that needs this capability, as named in diagnostics (e.g. {@code "LedMatrix"}). */
    public String apiName() {
        return apiName;
    }

    /** Why {@code board}, which does not support this capability, can't provide it. */
    public abstract String unsupportedReason(Board board);
}
