package io.github.jabrena.juno.hardware.net.email;

/**
 * A minimal SMTP client recognized as a compiler intrinsic by Juno. {@link #send} uses STARTTLS
 * and is available on UNO R4 WiFi and ESP32 boards; {@link #sendTls} uses implicit TLS and is portable across UNO
 * R4 WiFi, ESP32 boards, Raspberry Pi Pico 2 W and Portenta H7. Both require an active
 * {@link io.github.jabrena.juno.hardware.net.Wifi#begin} connection.
 *
 * <p>{@code host}, {@code username}, {@code password}, {@code from}, {@code to}, {@code subject},
 * and {@code body} accept literals or runtime strings read from a board-side {@code SecretStore}.
 * Authentication is {@code AUTH LOGIN} (base64 username/password), the
 * baseline every mainstream SMTP submission server accepts.
 *
 * @since 0.1.0
 */
public final class Smtp {
    private Smtp() {
    }

    /**
     * Sends a plain-text message to one recipient over {@code STARTTLS}. Returns {@code 0} on
     * success, or a negative code identifying the failing step: connect ({@code -1}), greeting
     * ({@code -2}), {@code EHLO} ({@code -3}), {@code AUTH LOGIN} ({@code -4}), authentication
     * ({@code -5}), {@code MAIL FROM} ({@code -6}), {@code RCPT TO} ({@code -7}), {@code DATA}
     * ({@code -8}), the message body ({@code -9}), a base64-encoding overflow ({@code -10}),
     * {@code STARTTLS} itself ({@code -11}), or the TLS upgrade ({@code -12}).
     */
    public static native int send(String host, int port, String username, String password,
            String from, String to, String subject, String body);

    /**
     * Sends a plain-text message over implicit TLS, normally on port {@code 465}. Returns the same
     * status codes as {@link #send}, except the STARTTLS-specific {@code -11}/{@code -12} codes do
     * not apply.
     */
    public static native int sendTls(String host, int port, String username, String password,
            String from, String to, String subject, String body);
}
