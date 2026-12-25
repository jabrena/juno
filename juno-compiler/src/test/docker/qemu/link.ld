/*
 * The emulated machine's code RAM and data RAM, whose origins run.sh passes per board (JUNO_CODE_ORIGIN and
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
