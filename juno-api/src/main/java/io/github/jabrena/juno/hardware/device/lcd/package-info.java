/**
 * Drivers for character LCD shields, currently
 * {@link io.github.jabrena.juno.hardware.device.lcd.LcdKeypadShield}: a 16x2 HD44780-compatible display in
 * 4-bit mode plus 5 buttons read from a single resistor-ladder analog pin, wired for the shield's
 * standard pinout.
 *
 * <p>Unlike the board's LED matrix, a shield here needs no new compiler intrinsic —
 * every operation is built entirely from {@link io.github.jabrena.juno.hardware.gpio.Gpio} pin
 * operations and {@link io.github.jabrena.juno.util.Delay}.
 *
 * @since 0.1.0
 */
@NullMarked
package io.github.jabrena.juno.hardware.device.lcd;

import org.jspecify.annotations.NullMarked;
