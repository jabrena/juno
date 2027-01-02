package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.device.usb.UsbHost;

/**
 * The Portenta H7's full-speed USB controller in host mode, wired to the Portenta Hat Carrier's USB-A socket: each
 * native method is an intrinsic the compiler lowers to Arduino's {@code Arduino_USBHostMbed5} library (install it with
 * {@code arduino-cli lib install Arduino_USBHostMbed5}). The library enumerates the device on its own thread and
 * selects its first configuration; {@link #attach()} hands the device's first interface and its bulk endpoints to
 * Juno. A bulk IN endpoint is read continuously into a 4 KiB runtime buffer, so {@link #bulkIn} never waits.
 *
 * <p>It has no Java body for the transfers and cannot run, or be mocked, on a desktop JVM: mock {@link UsbHost}.
 *
 * @since 0.3.0
 */
public final class NativeUsbHost implements UsbHost {
    /** The board's one full-speed host port. */
    public static final NativeUsbHost INSTANCE = new NativeUsbHost();

    private NativeUsbHost() {
    }

    @Override
    public native boolean begin();

    @Override
    public native boolean isDeviceConnected();

    @Override
    public native boolean attach();

    @Override
    public native boolean isAttached();

    @Override
    public native int vendorId();

    @Override
    public native int productId();

    @Override
    public native int configurationDescriptor(byte[] buffer, int length);

    /**
     * The library already selected the device's configuration while enumerating it, and selecting it again would
     * restart the device's data toggles behind the library's back, so this only reports whether a device is there.
     */
    @Override
    public int setConfiguration(int value) {
        return isAttached() ? 0 : ERROR_NOT_ATTACHED;
    }

    @Override
    public native int controlIn(int requestType, int request, int value, int index, byte[] buffer, int length);

    @Override
    public native int controlOut(int requestType, int request, int value, int index, byte[] data, int length);

    @Override
    public native int bulkIn(int endpoint, byte[] buffer, int offset, int maxPacketSize);

    @Override
    public native int bulkOut(int endpoint, byte[] data, int offset, int length, int maxPacketSize);
}
