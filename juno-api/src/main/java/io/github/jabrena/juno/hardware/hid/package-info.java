/**
 * Human-interface devices the board can act as, or read. {@link io.github.jabrena.juno.hardware.hid.Mouse}, which
 * {@link io.github.jabrena.juno.hardware.MCU#getMouse()} hands out, is a USB HID mouse on a board with native USB;
 * {@link io.github.jabrena.juno.hardware.hid.BluetoothKeyboard}, which
 * {@link io.github.jabrena.juno.hardware.MCU#getBluetoothKeyboard()} hands out, is a Bluetooth LE HID keyboard on an
 * ESP32 board. {@link io.github.jabrena.juno.hardware.hid.BluetoothHidHost} is the other side: it reads a Bluetooth LE
 * input device, such as a joystick.
 *
 * <p>Once a program starts the mouse, it takes control of the pointer on whatever computer the board's USB port is
 * plugged into, so uploading such a sketch needs a known way to recover (disconnect the board, or use its
 * reset/bootloader sequence). The Bluetooth keyboard only types once a host has paired with it; remove the pairing on
 * the host to stop it.
 *
 * @since 0.1.0
 */
@NullMarked
package io.github.jabrena.juno.hardware.hid;

import org.jspecify.annotations.NullMarked;
