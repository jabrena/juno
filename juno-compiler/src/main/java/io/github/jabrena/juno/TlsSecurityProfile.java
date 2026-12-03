package io.github.jabrena.juno;

import io.github.jabrena.juno.board.Board;

/** Static TLS properties known from the selected Juno board runtime. */
public record TlsSecurityProfile(String implementation, String trustSource, String rootBundleHash,
                                 String certificateDateValidation, String hostnameVerification, String evidence) {
    private static final String JUNO_ROOT_BUNDLE_HASH = "sha256:796f1389bfea13c0ed78f663b765baaff54a508e5483786bd6ece73c5e3e3cbe";

    /** Returns the compiler-known profile for {@code board}; firmware-dependent properties remain unknown. */
    public static TlsSecurityProfile forBoard(Board board) {
        return switch (board) {
            case UNO_R4_WIFI -> new TlsSecurityProfile(
                    "uno-r4-wifi-coprocessor-tls", "coprocessor-firmware-roots", "unknown", "unknown", "unknown",
                    "compiler-runtime-profile");
            case NANO_ESP32, AI_THINKER_ESP32_CAM, M5_CARDPUTER -> new TlsSecurityProfile(
                    "esp32-mbedtls", "juno-mozilla-root-bundle", JUNO_ROOT_BUNDLE_HASH, "yes", "yes",
                    "compiler-runtime-profile");
            case PICO_2_W -> new TlsSecurityProfile(
                    "arduino-pico-bearssl", "juno-mozilla-root-bundle", JUNO_ROOT_BUNDLE_HASH, "yes", "yes",
                    "compiler-runtime-profile");
            case PORTENTA_H7 -> new TlsSecurityProfile(
                    "portenta-mbedtls", "juno-mozilla-root-set", "unknown", "yes", "yes",
                    "compiler-runtime-profile");
            case UNO_R3 -> new TlsSecurityProfile(
                    "none", "none", "none", "no", "no", "compiler-runtime-profile");
        };
    }
}
