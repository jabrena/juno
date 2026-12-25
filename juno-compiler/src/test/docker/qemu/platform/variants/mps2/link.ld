/*
 * The emulated machine's code RAM and data RAM, whose origins boards.txt sets per board (JUNO_CODE_ORIGIN and
 * JUNO_RAM_ORIGIN). QEMU's -kernel loader places both at their addresses.
 */
MEMORY
{
  CODE (rx)  : ORIGIN = JUNO_CODE_ORIGIN, LENGTH = 2M
  RAM  (rwx) : ORIGIN = JUNO_RAM_ORIGIN, LENGTH = 2M
}

ENTRY(Reset_Handler)

SECTIONS
{
  .text : {
    KEEP(*(.isr_vector))
    *(.text*)
    *(.rodata*)
    . = ALIGN(4);
  } > CODE

  /* C++ constructors, which Reset_Handler runs through __libc_init_array. */
  .init_array : {
    __preinit_array_start = .;
    KEEP(*(.preinit_array*))
    __preinit_array_end = .;
    __init_array_start = .;
    KEEP(*(SORT(.init_array.*)))
    KEEP(*(.init_array))
    __init_array_end = .;
  } > CODE

  .ARM.exidx : { *(.ARM.exidx*) } > CODE

  .data : { *(.data*) . = ALIGN(4); } > RAM

  .bss : {
    _sbss = .;
    *(.bss*)
    *(COMMON)
    . = ALIGN(4);
    _ebss = .;
  } > RAM

  _estack = ORIGIN(RAM) + LENGTH(RAM);
  PROVIDE(end = _ebss);
}
