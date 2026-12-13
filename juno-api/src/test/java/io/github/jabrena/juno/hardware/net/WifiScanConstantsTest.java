package io.github.jabrena.juno.hardware.net;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Wifi scan constants")
class WifiScanConstantsTest {
    @Test
    @DisplayName("A network begin() did not hear mirrors Arduino's WL_NO_SSID_AVAIL and no other status")
    void shouldMirrorArduinoNoSsidAvailable() {
        // When & Then
        assertThat(Wifi.STATUS_SSID_NOT_FOUND).isEqualTo(1);
        assertThat(List.of(Wifi.STATUS_SSID_NOT_FOUND, Wifi.STATUS_CONNECTED, Wifi.STATUS_AP_LISTENING,
                Wifi.STATUS_NO_SHIELD)).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("Bands are named by their frequency and security types are distinct")
    void shouldKeepBandsAndSecurityTypesDistinct() {
        // When & Then
        assertThat(List.of(Wifi.BAND_2_4_GHZ, Wifi.BAND_5_GHZ)).containsExactly(2400, 5000);
        assertThat(List.of(Wifi.SECURITY_OPEN, Wifi.SECURITY_PERSONAL, Wifi.SECURITY_ENTERPRISE,
                Wifi.SECURITY_UNKNOWN)).doesNotHaveDuplicates();
    }
}
