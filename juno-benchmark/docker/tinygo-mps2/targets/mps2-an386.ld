/* The code and data RAM of QEMU's mps2-an386, as in the emulated Arduino platform's boards.txt. */
MEMORY
{
    FLASH_TEXT (rw) : ORIGIN = 0x00000000, LENGTH = 2M
    RAM (xrw)       : ORIGIN = 0x20000000, LENGTH = 2M
}

_stack_size = 4K;

INCLUDE "targets/arm.ld"
