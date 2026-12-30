#!/bin/sh
# The benchmark's boards: every Juno board, each on the emulator that runs its CPU. Sourced by the runners:
#   . /benchmark/boards.sh && board_settings <board id>
# sets CHIP (esp32s3, esp32, esp32p4, avr or arm), LED_GPIO (Juno's builtin LED; not for arm) and, for the ESP32 boards on
# Espressif's QEMU, EMULATOR, MACHINE, QEMU_ARGS, TIMER, FLASH_MIB, BOOTLOADER_OFFSET; plus the Arduino core's FQBN,
# ARDUINO_PROPERTIES, SKETCH_EXTRA (files copied into the sketch), LIBRARIES (installed before the build) and
# NANOFRAMEWORK_FIRMWARE (the nanoFramework image matching the board's chip and PSRAM). The ESP32 settings follow
# juno-compiler/src/test/docker/xtensa/run.sh, the conformance harness. The UNO R3 runs on simavr, which simulates the
# ATmega328P cycle by cycle at the board's 16 MHz. No emulator models the UNO R4 WiFi, UNO Q, Portenta H7 or Pico 2 W: MACHINE
# is the QEMU machine with the board's Cortex-M CPU, and the FQBN the emulated Arduino platform of the Thumb-2
# conformance harness (juno-compiler/src/test/docker/qemu), whose run.sh holds the same machines.
ESP32_BOARDS="arduino-nano-esp32 m5stack-cardputer lilygo-t-display-s3 m5stack-chain-captain ai-thinker-esp32-cam"
RISCV_BOARDS="m5stack-core-p4x"
ARM_BOARDS="arduino-uno-r4-wifi arduino-uno-q arduino-portenta-h7 raspberry-pi-pico-2-w"
BOARDS="$ESP32_BOARDS $RISCV_BOARDS arduino-uno-r3 $ARM_BOARDS"

# ESP-IDF 5 calibrates the ADC at start-up and waits for an event QEMU never raises: the sketch's SKETCH_EXTRA shim
# replaces the calibration.
ADC_PROPERTIES="--build-property compiler.c.elf.extra_flags=-Wl,--wrap=adc_hal_self_calibration"
# For boards whose Arduino core has no FlashMode menu: the image header and second-stage bootloader in DIO.
DIO_PROPERTIES="--build-property build.flash_mode=dio --build-property build.boot=dio"

board_settings() {
    EMULATOR=qemu-system-xtensa
    QEMU_ARGS=""
    ARDUINO_PROPERTIES=""
    SKETCH_EXTRA=""
    LIBRARIES=""
    NANOFRAMEWORK_FIRMWARE=""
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
            # No PSRAM: the esp32:esp32 3.3.12 core's octal-PSRAM start-up crashes QEMU itself (the Nano ESP32's
            # older arduino:esp32 core probes the same emulated octal PSRAM fine). The core carries on without PSRAM,
            # which the benchmark does not use.
            FLASH_MIB=16
            LED_GPIO=13
            # The core's own boot settings (QIO flash, octal-PSRAM libraries); nanoFramework's MIN image has no PSRAM.
            FQBN=esp32:esp32:lilygo_t_display_s3
            SKETCH_EXTRA=/harness/emulator_adc.cpp
            ARDUINO_PROPERTIES="$ADC_PROPERTIES"
            NANOFRAMEWORK_FIRMWARE=ESP32_S3_MIN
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
            LIBRARIES="M5Cardputer@1.1.1 M5Unified@0.3.0 M5GFX@0.3.0"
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
        m5stack-core-p4x)
            CHIP=esp32p4
            # The second QEMU of the juno-xtensa image. The clock counts instructions (8 ns each) instead of following the
            # host's: otherwise the interrupt watchdog fires on the second core while the first is still starting.
            EMULATOR=/opt/qemu-riscv32/bin/qemu-system-riscv32
            QEMU_ARGS="-icount shift=3,align=off,sleep=off"
            FLASH_MIB=16
            # No LED on a GPIO: G39, free on the M5-Bus.
            LED_GPIO=39
            # CDCOnBoot=default leaves Serial on UART0.
            FQBN="m5stack:esp32:m5stack_corep4x:FlashSize=16M,PartitionScheme=default_8MB,CDCOnBoot=default"
            # emulator_fpu.cpp answers the float control register accesses this QEMU reports as illegal instructions.
            SKETCH_EXTRA="/harness/emulator_adc.cpp /harness/emulator_fpu.cpp"
            ARDUINO_PROPERTIES="$DIO_PROPERTIES $ADC_PROPERTIES,--wrap=xt_unhandled_exception"
            LIBRARIES="M5Unified@0.3.0 M5GFX@0.3.0"
            ;;
        arduino-uno-r3)
            CHIP=avr
            LED_GPIO=13
            FQBN=arduino:avr:uno
            ;;
        arduino-uno-r4-wifi)
            CHIP=arm
            MACHINE=mps2-an386
            FQBN=juno:emulated:arduino-uno-r4-wifi
            ;;
        arduino-uno-q)
            CHIP=arm
            MACHINE=mps2-an505
            FQBN=juno:emulated:arduino-uno-q
            ;;
        arduino-portenta-h7)
            CHIP=arm
            MACHINE=mps2-an500
            FQBN=juno:emulated:arduino-portenta-h7
            ;;
        raspberry-pi-pico-2-w)
            CHIP=arm
            MACHINE=mps2-an505
            FQBN=juno:emulated:raspberry-pi-pico-2-w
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
        esp32p4)
            MACHINE=esp32p4
            TIMER=timer.esp32p4.timg
            # The ESP32-P4's boot ROM loads it from 0x2000.
            BOOTLOADER_OFFSET=0x2000
            ;;
    esac
}
