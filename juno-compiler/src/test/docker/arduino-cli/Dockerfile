# arduino-cli with the supported cores, for ArduinoCliCompileIT (API and shield fixtures)
# (./mvnw -pl juno-compiler -am -Parduino-cli verify).
# The test builds this image on first use and Docker caches it afterwards.
FROM debian:bookworm-slim

# python3 and pyserial: the arduino:esp32 core's build recipes run Python scripts (partition table,
# pre-build hooks) and esptool.py, which imports serial.
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl python3 python3-serial \
    && rm -rf /var/lib/apt/lists/*

ARG ARDUINO_CLI_VERSION=1.3.1
RUN case "$(dpkg --print-architecture)" in \
        amd64) asset=Linux_64bit ;; \
        arm64) asset=Linux_ARM64 ;; \
        *) echo "unsupported architecture" >&2; exit 1 ;; \
    esac \
    && curl -fsSL "https://github.com/arduino/arduino-cli/releases/download/v${ARDUINO_CLI_VERSION}/arduino-cli_${ARDUINO_CLI_VERSION}_${asset}.tar.gz" \
        | tar -xz -C /usr/local/bin arduino-cli

# The platforms of every @Board target (UNO R3, UNO R4 WiFi, UNO Q, Nano ESP32, M5Stack
# Cardputer, AI Thinker ESP32-CAM, Raspberry Pi Pico 2 W and Portenta H7); pin any with
# --build-arg CORE=arduino:renesas_uno@<version> /
# AVR_CORE=arduino:avr@<version> / ESP32_CORE=arduino:esp32@<version> /
# M5STACK_ESP32_CORE=m5stack:esp32@<version> / PORTENTA_CORE=arduino:mbed_portenta@<version> /
# ZEPHYR_CORE=arduino:zephyr@<version>.
ARG CORE=arduino:renesas_uno
ARG AVR_CORE=arduino:avr
ARG ESP32_CORE=arduino:esp32
# The ESP32 cores are pinned to the versions the Xtensa image and core-drift-baselines.txt use: unpinned, esp32:esp32 4.0.0
# arrived with a rebuild, without the BLE library the shims include.
ARG M5STACK_ESP32_CORE=m5stack:esp32@3.3.10
ARG M5STACK_PACKAGE_INDEX_URL=https://static-cdn.m5stack.com/resource/arduino/package_m5stack_index.json
# The AI Thinker ESP32-CAM targets Espressif's own esp32:esp32 core, which Espressif publishes on its index.
ARG ESPRESSIF_CORE=esp32:esp32@3.3.12
ARG ESPRESSIF_PACKAGE_INDEX_URL=https://espressif.github.io/arduino-esp32/package_esp32_index.json
# The Raspberry Pi Pico 2 W targets Earle Philhower's arduino-pico rp2040:rp2040 core, published on its own index.
ARG PICO_CORE=rp2040:rp2040@6.3.2
ARG PICO_PACKAGE_INDEX_URL=https://github.com/earlephilhower/arduino-pico/releases/download/global/package_rp2040_index.json
ARG PORTENTA_CORE=arduino:mbed_portenta
# Pinned: the UNO Q is linked statically (link_mode=static), which was checked on the board with this version.
ARG ZEPHYR_CORE=arduino:zephyr@1.1.0
RUN arduino-cli core update-index \
        --additional-urls "${M5STACK_PACKAGE_INDEX_URL},${ESPRESSIF_PACKAGE_INDEX_URL},${PICO_PACKAGE_INDEX_URL}" \
    && arduino-cli core install "${CORE}" "${AVR_CORE}" "${ESP32_CORE}" \
    && arduino-cli core install "${M5STACK_ESP32_CORE}" --additional-urls "${M5STACK_PACKAGE_INDEX_URL}" \
    && arduino-cli core install "${ESPRESSIF_CORE}" --additional-urls "${ESPRESSIF_PACKAGE_INDEX_URL}" \
    && arduino-cli core install "${PICO_CORE}" --additional-urls "${PICO_PACKAGE_INDEX_URL}" \
    && arduino-cli core install "${PORTENTA_CORE}" "${ZEPHYR_CORE}"

# Every UNO Q sketch needs it: without it the zephyr core's Arduino.h stops the build with an #error.
RUN arduino-cli lib install Arduino_RouterBridge

# Optional library some TFT programs (e.g. RatonLocoTFT) need; not bundled with either core above,
# see juno-site/src/main/resources/content/hid.md.
RUN arduino-cli lib install Mouse

# Libraries the generated shims include for the Servo, SdCard and Bluetooth LE APIs.
RUN arduino-cli lib install Servo SdFat ArduinoBLE

# The M5Stack boards use the official libraries for the built-in display and keyboard. Pin M5Unified and M5GFX together,
# after resolving M5Cardputer's dependencies: each M5Unified release only compiles with the M5GFX it was written for.
RUN arduino-cli lib install M5Cardputer@1.1.1 \
    && arduino-cli lib install M5Unified@0.3.0 \
    && arduino-cli lib install M5GFX@0.3.0

# The UNO R3 reaches the retired shield's HDG104 module through the legacy WiFi library.
RUN arduino-cli lib install WiFi@1.2.7

# The Portenta H7's full-speed USB host (the Hat Carrier's USB-A socket) behind PortentaHatCarrier.getUsbHost().
RUN arduino-cli lib install Arduino_USBHostMbed5@0.3.1

WORKDIR /sketches
CMD ["sleep", "infinity"]
