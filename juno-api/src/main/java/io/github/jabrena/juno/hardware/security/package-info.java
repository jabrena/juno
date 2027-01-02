/**
 * Secrets kept off the SD card and out of the firmware: {@link io.github.jabrena.juno.hardware.security.SecretStore}
 * reads named values, and {@link io.github.jabrena.juno.hardware.MCU#getSecretStore} selects the board's
 * store — the Portenta H7's SE050C2, an ESP32 board's NVS, the Pico 2 W's TrustZone firmware or an AVR UNO's EEPROM.
 * Secrets are found by name alone. Other boards have none.
 *
 * @since 0.1.0
 */
@NullMarked
package io.github.jabrena.juno.hardware.security;

import org.jspecify.annotations.NullMarked;
