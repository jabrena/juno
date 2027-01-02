package io.github.jabrena.juno.hardware.device.ir;

/**
 * An infrared emitter module that configures the low-level transport required by its circuit.
 *
 * @since 0.1.0
 */
public interface InfraredEmitter {
    /** The Arduino pin driving the emitter module's digital signal. */
    int signalPin();

    /** The carrier driver required by this emitter. */
    InfraredDriver.Type driver();
}
