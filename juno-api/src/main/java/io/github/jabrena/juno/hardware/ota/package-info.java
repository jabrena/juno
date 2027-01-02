/**
 * Over-the-air firmware updates. {@link io.github.jabrena.juno.hardware.ota.Ota}, which
 * {@link io.github.jabrena.juno.hardware.MCU#getOta()} hands out, writes a new application image into the board's
 * inactive flash slot (or, on the Portenta H7, the bootloader's QSPI update file), checks its SHA-256, boots it, and
 * on the boards that can roll back returns to the previous image unless the new one confirms itself.
 *
 * @since 0.3.0
 */
@NullMarked
package io.github.jabrena.juno.hardware.ota;

import org.jspecify.annotations.NullMarked;
