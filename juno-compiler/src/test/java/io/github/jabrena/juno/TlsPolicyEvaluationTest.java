package io.github.jabrena.juno;

import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.board.TlsCapabilities;
import io.github.jabrena.juno.board.TlsPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TLS policy evaluation")
class TlsPolicyEvaluationTest {

    private static TlsCapabilities withUnknownTrustAnchors(TlsCapabilities capabilities) {
        // No shipped board reports unknown trust anchors any more, so derive one from a native-dependent TLS client.
        return new TlsCapabilities(capabilities.implementation(), capabilities.minimumVersion(),
                capabilities.maximumVersion(), capabilities.certificateChainValidation(),
                capabilities.hostnameVerification(), capabilities.certificateValidityDates(),
                TlsCapabilities.TrustAnchors.UNKNOWN, capabilities.clientCertificates(),
                capabilities.trustBundleIdentity(), capabilities.trustBundleHash());
    }

    private static HttpReachability reach(Set<HttpReachability.Scheme> schemes, Set<HttpReachability.Feature> features) {
        return new HttpReachability(schemes, features);
    }

    @Test
    void shouldDeriveDefaultFromClientDefaults() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTPS), Set.of()), Board.NANO_ESP32.tlsCapabilities());

        assertThat(evaluation.policy()).isEqualTo(TlsPolicy.DEFAULT);
        assertThat(evaluation.findings()).isEmpty();
    }

    @Test
    void shouldDeriveAuditFromPlainHttpAndStillBuild() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTP), Set.of()), Board.UNO_R4_WIFI.tlsCapabilities());

        assertThat(evaluation.policy()).isEqualTo(TlsPolicy.AUDIT);
        assertThat(evaluation.findings()).containsExactly(TlsPolicyEvaluation.Finding.PLAIN_HTTP);
        assertThatCode(evaluation::rejectIfNeeded).doesNotThrowAnyException();
    }

    @Test
    void shouldDeriveAuditFromUnknownSchemesAndDowngradingRedirects() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTPS, HttpReachability.Scheme.UNKNOWN),
                        Set.of(HttpReachability.Feature.REDIRECTS, HttpReachability.Feature.DOWNGRADING_REDIRECTS)),
                Board.NANO_ESP32.tlsCapabilities());

        assertThat(evaluation.policy()).isEqualTo(TlsPolicy.AUDIT);
        assertThat(evaluation.findings()).containsExactlyInAnyOrder(
                TlsPolicyEvaluation.Finding.UNKNOWN_SCHEME,
                TlsPolicyEvaluation.Finding.REDIRECT_DOWNGRADE);
    }

    @Test
    void shouldDeriveHttpsOnlyFromARedirectPolicyThatStaysOnHttps() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTPS), Set.of(HttpReachability.Feature.REDIRECTS)),
                Board.NANO_ESP32.tlsCapabilities());

        assertThat(evaluation.policy()).isEqualTo(TlsPolicy.HTTPS_ONLY);
        assertThat(evaluation.findings()).isEmpty();
    }

    @Test
    void shouldDeriveStrictTlsFromTrustOfTheProgramsOwn() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTPS),
                        Set.of(HttpReachability.Feature.REDIRECTS, HttpReachability.Feature.CUSTOM_TRUST)),
                Board.PORTENTA_H7.tlsCapabilities());

        assertThat(evaluation.policy()).isEqualTo(TlsPolicy.STRICT_TLS);
    }

    @Test
    void shouldReportUnprovenBoardTrustWithoutFailing() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTPS), Set.of()), withUnknownTrustAnchors(Board.UNO_R4_WIFI.tlsCapabilities()));

        assertThat(evaluation.policy()).isEqualTo(TlsPolicy.DEFAULT);
        assertThat(evaluation.findings()).containsExactly(TlsPolicyEvaluation.Finding.TRUST_SOURCE_UNPROVEN);
        assertThatCode(evaluation::rejectIfNeeded).doesNotThrowAnyException();
    }

    @Test
    void shouldFailHttpsOnABoardWithoutATlsClient() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTPS), Set.of()), Board.UNO_R3.tlsCapabilities());

        assertThat(evaluation.findings()).contains(TlsPolicyEvaluation.Finding.NO_TLS_CLIENT);
        assertThatThrownBy(evaluation::rejectIfNeeded)
                .isInstanceOf(CompileException.class)
                .hasMessageContaining("the board has no TLS client");
    }

    @Test
    void shouldAllowPlainHttpOnABoardWithoutATlsClient() {
        TlsPolicyEvaluation evaluation = TlsPolicyEvaluation.evaluate(
                reach(Set.of(HttpReachability.Scheme.HTTP), Set.of()), Board.UNO_R3.tlsCapabilities());

        assertThat(evaluation.findings()).containsExactly(TlsPolicyEvaluation.Finding.PLAIN_HTTP);
        assertThatCode(evaluation::rejectIfNeeded).doesNotThrowAnyException();
    }
}
