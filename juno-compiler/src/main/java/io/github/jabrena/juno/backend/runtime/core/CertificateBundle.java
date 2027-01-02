package io.github.jabrena.juno.backend.runtime.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Trusted root certificates in the binary bundle format the ESP32 core's {@code WiFiClientSecure::setCACertBundle}
 * reads: a big-endian 16-bit count, then for each root its subject name's length and its public key's length (16 bits
 * each), the DER subject name and the DER {@code SubjectPublicKeyInfo}. Roots are sorted by subject name, since the
 * core finds a server chain's issuer with a binary search over them.
 *
 * @since 0.1.0
 */
final class CertificateBundle {
    private static final int BYTES_PER_LINE = 16;
    private static final int MAX_FIELD = 0xFFFF;
    private static final Pattern PEM_BLOCK =
            Pattern.compile("-----BEGIN CERTIFICATE-----\\R.*?-----END CERTIFICATE-----\\R?", Pattern.DOTALL);

    private final List<Root> roots;

    private CertificateBundle(List<Root> roots) {
        this.roots = roots;
    }

    /** The bundle of every certificate in the PEM text {@code pem}; text between the certificates is ignored. */
    static CertificateBundle fromPem(String pem) {
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            List<Root> roots = new ArrayList<>();
            Matcher block = PEM_BLOCK.matcher(pem);
            while (block.find()) {
                X509Certificate x509 = (X509Certificate) factory.generateCertificate(
                        new ByteArrayInputStream(block.group().getBytes(StandardCharsets.US_ASCII)));
                roots.add(new Root(x509.getSubjectX500Principal().getEncoded(), x509.getPublicKey().getEncoded()));
            }
            roots.sort(Comparator.comparing(Root::subject, Arrays::compareUnsigned));
            return new CertificateBundle(List.copyOf(roots));
        } catch (CertificateException exception) {
            throw new IllegalStateException("Cannot read the trusted root certificates", exception);
        }
    }

    int size() {
        return roots.size();
    }

    byte[] bytes() {
        ByteArrayOutputStream bundle = new ByteArrayOutputStream();
        writeLength(bundle, roots.size());
        for (Root root : roots) {
            writeLength(bundle, root.subject().length);
            writeLength(bundle, root.publicKey().length);
            bundle.writeBytes(root.subject());
            bundle.writeBytes(root.publicKey());
        }
        return bundle.toByteArray();
    }

    /** The bundle as a C++ {@code static const uint8_t name[]} definition, sixteen bytes a line. */
    String cArray(String name) {
        return cBytes(name, bytes());
    }

    /**
     * Every certificate in the PEM text {@code pem} as DER bytes in C++ arrays, {@code name_0}, {@code name_1}, ..., and
     * a table {@code name} of {@code {bytes, length}} entries of type {@code entryType}, which the caller defines. A TLS
     * library that parses DER in place (Mbed TLS's {@code mbedtls_x509_crt_parse_der_nocopy}) then keeps the bytes in
     * flash, instead of a heap copy of every root as it makes when it parses PEM text.
     */
    static String cDerTable(String name, String entryType, String pem) {
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            StringBuilder arrays = new StringBuilder();
            StringBuilder table = new StringBuilder("static const ").append(entryType).append(' ').append(name)
                    .append("[] = {\n");
            Matcher block = PEM_BLOCK.matcher(pem);
            int count = 0;
            while (block.find()) {
                byte[] der = factory.generateCertificate(
                        new ByteArrayInputStream(block.group().getBytes(StandardCharsets.US_ASCII))).getEncoded();
                if (der.length > MAX_FIELD) {
                    throw new IllegalStateException("A " + der.length + "-byte certificate does not fit 16 bits");
                }
                String array = name + "_" + count;
                arrays.append(cBytes(array, der));
                table.append("  {").append(array).append(", ").append(der.length).append("u},\n");
                count++;
            }
            if (count == 0) {
                throw new IllegalStateException("The trusted roots must contain at least one PEM certificate");
            }
            return arrays.append(table).append("};\n").toString();
        } catch (CertificateException exception) {
            throw new IllegalStateException("Cannot read the trusted root certificates", exception);
        }
    }

    /** {@code bytes} as a C++ {@code static const uint8_t name[]} definition, sixteen bytes a line. */
    private static String cBytes(String name, byte[] bytes) {
        StringBuilder array = new StringBuilder("static const uint8_t ").append(name).append("[] = {");
        for (int index = 0; index < bytes.length; index++) {
            array.append(index % BYTES_PER_LINE == 0 ? "\n  " : " ")
                    .append(String.format("0x%02x", bytes[index] & 0xFF))
                    .append(index + 1 < bytes.length ? "," : "");
        }
        return array.append("\n};\n").toString();
    }

    /** A custom PEM trust anchor as a C++ raw string for an ESP32 {@code WiFiClientSecure}. */
    static String cPem(String name, String pem) {
        Matcher blocks = PEM_BLOCK.matcher(pem);
        StringBuilder certificates = new StringBuilder();
        while (blocks.find()) {
            certificates.append(blocks.group().stripTrailing()).append('\n');
        }
        if (certificates.isEmpty()) {
            throw new IllegalStateException("A custom TLS CA must contain at least one PEM certificate");
        }
        String value = certificates.toString();
        if (value.contains(")JUNO_CA\"")) {
            throw new IllegalStateException("A custom TLS CA contains the reserved C++ raw-string delimiter");
        }
        return "static const char " + name + "[] = R\"JUNO_CA(\n" + value + ")JUNO_CA\";\n";
    }

    /**
     * The PEM text without the certificates whose elliptic-curve key is {@code fieldSize} bits wide. A TLS library built
     * without that curve refuses the whole list when one such root is present, so those roots are left out.
     */
    static String pemWithoutCurve(String pem, int fieldSize) {
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            StringBuilder kept = new StringBuilder();
            Matcher block = PEM_BLOCK.matcher(pem);
            while (block.find()) {
                X509Certificate x509 = (X509Certificate) factory.generateCertificate(
                        new ByteArrayInputStream(block.group().getBytes(StandardCharsets.US_ASCII)));
                if (x509.getPublicKey() instanceof ECPublicKey key
                        && key.getParams().getCurve().getField().getFieldSize() == fieldSize) {
                    continue;
                }
                kept.append(block.group().stripTrailing()).append('\n');
            }
            return kept.toString();
        } catch (CertificateException exception) {
            throw new IllegalStateException("Cannot read the trusted root certificates", exception);
        }
    }

    private static void writeLength(ByteArrayOutputStream bundle, int length) {
        if (length > MAX_FIELD) {
            throw new IllegalStateException("A certificate bundle field of " + length + " bytes does not fit 16 bits");
        }
        bundle.write(length >> 8);
        bundle.write(length & 0xFF);
    }

    /** One trusted root: its DER subject name and DER public key, as the bundle stores them. */
    private static final class Root {
        private final byte[] subject;
        private final byte[] publicKey;

        Root(byte[] subject, byte[] publicKey) {
            this.subject = subject;
            this.publicKey = publicKey;
        }

        byte[] subject() {
            return subject;
        }

        byte[] publicKey() {
            return publicKey;
        }
    }
}
