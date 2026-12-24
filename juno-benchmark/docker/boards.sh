#!/bin/sh
# The benchmark's boards: the Juno boards Espressif's QEMU emulates, one per chip. Sourced by the runners:
#   . /benchmark/boards.sh && board_settings <board id>
# sets CHIP, MACHINE, QEMU_ARGS, TIMER, FLASH_MIB, BOOTLOADER_OFFSET, LED_GPIO, FQBN and ARDUINO_PROPERTIES, matching
# juno-compiler/src/test/docker/xtensa/run.sh (the conformance harness) and Juno's builtin LED (Esp32CoreRuntime).
board_settings() {
    case "$1" in
        arduino-nano-esp32)
            CHIP=esp32s3
            MACHINE=esp32s3
            # The Nano ESP32's 8 MiB octal PSRAM, which its Arduino core probes at boot.
            QEMU_ARGS="-m 8M -global driver=ssi_psram,property=is_octal,value=true"
            TIMER=timer.esp32s3.timg
            FLASH_MIB=16
            BOOTLOADER_OFFSET=0x0
            # D13, the built-in LED.
            LED_GPIO=48
            FQBN=arduino:esp32:nano_nora
            # The conformance harness's emulator variant: the core's own one drives a double-tap LED QEMU lacks.
            ARDUINO_PROPERTIES="--build-property build.variant.path=/harness/variant"
            ;;
        ai-thinker-esp32-cam)
            CHIP=esp32
            MACHINE=esp32
            QEMU_ARGS=""
            TIMER=timer.esp32.timg
            FLASH_MIB=4
            # The classic ESP32's boot ROM loads the second-stage bootloader from 0x1000.
            BOOTLOADER_OFFSET=0x1000
            # The red LED on the back.
            LED_GPIO=33
            # DIO flash: QIO fails to set the flash's QIE bit under QEMU.
            FQBN=esp32:esp32:esp32cam:FlashMode=dio
            ARDUINO_PROPERTIES=""
            ;;
        *)
            echo "boards.sh: unsupported board '$1'" >&2
            return 2
            ;;
    esac
}
