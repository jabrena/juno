package io.github.jabrena.juno;

import io.github.jabrena.juno.board.Board;
import io.github.jabrena.juno.board.TlsCapabilities;

import java.util.Locale;

/**
 * Static TLS properties known from the selected Juno board runtime.
 *
 * @since 0.3.0
 */
public record TlsSecurityProfile(String implementation, String trustSource, String rootBundleHash,
                                 String certificateDateValidation, String hostnameVerification, String evidence) {
    /** Returns the legacy view of the compiler's board capability model. */
    public static TlsSecurityProfile forBoard(Board board) {
        TlsCapabilities capabilities = board.tlsCapabilities();
        return new TlsSecurityProfile(capabilities.implementation(),
                capabilities.trustAnchors().name().toLowerCase(Locale.ROOT), capabilities.trustBundleHash(),
                assurance(capabilities.certificateValidityDates()), assurance(capabilities.hostnameVerification()),
                "compiler-board-capability-model");
    }

    private static String assurance(TlsCapabilities.Assurance assurance) {
        return assurance.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
