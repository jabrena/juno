package io.github.jabrena.juno.jdk.security.cert;

/**
 * Board transport access to the encoded certificate held by a JDK-shaped certificate.
 *
 * @since 0.3.0
 */
public final class CertificateData {
    private CertificateData() {}

    /** Returns the certificate's PEM representation. */
    public static String pem(Certificate certificate) {
        return certificate.pem();
    }
}
