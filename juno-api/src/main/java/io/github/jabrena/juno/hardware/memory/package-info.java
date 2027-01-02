/**
 * Memory: {@link io.github.jabrena.juno.hardware.memory.BoardMemory} reports Juno's arena and the program's flash footprint;
 * {@link io.github.jabrena.juno.hardware.memory.ExternalMemory} gives explicit access to the board's external
 * memory (PSRAM on ESP32 boards, SDRAM on the Portenta H7) as caller-owned buffers and Java arrays.
 *
 * @since 0.3.0
 */
@NullMarked
package io.github.jabrena.juno.hardware.memory;

import org.jspecify.annotations.NullMarked;
