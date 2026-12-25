#!/bin/sh
# Usage: run.sh <directory holding program.S and shim.cpp> <entry symbol> [board id]
# Builds the generated program with the CPU and float ABI flags of the board's own core against the harness, runs it on
# the QEMU machine with the same Cortex-M CPU, and leaves its semihosting output on stdout. QEMU models none of the
# boards themselves: the machine shares the board's CPU, not its peripherals, memory map or clock.
set -eu
cd "$1"
board="${3:-arduino-uno-r4-wifi}"
code_origin=0x00000000
ram_origin=0x20000000
case "$board" in
    arduino-uno-r4-wifi)
        CPU="-mcpu=cortex-m4 -mthumb"
        FLOAT="-mfloat-abi=hard -mfpu=fpv4-sp-d16"
        machine="mps2-an386 -cpu cortex-m4"
        clock_hz=25000000
        ;;
    arduino-portenta-h7)
        # The Mbed core's ABI: hardware floating point, arguments in core registers.
        CPU="-mcpu=cortex-m7 -mthumb"
        FLOAT="-mfloat-abi=softfp -mfpu=fpv5-d16"
        machine="mps2-an500 -cpu cortex-m7"
        clock_hz=25000000
        ;;
    raspberry-pi-pico-2-w)
        CPU="-mcpu=cortex-m33 -mthumb"
        FLOAT="-mfloat-abi=softfp -mfpu=fpv5-sp-d16"
        machine="mps2-an505 -cpu cortex-m33"
        clock_hz=20000000
        # The Cortex-M33 starts in the secure state, where the AN505 aliases its RAMs at these addresses.
        code_origin=0x10000000
        ram_origin=0x38000000
        ;;
    *)
        echo "run.sh: no Thumb-2 machine for board '$board'" >&2
        exit 2
        ;;
esac
FLAGS="$CPU $FLOAT -Os -ffunction-sections -fdata-sections -fno-exceptions -fno-rtti -I/harness"
arm-none-eabi-gcc $CPU $FLOAT -c program.S -o program.o
arm-none-eabi-g++ $FLAGS -include Arduino.h -c shim.cpp -o shim.o
arm-none-eabi-g++ $FLAGS -DJUNO_ENTRY="$2" -DJUNO_CLOCK_HZ="${clock_hz}u" -c /harness/startup.cpp -o startup.o
# None of the generated shim or harness uses the C++ standard library. Link with gcc so it does not
# implicitly request libstdc++. This keeps the very large libstdc++-arm-none-eabi-newlib package out
# of the QEMU image while retaining g++ for compiling the C++ translation units above.
arm-none-eabi-gcc $FLAGS -nostartfiles --specs=nosys.specs -Wl,--gc-sections \
    -Wl,--defsym=JUNO_CODE_ORIGIN="$code_origin" -Wl,--defsym=JUNO_RAM_ORIGIN="$ram_origin" -T /harness/link.ld \
    startup.o shim.o program.o -o program.elf -lm -lc -lgcc
# -icount ties the virtual clock to the instruction count, so SysTick (and with it every preemption of a threaded
# program) strikes at the same instructions on every run: a failure under preemption reproduces exactly.
timeout 60 qemu-system-arm -M $machine -nographic -icount shift=4,align=off,sleep=off \
    -semihosting-config enable=on,target=native -kernel program.elf 2>&1
