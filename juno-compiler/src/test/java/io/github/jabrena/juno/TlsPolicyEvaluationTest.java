package io.github.jabrena.juno;

import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.board.TlsCapabilities;
import io.github.jabrena.juno.board.TlsPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TLS policy evaluation")
class TlsPolicyEvaluationTest {

    @Test
    void shouldReportPlainHttpWithoutChangingDefaultBehavior() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(TlsPolicy.DEFAULT,
                new HttpReachability(Set.of(HttpReachability.Scheme.HTTP), Set.of()),
                Board.UNO_R4_WIFI.tlsCapabilities());

        assertThat(evaluation.findings()).containsExactly(TlsPolicyEvaluation.Finding.PLAIN_HTTP);
        assertThat(evaluation.allowed()).isTrue();
    }

    @Test
    void shouldRejectPlainHttpUnderHttpsOnly() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(TlsPolicy.HTTPS_ONLY,
                new HttpReachability(Set.of(HttpReachability.Scheme.HTTP), Set.of()),
                Board.UNO_R4_WIFI.tlsCapabilities());

        assertThat(evaluation.allowed()).isFalse();
        assertThat(evaluation.findings()).containsExactly(TlsPolicyEvaluation.Finding.PLAIN_HTTP);
    }

    @Test
    void shouldRejectUnknownSchemesAndRedirectsUnderStrictTls() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(TlsPolicy.STRICT_TLS,
                new HttpReachability(Set.of(HttpReachability.Scheme.HTTPS, HttpReachability.Scheme.UNKNOWN),
                        Set.of(HttpReachability.Feature.REDIRECTS)),
                Board.NANO_ESP32.tlsCapabilities());

        assertThat(evaluation.allowed()).isFalse();
        assertThat(evaluation.findings()).containsExactlyInAnyOrder(
                TlsPolicyEvaluation.Finding.UNKNOWN_SCHEME,
                TlsPolicyEvaluation.Finding.REDIRECT_POLICY_UNPROVEN);
    }

    @Test
    void shouldExposeUnprovenTrustPropertiesInAudit() {
        TlsCapabilities capabilities = Board.UNO_R4_WIFI.tlsCapabilities();
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(TlsPolicy.AUDIT,
                new HttpReachability(Set.of(HttpReachability.Scheme.HTTPS), Set.of()), capabilities);

        assertThat(evaluation.findings()).containsExactly(TlsPolicyEvaluation.Finding.TRUST_SOURCE_UNPROVEN);
        assertThat(evaluation.allowed()).isTrue();
    }
}
