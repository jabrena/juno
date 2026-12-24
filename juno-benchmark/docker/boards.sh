#!/bin/sh
# The benchmark's boards: every Juno board that an emulator runs with a real clock. Sourced by the runners:
#   . /benchmark/boards.sh && board_settings <board id>
# sets CHIP (esp32s3, esp32 or avr), LED_GPIO (Juno's builtin LED, Esp32CoreRuntime) and, for the ESP32 boards on
# Espressif's QEMU, MACHINE, QEMU_ARGS, TIMER, FLASH_MIB, BOOTLOADER_OFFSET; plus the Arduino core's FQBN,
# ARDUINO_PROPERTIES, SKETCH_EXTRA (a file copied into the sketch), LIBRARIES (installed before the build),
# NANOFRAMEWORK_FIRMWARE (the nanoFramework image matching the board's chip and PSRAM) and BOOTLOADER_VENDOR (the
# Arduino package whose second-stage bootloader replaces the board core's own, when that one fails under QEMU). The
# ESP32 settings follow juno-compiler/src/test/docker/xtensa/run.sh, the conformance harness. The UNO R3 runs on simavr, which simulates the
# ATmega328P cycle by cycle at the board's 16 MHz. The UNO R4 WiFi, Portenta H7 and Pico 2 W have no emulator for
# their board, so they are not here (run-benchmarks.sh still lists them in its coverage table).
BOARDS="arduino-nano-esp32 m5stack-cardputer lilygo-t-display-s3 m5stack-chain-captain ai-thinker-esp32-cam
    arduino-uno-r3"
# Every Juno board, for the coverage table.
JUNO_BOARDS="$BOARDS arduino-uno-r4-wifi arduino-portenta-h7 raspberry-pi-pico-2-w"
ESP32_BOARDS="arduino-nano-esp32 m5stack-cardputer lilygo-t-display-s3 m5stack-chain-captain ai-thinker-esp32-cam"

# ESP-IDF 5 calibrates the ADC at start-up and waits for an event QEMU never raises: the sketch's SKETCH_EXTRA shim
# replaces the calibration.
ADC_PROPERTIES="--build-property compiler.c.elf.extra_flags=-Wl,--wrap=adc_hal_self_calibration"
# For boards whose Arduino core has no FlashMode menu: the image header and second-stage bootloader in DIO.
DIO_PROPERTIES="--build-property build.flash_mode=dio --build-property build.boot=dio"

board_settings() {
    QEMU_ARGS=""
    ARDUINO_PROPERTIES=""
    SKETCH_EXTRA=""
    LIBRARIES=""
    NANOFRAMEWORK_FIRMWARE=""
    BOOTLOADER_VENDOR=""
    case "$1" in
        arduino-nano-esp32)
            CHIP=esp32s3
            # The Nano ESP32's 8 MiB octal PSRAM, which its Arduino core probes at boot.
            QEMU_ARGS="-m 8M -global driver=ssi_psram,property=is_octal,value=true"
            FLASH_MIB=16
            LED_GPIO=48
            FQBN=arduino:esp32:nano_nora
            # The conformance harness's emulator variant: the core's own drives a double-tap LED QEMU lacks.
            ARDUINO_PROPERTIES="--build-property build.variant.path=/harness/variant"
            NANOFRAMEWORK_FIRMWARE=ESP32_S3_OCTAL
            ;;
        m5stack-cardputer)
            CHIP=esp32s3
            FLASH_MIB=8
            LED_GPIO=13
            # hwcdc: the default TinyUSB stack drives the USB-OTG peripheral, which QEMU does not model; DIO flash.
            FQBN="m5stack:esp32:m5stack_cardputer:USBMode=hwcdc,CDCOnBoot=cdc,UploadMode=cdc,FlashMode=dio"
            # ESP-IDF 5 calibrates the ADC at start-up and waits for an event QEMU never raises.
            SKETCH_EXTRA=/harness/emulator_adc.cpp
            ARDUINO_PROPERTIES="$ADC_PROPERTIES"
            NANOFRAMEWORK_FIRMWARE=ESP32_S3_MIN
            ;;
        lilygo-t-display-s3)
            CHIP=esp32s3
            # The T-Display-S3's 8 MiB octal PSRAM.
            QEMU_ARGS="-m 8M -global driver=ssi_psram,property=is_octal,value=true"
            FLASH_MIB=16
            LED_GPIO=13
            FQBN=esp32:esp32:lilygo_t_display_s3
            # The esp32:esp32 3.3.12 core's ESP32-S3 second-stage bootloader crashes QEMU itself (with either flash
            # mode), while the arduino:esp32 core's boots the Nano ESP32: run-arduino.sh swaps that one in. The
            # application is the board's own build; the bootloader only checks and loads it.
            BOOTLOADER_VENDOR=arduino
            SKETCH_EXTRA=/harness/emulator_adc.cpp
            ARDUINO_PROPERTIES="$ADC_PROPERTIES"
            NANOFRAMEWORK_FIRMWARE=ESP32_S3_OCTAL
            ;;
        m5stack-chain-captain)
            CHIP=esp32s3
            QEMU_ARGS="-m 8M"
            FLASH_MIB=8
            LED_GPIO=13
            FQBN=m5stack:esp32:m5stack_chain_captain
            SKETCH_EXTRA=/harness/emulator_adc.cpp
            ARDUINO_PROPERTIES="$DIO_PROPERTIES $ADC_PROPERTIES"
            # Juno's Chain Captain runtime starts M5Unified; the same pins as the juno-arduino-cli image.
            LIBRARIES="M5Cardputer@1.1.1 M5GFX@0.2.31"
            NANOFRAMEWORK_FIRMWARE=ESP32_S3_QUAD
            ;;
        ai-thinker-esp32-cam)
            CHIP=esp32
            # The ESP32-CAM's 4 MiB PSRAM, which interpreter firmware (Espruino) requires.
            QEMU_ARGS="-m 4M"
            FLASH_MIB=4
            # The red LED on the back.
            LED_GPIO=33
            # DIO flash: QIO fails to set the flash's QIE bit under QEMU.
            FQBN=esp32:esp32:esp32cam:FlashMode=dio
            NANOFRAMEWORK_FIRMWARE=ESP32_REV0
            ;;
        arduino-uno-r3)
            CHIP=avr
            LED_GPIO=13
            FQBN=arduino:avr:uno
            ;;
        *)
            echo "boards.sh: unsupported board '$1'" >&2
            return 2
            ;;
    esac
    case "$CHIP" in
        esp32s3)
            MACHINE=esp32s3
            TIMER=timer.esp32s3.timg
            BOOTLOADER_OFFSET=0x0
            ;;
        esp32)
            MACHINE=esp32
            TIMER=timer.esp32.timg
            # The classic ESP32's boot ROM loads the second-stage bootloader from 0x1000.
            BOOTLOADER_OFFSET=0x1000
            ;;
    esac
}
