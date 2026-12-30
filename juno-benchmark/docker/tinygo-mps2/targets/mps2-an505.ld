/* The code and data RAM of QEMU's mps2-an505 (secure aliases), as in the emulated Arduino platform's boards.txt. */
MEMORY
{
    FLASH_TEXT (rw) : ORIGIN = 0x10000000, LENGTH = 2M
    RAM (xrw)       : ORIGIN = 0x38000000, LENGTH = 2M
}

_stack_size = 4K;

INCLUDE "targets/arm.ld"
