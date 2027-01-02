package io.github.jabrena.juno.hardware.device.ir.hx;

import io.github.jabrena.juno.hardware.device.ir.InfraredDriver;
import io.github.jabrena.juno.hardware.device.ir.InfraredReceiver;

/**
 * An HX-M121 38 kHz demodulating infrared receiver.
 *
 * @since 0.1.0
 */
public final class HXM121InfraredReceiver implements InfraredReceiver {
    private static final InfraredDriver.Type DRIVER = InfraredDriver.Type.HX;
    private final int signalPin;

    /** Creates an HX-M121 receiver connected to {@code signalPin}. */
    public HXM121InfraredReceiver(int signalPin) {
        if (signalPin < -1) {
            throw new IllegalArgumentException("HX-M121 infrared receiver signal pin must be -1 or non-negative");
        }
        this.signalPin = signalPin;
    }

    @Override
    public int signalPin() {
        return signalPin;
    }

    @Override
    public InfraredDriver.Type driver() {
        return DRIVER;
    }
}
