/* The code and data RAM of QEMU's mps2-an505, as in the emulated Arduino platform's boards.txt. */
MEMORY
{
    CODE : ORIGIN = 0x10000000, LENGTH = 2M
    RAM  : ORIGIN = 0x38000000, LENGTH = 2M
}

_estack = ORIGIN(RAM) + LENGTH(RAM);

SECTIONS
{
    .text : {
        KEEP(*(.isr_vector))
        *(.text*)
        *(.rodata*)
        . = ALIGN(4);
        *(.ARM.exidx*)
        . = ALIGN(4);
        _etext = .;
        _sidata = _etext;
    } > CODE

    .data : AT ( _sidata )
    {
        . = ALIGN(4);
        _sdata = .;
        *(.data*)
        . = ALIGN(4);
        _edata = .;
    } > RAM

    .bss (NOLOAD) :
    {
        . = ALIGN(4);
        _sbss = .;
        *(.bss*)
        *(COMMON)
        . = ALIGN(4);
        _ebss = .;
    } > RAM
}
