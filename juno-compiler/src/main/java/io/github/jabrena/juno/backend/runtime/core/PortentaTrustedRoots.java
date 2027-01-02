package io.github.jabrena.juno.backend.runtime.core;

import io.github.jabrena.juno.backend.runtime.RuntimeSource;

/**
 * The trusted roots of the Portenta's Mbed TLS clients, kept apart from {@link MbedPortentaCoreRuntime} so the HTTPS
 * and STARTTLS adapters share one definition.
 *
 * @since 0.3.0
 */
final class PortentaTrustedRoots {
    private final RuntimeSource runtimeSource;

    PortentaTrustedRoots(RuntimeSource runtimeSource) {
        this.runtimeSource = runtimeSource;
    }

    /**
     * The roots the Portenta's TLS clients trust. {@code JUNO_TLS_CA} replaces the Mozilla bundle with a custom CA, as on
     * the ESP32 cores. The Portenta's Mbed TLS build compiles out SECP521R1, so the bundle leaves out the P-521 root that
     * would otherwise make it refuse the whole list.
     */
    private String pem() {
        String customCa = System.getenv("JUNO_TLS_CA");
        return customCa != null && !customCa.isBlank()
                ? customCa
                : CertificateBundle.pemWithoutCurve(runtimeSource.load("esp32/ca-certificates.pem"), 521);
    }

    /**
     * The trusted roots as one file-scope definition shared by the HTTPS and STARTTLS clients, kept once by its guard
     * when a program uses both: every root's DER bytes in flash, and {@code juno_portenta_ca_chain()}, which builds one
     * Mbed TLS chain from them on first use. {@code mbedtls_x509_crt_parse_der_nocopy} parses each root in place, so
     * the heap holds only the parsed fields and the certificates stay in flash. A root that does not parse is skipped;
     * with none parsed the chain is missing and no connection is made.
     */
    String definition() {
        return "#ifndef JUNO_PORTENTA_TRUST_ROOTS\n#define JUNO_PORTENTA_TRUST_ROOTS\n#include \"mbedtls/x509_crt.h\"\n"
                + "struct JunoPortentaRoot {\n  const uint8_t* der;\n  uint16_t length;\n};\n"
                + CertificateBundle.cDerTable("juno_portenta_roots_der", "JunoPortentaRoot", pem())
                + """
                static mbedtls_x509_crt juno_portenta_roots;
                static bool juno_portenta_roots_parsed = false;

                static mbedtls_x509_crt* juno_portenta_ca_chain() {
                  if (!juno_portenta_roots_parsed) {
                    mbedtls_x509_crt_init(&juno_portenta_roots);
                    int parsed = 0;
                    for (const JunoPortentaRoot& root : juno_portenta_roots_der) {
                      if (mbedtls_x509_crt_parse_der_nocopy(&juno_portenta_roots, root.der, root.length) == 0) parsed++;
                    }
                    if (parsed == 0) {
                      mbedtls_x509_crt_free(&juno_portenta_roots);
                      return nullptr;
                    }
                    juno_portenta_roots_parsed = true;
                  }
                  return &juno_portenta_roots;
                }
                #endif
                """;
    }
}
