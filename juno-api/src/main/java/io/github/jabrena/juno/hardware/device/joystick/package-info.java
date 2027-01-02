/**
 * Drivers for joystick shields, currently {@link io.github.jabrena.juno.hardware.device.joystick.JoystickShield}: the
 * JoyStick Shield V1.A, a two-axis analog thumbstick plus seven push buttons, wired for the shield's fixed pinout.
 *
 * <p>A shield here needs no compiler intrinsic: every operation is built from
 * {@link io.github.jabrena.juno.hardware.gpio.Gpio} pin operations.
 *
 * <p>{@link io.github.jabrena.juno.hardware.device.joystick.VrParkJoystick} is a Bluetooth LE remote with a thumbstick,
 * read through a {@link io.github.jabrena.juno.hardware.hid.BluetoothHidHost}.
 *
 * @since 0.3.0
 */
@NullMarked
package io.github.jabrena.juno.hardware.device.joystick;

import org.jspecify.annotations.NullMarked;
