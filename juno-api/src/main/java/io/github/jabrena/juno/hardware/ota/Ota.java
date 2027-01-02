package io.github.jabrena.juno.hardware.ota;

/**
 * Over-the-air firmware updates: the running program writes a new application image into the board's inactive flash
 * slot, the board boots it on the next restart, and on the boards that can roll back the new image must
 * {@link #confirm()} itself or the bootloader returns to the previous one. Get it from {@link io.github.jabrena.juno.hardware.MCU#getOta()} once, at startup; a
 * unit test passes {@code mock(Ota.class)} instead.
 *
 * <p>It exists on the LILYGO T-Display-S3, the M5Stack Cardputer and the M5Stack Chain Captain, whose default
 * partition tables have two application slots and whose bootloaders can roll back, and on the Portenta H7, where the
 * image goes into {@code UPDATE.BIN} on the QSPI flash's second partition and the Arduino bootloader (version 22 or
 * later) copies it over the application on the next restart. The Portenta's bootloader keeps one application slot, so
 * there it never reports {@link #isPendingVerify()}, {@link #confirm()} does nothing, {@link #rollback()} returns at
 * once and {@link #runningSlot()} is -1. The compiler rejects it on every other board.
 *
 * <p>The program brings the image to the board itself, usually by streaming an HTTP or HTTPS body
 * ({@code BodyHandlers.ofInputStream()}) through a caller-owned buffer:
 *
 * <pre>{@code
 * int status = ota.begin(contentLength);
 * for (int read = body.read(buffer, 0, buffer.length); read > 0 && status == Ota.OK;
 *         read = body.read(buffer, 0, buffer.length)) {
 *     status = ota.write(buffer, read) == read ? Ota.OK : Ota.ERROR_WRITE;
 * }
 * status = status == Ota.OK ? ota.end(expectedSha256) : status;
 * if (status == Ota.OK) {
 *     ota.restart();
 * }
 * }</pre>
 *
 * <p>Every image a program using {@code Ota} boots after an update starts in the pending-verify state
 * ({@link #isPendingVerify()}): it must call {@link #confirm()} once it knows it works, for example after Wi-Fi
 * connects. If the board restarts first, for any reason, the bootloader boots the previous image again. An image
 * flashed over USB is never pending. The calls allocate nothing.
 *
 * @since 0.3.0
 */
public interface Ota {
    /** The call succeeded. */
    int OK = 0;
    /** The size is zero, negative, or larger than the inactive slot. */
    int ERROR_SIZE = -1;
    /** {@link #write} or {@link #end} without a successful {@link #begin}. */
    int ERROR_NOT_STARTED = -2;
    /** Writing the flash failed; the update was abandoned. */
    int ERROR_WRITE = -3;
    /** The image's SHA-256 does not match the expected one; the update was abandoned. */
    int ERROR_CHECKSUM = -4;
    /** The image is incomplete or the bootloader would not accept it; the update was abandoned. */
    int ERROR_IMAGE = -5;

    /**
     * Starts an update of {@code size} bytes into the inactive slot, abandoning any update still open.
     *
     * @param size the image's exact length in bytes
     * @return {@link #OK}, or {@link #ERROR_SIZE} when the image cannot fit
     */
    int begin(int size);

    /**
     * Appends the first {@code length} bytes of {@code buffer} to the image.
     *
     * @param buffer the caller-owned bytes
     * @param length how many of them to write
     * @return the bytes written, which is {@code length} on success, or a negative {@code ERROR_*} code
     */
    int write(byte[] buffer, int length);

    /**
     * Finishes the update: checks that every byte arrived and that their SHA-256 is {@code sha256}, then makes the new
     * image the one the board boots next. The running program keeps running until {@link #restart()}.
     *
     * @param sha256 the expected digest, 64 hexadecimal digits in either case
     * @return {@link #OK}, {@link #ERROR_NOT_STARTED}, {@link #ERROR_CHECKSUM} or {@link #ERROR_IMAGE}
     */
    int end(String sha256);

    /** Abandons the update in progress, if any; the inactive slot is left unbootable. */
    void abort();

    /**
     * Whether the running image was booted after an update and has not confirmed itself yet.
     *
     * @return true until {@link #confirm()} on an image installed over the air
     */
    boolean isPendingVerify();

    /** Marks the running image as working, so the bootloader keeps it; harmless when it is not pending. */
    void confirm();

    /**
     * Marks the running image as broken and restarts into the previous one. It returns only when there is no previous
     * image to go back to.
     */
    void rollback();

    /** Restarts the board, which boots the image {@link #end} selected. */
    void restart();

    /**
     * The application slot the running image was booted from.
     *
     * @return 0 or 1, or -1 when the board booted a factory image or keeps one application slot (Portenta H7)
     */
    int runningSlot();
}
