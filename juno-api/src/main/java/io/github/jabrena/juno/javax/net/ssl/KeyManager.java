package io.github.jabrena.juno.javax.net.ssl;

/**
 * The board-side {@code javax.net.ssl.KeyManager}, only as the type of {@link SSLContext#init}'s first parameter:
 * client certificates are not supported, so a program passes {@code null}.
 *
 * @since 0.1.0
 */
public interface KeyManager {
}
