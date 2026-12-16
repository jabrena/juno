package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.button.Button;

/** The M5Stack Chain Captain's PMIC-managed power button. */
final class NativePowerButton implements Button {
    @Override
    public boolean isPressed() {
        return powerButtonIsPressed();
    }

    @Override
    public boolean wasPressed() {
        return powerButtonWasPressed();
    }

    private native boolean powerButtonIsPressed();

    private native boolean powerButtonWasPressed();
}
