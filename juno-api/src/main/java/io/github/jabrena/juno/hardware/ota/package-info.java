/**
 * Over-the-air firmware updates. {@link io.github.jabrena.juno.hardware.ota.Ota}, which
 * {@link io.github.jabrena.juno.hardware.MCU#getOta()} hands out, writes a new application image into the board's
 * inactive flash slot, checks its SHA-256, boots it, and rolls back unless the new image confirms itself.
 */
@NullMarked
package io.github.jabrena.juno.hardware.ota;

import org.jspecify.annotations.NullMarked;
