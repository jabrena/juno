package io.github.jabrena.juno.board;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    void shouldParsePoliciesCaseInsensitively() {
        assertThat(TlsPolicy.fromId("STRICT-TLS")).isEqualTo(TlsPolicy.STRICT_TLS);
        assertThat(TlsPolicy.DEFAULT.id()).isEqualTo("default");
    }

    @Test
    void shouldRejectUnknownPolicy() {
        assertThatThrownBy(() -> TlsPolicy.fromId("trust-all"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Unknown TLS policy");
    }
}
