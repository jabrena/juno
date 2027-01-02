package io.github.jabrena.juno.util.qr;

/**
 * The four QR error-correction levels, from the most data per symbol to the most damage tolerated. A higher level
 * makes the same payload need a larger symbol.
 *
 * @since 0.3.0
 */
public enum QrErrorCorrection {
    /** Recovers about 7% of the codewords; the most data per symbol. */
    LOW(1),
    /** Recovers about 15% of the codewords. */
    MEDIUM(0),
    /** Recovers about 25% of the codewords. */
    QUARTILE(3),
    /** Recovers about 30% of the codewords; the least data per symbol. */
    HIGH(2);

    private final int formatBits;

    QrErrorCorrection(int formatBits) {
        this.formatBits = formatBits;
    }

    /** The row of this level in the encoder's block tables: L, M, Q, H map to 0 to 3. */
    int tableIndex() {
        return formatBits ^ 1;
    }

    /** The two bits the format information carries for this level. */
    int formatBits() {
        return formatBits;
    }
}
