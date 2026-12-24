#!/bin/sh
# The benchmark's boards: every Juno board that an emulator runs with a real clock. Sourced by the runners:
#   . /benchmark/boards.sh && board_settings <board id>
# sets CHIP (esp32s3, esp32 or avr), LED_GPIO (Juno's builtin LED, Esp32CoreRuntime) and, for the ESP32 boards on
# Espressif's QEMU, MACHINE, QEMU_ARGS, TIMER, FLASH_MIB, BOOTLOADER_OFFSET; plus the Arduino core's FQBN,
# ARDUINO_PROPERTIES, SKETCH_EXTRA (a file copied into the sketch) and LIBRARIES (installed before the build). The
# ESP32 settings follow juno-compiler/src/test/docker/xtensa/run.sh, the conformance harness. The UNO R3 runs on
# simavr, which simulates the ATmega328P cycle by cycle at the board's 16 MHz. The UNO R4 WiFi, Portenta H7 and Pico 2
# W have no emulator for their board, so they are not here.
BOARDS="arduino-nano-esp32 m5stack-cardputer lilygo-t-display-s3 m5stack-chain-captain ai-thinker-esp32-cam arduino-uno-r3"
ESP32_BOARDS="arduino-nano-esp32 m5stack-cardputer lilygo-t-display-s3 m5stack-chain-captain ai-thinker-esp32-cam"

board_settings() {
    QEMU_ARGS=""
    ARDUINO_PROPERTIES=""
    SKETCH_EXTRA=""
    LIBRARIES=""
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
            ;;
        m5stack-cardputer)
            CHIP=esp32s3
            FLASH_MIB=8
            LED_GPIO=13
            # hwcdc: the default TinyUSB stack drives the USB-OTG peripheral, which QEMU does not model; DIO flash.
            FQBN="m5stack:esp32:m5stack_cardputer:USBMode=hwcdc,CDCOnBoot=cdc,UploadMode=cdc,FlashMode=dio"
            # ESP-IDF 5 calibrates the ADC at start-up and waits for an event QEMU never raises.
            SKETCH_EXTRA=/harness/emulator_adc.cpp
            ARDUINO_PROPERTIES="--build-property compiler.c.elf.extra_flags=-Wl,--wrap=adc_hal_self_calibration"
            ;;
        lilygo-t-display-s3)
            CHIP=esp32s3
            # The T-Display-S3's 8 MiB octal PSRAM.
            QEMU_ARGS="-m 8M -global driver=ssi_psram,property=is_octal,value=true"
            FLASH_MIB=16
            LED_GPIO=13
            FQBN="esp32:esp32:lilygo_t_display_s3:FlashMode=dio"
            SKETCH_EXTRA=/harness/emulator_adc.cpp
            ARDUINO_PROPERTIES="--build-property compiler.c.elf.extra_flags=-Wl,--wrap=adc_hal_self_calibration"
            ;;
        m5stack-chain-captain)
            CHIP=esp32s3
            QEMU_ARGS="-m 8M"
            FLASH_MIB=8
            LED_GPIO=13
            FQBN="m5stack:esp32:m5stack_chain_captain:FlashMode=dio"
            SKETCH_EXTRA=/harness/emulator_adc.cpp
            ARDUINO_PROPERTIES="--build-property compiler.c.elf.extra_flags=-Wl,--wrap=adc_hal_self_calibration"
            # Juno's Chain Captain runtime starts M5Unified; the same pins as the juno-arduino-cli image.
            LIBRARIES="M5Cardputer@1.1.1 M5GFX@0.2.31"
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
