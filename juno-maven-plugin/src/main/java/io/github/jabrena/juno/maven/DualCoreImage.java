package io.github.jabrena.juno.maven;

import java.util.Arrays;
import java.util.Optional;

/**
 * One over-the-air image holding both cores of a Portenta H7: the M7 sketch, padded with erased flash ({@code 0xFF})
 * up to where the flash split places the M4 image, then the M4 image. The Arduino bootloader writes an update from the
 * start of the M7 application ({@code 0x08040000}) onward, so this one image installs both cores; the M4 image moves
 * only when the split does. {@code m4Offset} is the M4 image's distance from the M7 application's start.
 *
 * @since 0.3.0
 */
record DualCoreImage(int m4Offset) {
    private static final int M7_APPLICATION = 0x0804_0000;
    private static final byte ERASED = (byte) 0xFF;

    /** The layout the FQBN's {@code split} menu option selects; empty for a split that keeps the M4 in SDRAM. */
    static Optional<DualCoreImage> forFqbn(String fqbn) {
        if (fqbn.contains("split=75_25")) {
            return Optional.of(new DualCoreImage(0x0818_0000 - M7_APPLICATION));
        }
        if (fqbn.contains("split=50_50")) {
            return Optional.of(new DualCoreImage(0x0810_0000 - M7_APPLICATION));
        }
        return Optional.empty();
    }

    /** The two images as one; fails when the M7 image runs into the M4's place. */
    byte[] combine(byte[] m7, byte[] m4) {
        if (m7.length > m4Offset) {
            throw new ArduinoCliException("The M7 image (" + m7.length + " bytes) does not fit before the M4 image at "
                    + "offset " + m4Offset);
        }
        byte[] image = new byte[m4Offset + m4.length];
        Arrays.fill(image, m7.length, m4Offset, ERASED);
        System.arraycopy(m7, 0, image, 0, m7.length);
        System.arraycopy(m4, 0, image, m4Offset, m4.length);
        return image;
    }
}
