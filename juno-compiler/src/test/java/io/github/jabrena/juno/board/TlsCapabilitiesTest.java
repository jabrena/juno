package io.github.jabrena.juno.board;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TLS capability model")
class TlsCapabilitiesTest {

    @ParameterizedTest
    @EnumSource(value = Board.class, names = "UNO_R3")
    void shouldReportTlsUnavailableForBoardsWithoutWifi(Board board) {
        assertThat(board.tlsCapabilities()).isEqualTo(TlsCapabilities.unavailable());
    }

    @Test
    void shouldDescribeEsp32TrustAndTlsCeiling() {
        TlsCapabilities capabilities = Board.NANO_ESP32.tlsCapabilities();

        assertThat(capabilities.minimumVersion()).isEqualTo(TlsCapabilities.TlsVersion.TLS_1_2);
        assertThat(capabilities.maximumVersion()).isEqualTo(TlsCapabilities.TlsVersion.TLS_1_2);
        assertThat(capabilities.trustAnchors()).isEqualTo(TlsCapabilities.TrustAnchors.CUSTOM_SUPPORTED);
        assertThat(capabilities.hostnameVerification()).isEqualTo(TlsCapabilities.Assurance.NATIVE_DEPENDENT);
        assertThat(capabilities.trustBundleIdentity()).isEqualTo("mozilla-root-bundle");
    }

    @Test
    void shouldPinTheCheckedInEsp32TrustBundle() throws IOException, NoSuchAlgorithmException {
        byte[] bundle;
        try (InputStream stream = Objects.requireNonNull(
                TlsCapabilitiesTest.class.getResourceAsStream("/runtime/esp32/ca-certificates.pem"))) {
            bundle = stream.readAllBytes();
        }

        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bundle));

        assertThat(Board.NANO_ESP32.tlsCapabilities().trustBundleHash()).isEqualTo("sha256:" + hash);
    }
}
