package io.github.jabrena.juno.hardware.device.ir;

/**
 * A demodulating infrared receiver module connected to one signal pin.
 *
 * @since 0.1.0
 */
public interface InfraredReceiver {
    /** The Arduino pin carrying the receiver module's digital signal. */
    int signalPin();

    /** The carrier driver required by this receiver. */
    InfraredDriver.Type driver();
}
