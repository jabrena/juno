package io.github.jabrena.juno.linker;

import io.github.jabrena.juno.board.Capability;
import io.github.jabrena.juno.classfile.MethodRef;
import io.github.jabrena.juno.intrinsic.BigNumberMethods;
import io.github.jabrena.juno.intrinsic.Intrinsic;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Resolves the board capability a reachable intrinsic, public MCU service, {@code java.net.http} or JSON call requires.
 *
 * @since 0.1.0
 */
final class CapabilityRequirements {
    private static final String STAMP_ADD_ON_C6 = "io/github/jabrena/juno/hardware/device/m5stack/StampAddOnC6";
    private static final String MCU_OWNER = "io/github/jabrena/juno/hardware/MCU";
    /** The board-side {@code java.net.http} classes, as a program's calls name them. */
    private static final String JDK_HTTP_PACKAGE = "java/net/http/";
    /** The JSON classes; their package also holds {@code HttpServer}, so they are matched by name. */
    private static final String JSON_CLASS_PREFIX = "io/github/jabrena/juno/hardware/net/http/Json";

    private static final Map<String, Capability> MCU_SERVICE_CAPABILITIES = Map.ofEntries(
            Map.entry("Lio/github/jabrena/juno/hardware/hid/Mouse;", Capability.USB_HID),
            Map.entry("Lio/github/jabrena/juno/hardware/hid/BluetoothKeyboard;", Capability.BLUETOOTH_HID),
            Map.entry("Lio/github/jabrena/juno/hardware/hid/BluetoothHidHost;", Capability.BLUETOOTH_HID_HOST),
            Map.entry("Lio/github/jabrena/juno/hardware/ota/Ota;", Capability.OTA),
            Map.entry("Lio/github/jabrena/juno/hardware/net/Wifi;", Capability.ONBOARD_WIFI),
            Map.entry("Lio/github/jabrena/juno/hardware/net/BluetoothLe;", Capability.BLUETOOTH_LE),
            Map.entry("Lio/github/jabrena/juno/hardware/device/camera/Camera;", Capability.CAMERA),
            Map.entry("Lio/github/jabrena/juno/hardware/device/sd/SdCard;", Capability.ONBOARD_SD_CARD),
            Map.entry("Lio/github/jabrena/juno/hardware/display/Display;", Capability.DISPLAY),
            Map.entry("Lio/github/jabrena/juno/hardware/keyboard/Keyboard;", Capability.M5_KEYBOARD),
            Map.entry("Lio/github/jabrena/juno/hardware/audio/Audio;", Capability.M5_AUDIO),
            Map.entry("[Lio/github/jabrena/juno/hardware/audio/Microphone;", Capability.M5_MICROPHONE),
            Map.entry("Lio/github/jabrena/juno/hardware/touch/MultiTouchScreen;", Capability.TOUCH_SCREEN),
            Map.entry("Lio/github/jabrena/juno/hardware/power/Battery;", Capability.M5_BATTERY),
            Map.entry("Lio/github/jabrena/juno/robotics/Accelerometer;", Capability.ONBOARD_IMU),
            Map.entry("Lio/github/jabrena/juno/robotics/Gyroscope;", Capability.ONBOARD_IMU),
            Map.entry("Lio/github/jabrena/juno/hardware/time/Rtc;", Capability.ONBOARD_RTC));

    private final Map<Intrinsic, Capability> intrinsicCapabilities = intrinsicCapabilities();

    Optional<Capability> forIntrinsic(Intrinsic intrinsic) {
        return Optional.ofNullable(intrinsicCapabilities.get(intrinsic));
    }

    Optional<Capability> forMethod(MethodRef method) {
        if (method.owner().equals(STAMP_ADD_ON_C6)) {
            return Optional.of(Capability.STAMP_ADD_ON_C6);
        }
        if (method.owner().startsWith(JDK_HTTP_PACKAGE)) {
            return Optional.of(Capability.JDK_HTTP_CLIENT);
        }
        if (method.owner().startsWith(JSON_CLASS_PREFIX)) {
            return Optional.of(Capability.JSON);
        }
        if (!method.owner().equals(MCU_OWNER)) {
            return Optional.empty();
        }
        int returnType = method.descriptor().lastIndexOf(')') + 1;
        return Optional.ofNullable(MCU_SERVICE_CAPABILITIES.get(method.descriptor().substring(returnType)));
    }

    /** Whether {@code method} belongs to the radio add-on, so a program that reaches it may use the network. */
    static boolean usesAddOn(LinkedMethod method) {
        return method.owner().name().equals(STAMP_ADD_ON_C6);
    }

    private static Map<Intrinsic, Capability> intrinsicCapabilities() {
        Map<Intrinsic, Capability> required = new EnumMap<>(Intrinsic.class);
        require(required, Capability.UUID_RANDOM, Intrinsic.UUID_RANDOM);
        require(required, Capability.LED_MATRIX, Intrinsic.LED_MATRIX_BEGIN, Intrinsic.LED_MATRIX_LOAD_FRAME,
                Intrinsic.LED_MATRIX_COLUMNS, Intrinsic.LED_MATRIX_CLEAR);
        require(required, Capability.M5_DISPLAY, Intrinsic.M5_DISPLAY_BEGIN, Intrinsic.M5_DISPLAY_WIDTH,
                Intrinsic.M5_DISPLAY_HEIGHT, Intrinsic.M5_DISPLAY_FILL_SCREEN, Intrinsic.M5_DISPLAY_DRAW_PIXEL,
                Intrinsic.M5_DISPLAY_FILL_RECT, Intrinsic.M5_DISPLAY_SET_CURSOR, Intrinsic.M5_DISPLAY_SET_TEXT_COLOR,
                Intrinsic.M5_DISPLAY_SET_TEXT_SIZE, Intrinsic.M5_DISPLAY_PRINT_STRING,
                Intrinsic.M5_DISPLAY_PRINTLN_STRING);
        require(required, Capability.M5_KEYBOARD, Intrinsic.M5_KEYBOARD_BEGIN, Intrinsic.M5_KEYBOARD_UPDATE,
                Intrinsic.M5_KEYBOARD_IS_CHANGED, Intrinsic.M5_KEYBOARD_IS_PRESSED,
                Intrinsic.M5_KEYBOARD_IS_KEY_PRESSED, Intrinsic.M5_KEYBOARD_KEY_COUNT, Intrinsic.M5_KEYBOARD_KEY_AT,
                Intrinsic.M5_KEYBOARD_IS_SHIFT_PRESSED, Intrinsic.M5_KEYBOARD_IS_CONTROL_PRESSED,
                Intrinsic.M5_KEYBOARD_IS_ALT_PRESSED, Intrinsic.M5_KEYBOARD_IS_FN_PRESSED,
                Intrinsic.M5_KEYBOARD_IS_OPTION_PRESSED);
        require(required, Capability.M5_AUDIO, Intrinsic.M5_AUDIO_SET_VOLUME, Intrinsic.M5_AUDIO_STOP,
                Intrinsic.M5_AUDIO_TONE, Intrinsic.M5_AUDIO_PLAY, Intrinsic.M5_AUDIO_IS_PLAYING);
        require(required, Capability.M5_MICROPHONE, Intrinsic.M5_MICROPHONE_BEGIN, Intrinsic.M5_MICROPHONE_END,
                Intrinsic.M5_MICROPHONE_IS_RECORDING, Intrinsic.M5_MICROPHONE_RECORD,
                Intrinsic.M5_STEREO_MICROPHONE_BEGIN, Intrinsic.M5_STEREO_MICROPHONE_END,
                Intrinsic.M5_STEREO_MICROPHONE_IS_RECORDING, Intrinsic.M5_STEREO_MICROPHONE_RECORD);
        require(required, Capability.STAMP_ADD_ON_C6, Intrinsic.STAMP_ADD_ON_C6_BEGIN);
        require(required, Capability.TOUCH_SCREEN, Intrinsic.M5_TOUCH_SAMPLE, Intrinsic.M5_TOUCH_X, Intrinsic.M5_TOUCH_Y);
        require(required, Capability.M5_BATTERY, Intrinsic.M5_BATTERY_LEVEL_PERCENT,
                Intrinsic.M5_BATTERY_VOLTAGE_MILLIVOLTS, Intrinsic.M5_BATTERY_IS_CHARGING);
        require(required, Capability.ONBOARD_RTC, Intrinsic.M5_RTC_NOW, Intrinsic.M5_RTC_SET);
        require(required, Capability.M5_INTERNAL_I2C, Intrinsic.M5_INTERNAL_I2C_WRITE_REGISTER,
                Intrinsic.M5_INTERNAL_I2C_READ_REGISTER, Intrinsic.M5_INTERNAL_I2C_READ_REGISTER16,
                Intrinsic.M5_INTERNAL_I2C_WRITE, Intrinsic.M5_INTERNAL_I2C_READ);
        require(required, Capability.WIFI_ACCESS_POINT, Intrinsic.WIFI_BEGIN_AP, Intrinsic.WIFI_END_AP);
        require(required, Capability.ONBOARD_SD_CARD, Intrinsic.BOARD_ONBOARD_SD_CHIP_SELECT);
        require(required, Capability.WIFI, Intrinsic.LOCAL_DATE_TIME_NOW);
        require(required, Capability.WIFI, Intrinsic.WIFI_BEGIN, Intrinsic.WIFI_STATUS, Intrinsic.WIFI_LOCAL_IP,
                Intrinsic.WIFI_GATEWAY_IP, Intrinsic.WIFI_MAC_ADDRESS, Intrinsic.WIFI_SCAN_NETWORKS,
                Intrinsic.WIFI_SCANNED_SSID, Intrinsic.WIFI_SCANNED_RSSI, Intrinsic.WIFI_SCANNED_CHANNEL,
                Intrinsic.WIFI_SCANNED_BAND, Intrinsic.WIFI_SCANNED_SECURITY, Intrinsic.WIFI_SCANNED_JOINABLE,
                Intrinsic.DATAGRAM_SOCKET_NEW,
                Intrinsic.DATAGRAM_SOCKET_SEND, Intrinsic.DATAGRAM_SOCKET_RECEIVE,
                Intrinsic.DATAGRAM_SOCKET_SET_SO_TIMEOUT, Intrinsic.DATAGRAM_SOCKET_CLOSE, Intrinsic.SOCKET_NEW,
                Intrinsic.SOCKET_GET_OUTPUT_STREAM, Intrinsic.SOCKET_GET_INPUT_STREAM,
                Intrinsic.SOCKET_SET_SO_TIMEOUT, Intrinsic.SOCKET_CLOSE, Intrinsic.SOCKET_OUTPUT_STREAM_WRITE);
        require(required, Capability.HTTPS_CLIENT, Intrinsic.HTTPS_REQUEST_TEXT, Intrinsic.HTTPS_REQUEST_TEXT_BODY,
                Intrinsic.HTTPS_RESPONSE_OPEN);
        require(required, Capability.HTTP_CLIENT, Intrinsic.HTTP_REQUEST_TEXT, Intrinsic.HTTP_REQUEST_TEXT_BODY,
                Intrinsic.HTTP_RESPONSE_OPEN);
        require(required, Capability.WIFI, Intrinsic.HTTP_SET_TIMEOUT);
        require(required, Capability.TLS_EMAIL, Intrinsic.SMTP_SEND_TLS, Intrinsic.POP3_MESSAGE_COUNT,
                Intrinsic.POP3_READ_LATEST, Intrinsic.POP3_READ_SUBJECT);
        require(required, Capability.SMTP_STARTTLS, Intrinsic.SMTP_SEND);
        require(required, Capability.USB_HID, Intrinsic.MOUSE_BEGIN, Intrinsic.MOUSE_MOVE);
        require(required, Capability.USB_HOST, Intrinsic.USB_HOST_BEGIN, Intrinsic.USB_HOST_IS_DEVICE_CONNECTED,
                Intrinsic.USB_HOST_ATTACH, Intrinsic.USB_HOST_IS_ATTACHED, Intrinsic.USB_HOST_VENDOR_ID,
                Intrinsic.USB_HOST_PRODUCT_ID, Intrinsic.USB_HOST_CONFIGURATION_DESCRIPTOR, Intrinsic.USB_HOST_CONTROL_IN,
                Intrinsic.USB_HOST_CONTROL_OUT, Intrinsic.USB_HOST_BULK_IN, Intrinsic.USB_HOST_BULK_OUT);
        require(required, Capability.STRUCTURED_CONCURRENCY, Intrinsic.TASK_JOINER_ALL_SUCCESSFUL,
                Intrinsic.TASK_JOINER_ANY_SUCCESSFUL, Intrinsic.TASK_JOINER_AWAIT_ALL_SUCCESSFUL,
                Intrinsic.TASK_SCOPE_OPEN_DEFAULT, Intrinsic.TASK_SCOPE_OPEN, Intrinsic.TASK_SCOPE_OPEN_CONFIG,
                Intrinsic.TASK_SCOPE_OPEN_WITH_CONFIG, Intrinsic.TASK_SCOPE_FORK_CALLABLE,
                Intrinsic.TASK_SCOPE_FORK_RUNNABLE, Intrinsic.TASK_SCOPE_JOIN, Intrinsic.TASK_SCOPE_IS_CANCELLED,
                Intrinsic.TASK_GET, Intrinsic.TASK_STATE, Intrinsic.TASK_EXCEPTION, Intrinsic.TASK_SCOPE_CLOSE,
                Intrinsic.TASK_CONFIGURATION_WITH_TIMEOUT, Intrinsic.SCOPED_VALUE_NEW, Intrinsic.SCOPED_VALUE_WHERE,
                Intrinsic.SCOPED_CARRIER_WHERE, Intrinsic.SCOPED_VALUE_GET, Intrinsic.SCOPED_VALUE_IS_BOUND,
                Intrinsic.SCOPED_VALUE_OR_ELSE, Intrinsic.SCOPED_CARRIER_RUN, Intrinsic.SCOPED_CARRIER_CALL,
                Intrinsic.MONITOR_ENTER, Intrinsic.MONITOR_EXIT, Intrinsic.REENTRANT_LOCK_NEW,
                Intrinsic.REENTRANT_LOCK_LOCK, Intrinsic.REENTRANT_LOCK_TRY_LOCK, Intrinsic.REENTRANT_LOCK_UNLOCK);
        require(required, Capability.BIG_NUMBERS, Arrays.stream(Intrinsic.values())
                .filter(new BigNumberMethods()::isBigNumber).toArray(Intrinsic[]::new));
        require(required, Capability.DOUBLE_MATH, Intrinsic.MATH_SIN, Intrinsic.MATH_COS, Intrinsic.MATH_TAN,
                Intrinsic.MATH_ASIN, Intrinsic.MATH_ACOS, Intrinsic.MATH_ATAN, Intrinsic.MATH_ATAN2, Intrinsic.MATH_EXP,
                Intrinsic.MATH_LOG, Intrinsic.MATH_LOG10, Intrinsic.MATH_POW, Intrinsic.MATH_CBRT, Intrinsic.MATH_HYPOT);
        require(required, Capability.HTTP_SERVER, Intrinsic.HTTP_SERVER_BEGIN, Intrinsic.HTTP_SERVER_BEGIN_BACKLOG,
                Intrinsic.HTTP_SERVER_END, Intrinsic.HTTP_SERVER_DISCONNECT, Intrinsic.HTTP_SERVER_ACCEPT,
                Intrinsic.HTTP_SERVER_METHOD, Intrinsic.HTTP_SERVER_PATH, Intrinsic.HTTP_SERVER_CONTENT_LENGTH,
                Intrinsic.HTTP_SERVER_HEADER, Intrinsic.HTTP_SERVER_RESPOND, Intrinsic.HTTP_SERVER_RESPOND_RESOURCE,
                Intrinsic.HTTP_SERVER_RESPONSE_BEGIN,
                Intrinsic.HTTP_SERVER_REQUEST_STREAM, Intrinsic.HTTP_SERVER_BEGIN_TLS, Intrinsic.HTTP_SERVER_BEGIN_TLS_BACKLOG);
        require(required, Capability.HTTPS_SERVER, Intrinsic.HTTP_SERVER_BEGIN_TLS, Intrinsic.HTTP_SERVER_BEGIN_TLS_BACKLOG);
        require(required, Capability.CAMERA, Intrinsic.CAMERA_BEGIN, Intrinsic.CAMERA_CAPTURE,
                Intrinsic.CAMERA_SET_FRAME_SIZE);
        require(required, Capability.EXTERNAL_ARRAYS, Intrinsic.PSRAM_NEW_BYTE_ARRAY, Intrinsic.PSRAM_NEW_SHORT_ARRAY,
                Intrinsic.PSRAM_NEW_INT_ARRAY);
        require(required, Capability.PSRAM,
                Intrinsic.PSRAM_ALLOCATE, Intrinsic.PSRAM_CAPACITY, Intrinsic.PSRAM_READ_BYTE,
                Intrinsic.PSRAM_WRITE_BYTE, Intrinsic.PSRAM_READ, Intrinsic.PSRAM_WRITE, Intrinsic.PSRAM_RELEASE,
                Intrinsic.LANGUAGE_MODEL_BUNDLED, Intrinsic.LANGUAGE_MODEL_READ_FLOATS,
                Intrinsic.LANGUAGE_MODEL_MULTIPLY_ROWS, Intrinsic.LANGUAGE_MODEL_ACCUMULATE_ROWS,
                Intrinsic.LANGUAGE_MODEL_QUANTIZE_ROW, Intrinsic.LANGUAGE_MODEL_EXPONENTIALS,
                Intrinsic.LANGUAGE_MODEL_ATTEND, Intrinsic.LANGUAGE_MODEL_RMS_NORM, Intrinsic.LANGUAGE_MODEL_ADD,
                Intrinsic.LANGUAGE_MODEL_RELU, Intrinsic.DECISION_MODEL_BEGIN_EXTERNAL_MEMORY);
        require(required, Capability.BLUETOOTH_LE, Intrinsic.BLE_CONNECT, Intrinsic.BLE_IS_CONNECTED,
                Intrinsic.BLE_WRITE, Intrinsic.BLE_READ, Intrinsic.BLE_DISCONNECT);
        require(required, Capability.BLUETOOTH_SCAN, Intrinsic.BLE_SCAN, Intrinsic.BLE_SCANNED_ADDRESS,
                Intrinsic.BLE_SCANNED_NAME, Intrinsic.BLE_SCANNED_RSSI, Intrinsic.BLE_SCANNED_MANUFACTURER_DATA);
        require(required, Capability.BLUETOOTH_ADVERTISING, Intrinsic.BLE_ADVERTISE, Intrinsic.BLE_STOP_ADVERTISING);
        require(required, Capability.BLUETOOTH_HID_HOST, Intrinsic.BLE_HID_HOST_CONNECT,
                Intrinsic.BLE_HID_HOST_IS_CONNECTED, Intrinsic.BLE_HID_HOST_READ, Intrinsic.BLE_HID_HOST_DISCONNECT);
        require(required, Capability.BLUETOOTH_HID, Intrinsic.BLE_KEYBOARD_BEGIN, Intrinsic.BLE_KEYBOARD_IS_CONNECTED,
                Intrinsic.BLE_KEYBOARD_PRESS, Intrinsic.BLE_KEYBOARD_RELEASE, Intrinsic.BLE_KEYBOARD_RELEASE_ALL,
                Intrinsic.BLE_KEYBOARD_WRITE, Intrinsic.BLE_KEYBOARD_UNPAIR);
        require(required, Capability.OTA, Intrinsic.OTA_BEGIN, Intrinsic.OTA_WRITE, Intrinsic.OTA_END,
                Intrinsic.OTA_ABORT, Intrinsic.OTA_IS_PENDING_VERIFY, Intrinsic.OTA_CONFIRM, Intrinsic.OTA_ROLLBACK,
                Intrinsic.OTA_RUNNING_SLOT);
        return Collections.unmodifiableMap(required);
    }

    private static void require(Map<Intrinsic, Capability> required, Capability capability, Intrinsic... intrinsics) {
        for (Intrinsic intrinsic : intrinsics) {
            required.put(intrinsic, capability);
        }
    }
}
