package io.github.jabrena.juno.hardware.serial;

/**
 * A hardware serial port, such as a carrier's or a Grove socket's UART: bytes in and out over the board's RX and TX
 * pins, apart from the USB console that {@link Serial} prints to. Get one from the carrier or HAT that owns the
 * socket, such as {@code PortentaHatCarrier.getUart()}; mock this interface in a unit test. Every operation allocates nothing.
 *
 * @since 0.3.0
 */
public interface Uart {
    /** Opens the port at {@code baud} bits per second, eight data bits, no parity and one stop bit. */
    void begin(int baud);

    /** The number of received bytes waiting to be read. */
    int available();

    /** The next received byte, 0 to 255, or -1 when none is waiting. */
    int read();

    /** Sends the low eight bits of {@code value}. */
    void write(int value);

    /** Sends the first {@code length} bytes of {@code data}; returns the number of bytes sent. */
    int write(byte[] data, int length);
}
