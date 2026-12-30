# The Cortex-M33 of the Pico 2 W and the UNO Q, on the machine their Arduino sketches run on. The CPU starts in the secure
# state, so the addresses here and in the linker script are the secure aliases.
QEMU_ARCH = arm
QEMU_MACHINE = mps2-an505

CFLAGS += -mthumb -mcpu=cortex-m33 -mfloat-abi=hard -mfpu=fpv5-sp-d16
CFLAGS += -DQEMU_SOC_MPS2 -DMPS2_UART0=0x50200000 -DCPU_FREQ_HZ=20000000u
CFLAGS += -DMICROPY_HW_MCU_NAME='"Cortex-M33"'

LDSCRIPT = boards/JUNO_AN505/mps2-an505.ld

SRC_BOARD_O = shared/runtime/gchelper_generic.o

MPY_CROSS_FLAGS += -march=armv7emsp

SUPPORTS_HARDWARE_FP_SINGLE = 1
