package io.github.jabrena.juno.hardware.internal;

import io.github.jabrena.juno.hardware.device.camera.Camera;
import io.github.jabrena.juno.hardware.device.camera.FrameSize;

/**
 * The AI Thinker ESP32-CAM's camera: {@link #begin()} and the native capture are intrinsics the compiler lowers to the
 * core's {@code esp_camera} driver, so they have no Java body and cannot run, or be mocked, on a desktop JVM. Mock
 * {@link Camera} instead. The board has one camera, so every instance drives the same sensor.
 *
 * @since 0.1.0
 */
public final class NativeCamera implements Camera {
    private static final NativeCamera INSTANCE = new NativeCamera();

    private NativeCamera() {
    }

    /** The board's camera, the same object on every call. */
    public static Camera camera() {
        return INSTANCE;
    }

    @Override
    public native boolean begin();

    @Override
    public int capture(byte[] jpeg) {
        return capture(jpeg, jpeg.length);
    }

    @Override
    @SuppressWarnings("EnumOrdinal") // The native camera ABI uses the declared FrameSize order.
    public boolean setFrameSize(FrameSize frameSize) {
        return setFrameSize(frameSize.ordinal());
    }

    /** The native capture into {@code capacity} bytes of {@code jpeg}; see {@link Camera#capture(byte[])}. */
    native int capture(byte[] jpeg, int capacity);

    /** The native switch to the {@link FrameSize} with this ordinal; see {@link Camera#setFrameSize(FrameSize)}. */
    native boolean setFrameSize(int frameSize);
}
