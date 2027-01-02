package io.github.jabrena.juno.hardware.device.usb;

/**
 * A USB host port that hosts one full- or low-speed device and offers the control, bulk IN and bulk OUT transfers a
 * device driver such as {@link Cp210xSerial} builds on. Two implementations exist: {@link UsbHostShield}, the
 * MAX3421E shield driven over SPI in plain Java, and the Portenta H7's own full-speed USB controller behind the
 * Portenta Hat Carrier's USB-A socket ({@code PortentaHatCarrier.getUsbHost()}).
 *
 * <pre>{@code
 * UsbHost usb = new UsbHostShield();      // or new PortentaHatCarrier().getUsbHost(); once, at startup
 * if (usb.begin() && usb.attach()) {
 *     // usb.vendorId(), usb.productId(), usb.controlIn(...), usb.bulkIn(...)
 * }
 * }</pre>
 *
 * <p>Transfers write into caller-owned buffers and return a byte count, or a negative {@code ERROR_*} code; they never
 * throw and never allocate.
 *
 * @since 0.3.0
 */
public interface UsbHost {
    /** The peripheral answered NAK more often than the transfer's limit allows. */
    int ERROR_NAK = -4;
    /** The peripheral answered STALL: it does not support the request or the endpoint is halted. */
    int ERROR_STALL = -5;
    /** The peripheral did not answer at all, three times in a row. */
    int ERROR_TIMEOUT = -14;
    /** The controller never reported the transfer as done: no device, or the link to the controller is broken. */
    int ERROR_NO_RESPONSE = -16;
    /** An IN transfer completed without data. */
    int ERROR_NO_DATA = -17;
    /** No device is attached and enumerated: call {@link #attach()} first. */
    int ERROR_NOT_ATTACHED = -18;

    /** Starts the host controller. Returns {@code false} when the controller does not answer. */
    boolean begin();

    /** Whether a device is plugged in, enumerated or not. */
    boolean isDeviceConnected();

    /**
     * Enumerates the connected device so its descriptors and transfers can be used. Returns {@code false} when no
     * device is connected or it does not answer.
     */
    boolean attach();

    /** Whether {@link #attach()} enumerated a device that is still there. */
    boolean isAttached();

    /** The attached device's USB vendor ID, from its device descriptor. */
    int vendorId();

    /** The attached device's USB product ID, from its device descriptor. */
    int productId();

    /**
     * Reads the device's configuration descriptor, with its interfaces and endpoints, into {@code buffer}: up to
     * {@code length} bytes. Returns the bytes read, or a negative {@code ERROR_*} code.
     */
    int configurationDescriptor(byte[] buffer, int length);

    /** Selects configuration {@code value}. Returns 0 or a negative {@code ERROR_*} code. */
    int setConfiguration(int value);

    /**
     * A control transfer that reads up to {@code length} bytes from the device into {@code buffer}. Returns the bytes
     * read, or a negative {@code ERROR_*} code.
     */
    int controlIn(int requestType, int request, int value, int index, byte[] buffer, int length);

    /**
     * A control transfer that sends the first {@code length} bytes of {@code data} to the device (none when
     * {@code length} is 0). Returns 0, or a negative {@code ERROR_*} code.
     */
    int controlOut(int requestType, int request, int value, int index, byte[] data, int length);

    /**
     * Reads at most one packet from bulk IN {@code endpoint} (its number, without the direction bit) into
     * {@code buffer[offset]}. Does not wait: returns 0 when the device has nothing to send, the bytes received, or a
     * negative {@code ERROR_*} code. {@code buffer} needs room for {@code maxPacketSize} bytes from {@code offset}.
     */
    int bulkIn(int endpoint, byte[] buffer, int offset, int maxPacketSize);

    /**
     * Sends {@code length} bytes from {@code data[offset]} to bulk OUT {@code endpoint}, in packets of up to
     * {@code maxPacketSize} bytes. Returns the bytes sent, or a negative {@code ERROR_*} code.
     */
    int bulkOut(int endpoint, byte[] data, int offset, int length, int maxPacketSize);
}
