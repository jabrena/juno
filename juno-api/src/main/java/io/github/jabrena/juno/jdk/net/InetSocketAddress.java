package io.github.jabrena.juno.jdk.net;

/**
 * Board-side port-only form of {@code java.net.InetSocketAddress} used when binding a server listener.
 *
 * @since 0.1.0
 */
public final class InetSocketAddress {
    private final int port;

    /** A listener address on {@code port}, on the board's Wi-Fi interface. */
    public InetSocketAddress(int port) {
        this.port = port;
    }

    /** The port. */
    public int getPort() {
        return port;
    }
}
