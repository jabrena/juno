package io.github.jabrena.juno.maven;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DualCoreImageTest {
    @Test
    @DisplayName("Places the M4 image where each Portenta flash split starts it")
    void shouldPlaceTheM4ImageForEachSplit() {
        assertEquals(0x14_0000, DualCoreImage.forFqbn("arduino:mbed_portenta:envie_m7:split=75_25").orElseThrow()
                .m4Offset());
        assertEquals(0xC_0000, DualCoreImage.forFqbn("arduino:mbed_portenta:envie_m7:split=50_50,target_core=cm4")
                .orElseThrow().m4Offset());
        assertTrue(DualCoreImage.forFqbn("arduino:mbed_portenta:envie_m7:split=100_0").isEmpty());
    }

    @Test
    @DisplayName("Joins the images with erased flash between them")
    void shouldJoinTheImagesWithErasedPadding() {
        byte[] joined = new DualCoreImage(6).combine(new byte[] {1, 2}, new byte[] {7, 8, 9});

        assertArrayEquals(new byte[] {1, 2, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 7, 8, 9}, joined);
    }

    @Test
    @DisplayName("Refuses an M7 image that runs into the M4 image")
    void shouldRefuseAnOversizedM7Image() {
        assertThrows(ArduinoCliException.class, () -> new DualCoreImage(2).combine(new byte[3], new byte[1]));
    }
}
