package io.github.jabrena.juno.remote.mouldking;

/**
 * Wraps a Mould King telegram in the radio frame the module's XN297L-compatible receiver decodes, pre-whitened so
 * that it comes out right on BLE advertising channel 37 once the BLE controller whitens the advertising PDU: the
 * frame starts at byte 15 of the PDU, after the advertiser address, the flags and the manufacturer structure's header.
 *
 * <p>The steps follow BrickController2's {@code CryptTools.GetRfPayload} (MIT) as documented in J0EK3R's
 * bluetooth-protocols: preamble {@code 71 0F 55} and address {@code C5..C1}, each bit-reversed; the telegram; a CRC-16
 * (polynomial {@code 0x1021}) over the address and the bit-reversed telegram; whitening of address, telegram and CRC
 * with seed {@code 0x3F}, the XN297L's own; and whitening of the whole PDU prefix with seed {@code 0x25}, channel
 * 37's. Every buffer is allocated once, so {@link #encode} allocates nothing.
 *
 * @since 0.3.0
 */
final class MouldKingFrame {
    /** The frame bytes a manufacturer-data payload carries: 24, the last ones padding the module never reads. */
    static final int PAYLOAD_BYTES = 24;

    private static final int[] PREAMBLE = {0x71, 0x0F, 0x55};
    private static final int[] ADDRESS = {0xC1, 0xC2, 0xC3, 0xC4, 0xC5};
    /** Where the frame starts in the advertising PDU, so where channel 37's whitening reaches it. */
    private static final int PDU_OFFSET = 15;
    private static final int RECEIVER_WHITENING = 0x3F;
    private static final int CHANNEL_37_WHITENING = 0x25;
    private static final int CRC_POLYNOMIAL = 0x1021;
    private static final int MAX_TELEGRAM_BYTES = 10;

    private final int[] buffer = new int[PDU_OFFSET + PREAMBLE.length + ADDRESS.length + MAX_TELEGRAM_BYTES + 2];
    private final int[] lfsr = new int[7];

    /**
     * Encodes {@code telegram[0..length)} into {@link #PAYLOAD_BYTES} bytes at {@code out[offset..]}. Only Mould King
     * telegrams come here, 8 or 10 bytes; a longer one is cut to the 10 a command telegram has.
     */
    void encode(byte[] telegram, int fullLength, byte[] out, int offset) {
        int length = Math.min(fullLength, MAX_TELEGRAM_BYTES);
        int frameStart = PDU_OFFSET;
        int addressStart = frameStart + PREAMBLE.length;
        int telegramStart = addressStart + ADDRESS.length;
        int end = telegramStart + length + 2;
        for (int i = 0; i < end; i++) {
            buffer[i] = 0;
        }
        for (int i = 0; i < PREAMBLE.length; i++) {
            buffer[frameStart + i] = reverseBits(PREAMBLE[i]);
        }
        for (int i = 0; i < ADDRESS.length; i++) {
            buffer[addressStart + i] = reverseBits(ADDRESS[ADDRESS.length - 1 - i]);
        }
        for (int i = 0; i < length; i++) {
            buffer[telegramStart + i] = telegram[i] & 0xFF;
        }
        int crc = crc(telegram, length);
        buffer[telegramStart + length] = crc & 0xFF;
        buffer[telegramStart + length + 1] = crc >> 8 & 0xFF;
        whiten(addressStart, end, RECEIVER_WHITENING);
        whiten(0, end, CHANNEL_37_WHITENING);
        for (int i = 0; i < PAYLOAD_BYTES; i++) {
            int index = frameStart + i;
            out[offset + i] = (byte) (index < end ? buffer[index] : i + 1);
        }
    }

    /** CRC-16 over the address, last byte first, and the telegram with each byte's bits reversed. */
    private static int crc(byte[] telegram, int length) {
        int crc = 0xFFFF;
        for (int i = ADDRESS.length - 1; i >= 0; i--) {
            crc = crcStep(crc, ADDRESS[i]);
        }
        for (int i = 0; i < length; i++) {
            crc = crcStep(crc, reverseBits(telegram[i] & 0xFF));
        }
        return reverseBits16(crc) ^ 0xFFFF;
    }

    private static int crcStep(int crc, int value) {
        int next = crc ^ value << 8;
        for (int bit = 0; bit < 8; bit++) {
            next = (next & 0x8000) != 0 ? (next << 1 ^ CRC_POLYNOMIAL) & 0xFFFF : next << 1 & 0xFFFF;
        }
        return next;
    }

    /** XORs {@code buffer[from..to)} with the 7-bit whitening sequence started from {@code seed}, least bit first. */
    private void whiten(int from, int to, int seed) {
        lfsr[0] = 1;
        for (int i = 1; i <= 6; i++) {
            lfsr[i] = seed >> 6 - i & 1;
        }
        for (int index = from; index < to; index++) {
            int value = buffer[index];
            int whitened = 0;
            for (int bit = 0; bit < 8; bit++) {
                int tap3 = lfsr[3];
                int tap6 = lfsr[6];
                lfsr[3] = lfsr[2];
                lfsr[2] = lfsr[1];
                lfsr[1] = lfsr[0];
                lfsr[0] = lfsr[6];
                lfsr[6] = lfsr[5];
                lfsr[5] = lfsr[4];
                lfsr[4] = tap3 ^ tap6;
                whitened |= (value >> bit & 1 ^ lfsr[0]) << bit;
            }
            buffer[index] = whitened;
        }
    }

    private static int reverseBits(int value) {
        int reversed = 0;
        for (int bit = 0; bit < 8; bit++) {
            reversed |= (value >> bit & 1) << 7 - bit;
        }
        return reversed;
    }

    private static int reverseBits16(int value) {
        int reversed = 0;
        for (int bit = 0; bit < 16; bit++) {
            reversed |= (value >> bit & 1) << 15 - bit;
        }
        return reversed;
    }
}
