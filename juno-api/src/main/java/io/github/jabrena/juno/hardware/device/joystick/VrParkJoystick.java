package io.github.jabrena.juno.hardware.device.joystick;

import io.github.jabrena.juno.hardware.hid.BluetoothHidHost;

/**
 * The VR-PARK, a small Bluetooth LE remote with a thumbstick and the buttons A, B, C and D, sold for phone VR headsets.
 * It pairs as a mouse with volume keys: the stick moves the pointer, A and B are mouse buttons, C and D are volume up
 * and down. This driver turns those reports back into a stick and four buttons.
 *
 * <p>The two extra buttons on the front edge, L (left) and R (right), are separate buttons on the remote but not for a
 * program. As a mouse, the remote uses L as a second A and R as a second B, and sends the same bytes for both:
 *
 * <pre>
 * A or L   02 01 00 00 00   reported as {@link #A}
 * B or R   02 08 00 00 00   reported as {@link #B}
 * </pre>
 *
 * <p>The {@code @} button never reaches the program: the remote sends nothing for it, and uses it to change its own
 * mode. This driver reads the mouse mode, so hold {@code @} and press D when the stick does not answer. The other modes
 * are not decoded: {@code @} and A turns the stick into swipes for a phone, which {@link #poll()} skips, {@code @} and
 * B into music keys, and {@code @} and C into a gamepad.
 *
 * <pre>{@code
 * VrParkJoystick joystick = new VrParkJoystick(new StampAddOnC6().getBluetoothHidHost());
 * if (joystick.connect(15_000)) {
 *     while (joystick.isConnected()) {
 *         if (joystick.poll() && joystick.pressed() == VrParkJoystick.A) {
 *             Serial.println("A");
 *         }
 *     }
 * }
 * }</pre>
 *
 * <p>Hold the remote sideways with the stick on the right, or upright with the stick on top: {@link #setOrientation}
 * tells the driver which, so that {@link #x()} and {@link #y()} follow the hand. The remote sends a press as a pulse of
 * about 20 ms, so a program sees presses and not how long a button is held.
 *
 * @since 0.3.0
 */
public final class VrParkJoystick {
    /** How the remote is held. */
    public enum Orientation {
        /** Sideways, with the stick on the right: C is above, B left, A right and D below. */
        HORIZONTAL,
        /** Upright, with the stick on top: A is above, C left, D right and B below. */
        VERTICAL
    }

    /** The name the remote advertises. */
    public static final String NAME = "VR-PARK";

    /** No button. */
    public static final int NONE = -1;
    /** The A button, or L on the front edge: the remote sends the same for both. */
    public static final int A = 0;
    /** The B button, or R on the front edge: the remote sends the same for both. */
    public static final int B = 1;
    /** The C button. */
    public static final int C = 2;
    /** The D button. */
    public static final int D = 3;

    private static final int MOUSE_REPORT = 2;
    private static final int MOUSE_REPORT_LENGTH = 4;
    private static final int MOUSE_LEFT = 0x01;
    private static final int MOUSE_BACK = 0x08;
    /** The stick moves the pointer by 17 at most; the swipe mode jumps by 85 and more. */
    private static final int MOUSE_MAX_MOVE = 64;
    private static final int CONSUMER_REPORT = 3;
    private static final int CONSUMER_REPORT_LENGTH = 3;
    private static final int VOLUME_UP = 0xE9;
    private static final int VOLUME_DOWN = 0xEA;

    private final BluetoothHidHost host;
    private final byte[] report = new byte[BluetoothHidHost.REPORT_CAPACITY];
    private Orientation orientation = Orientation.HORIZONTAL;
    private int mouseButtons;
    /** The pointer's movement as the remote sends it, which is the stick's with the remote held sideways. */
    private int x;
    private int y;
    private int pressed = NONE;

    /** The remote read through {@code host}. */
    public VrParkJoystick(BluetoothHidHost host) {
        this.host = host;
    }

    /**
     * Sets how the remote is held; {@link Orientation#HORIZONTAL} until this is called. It changes {@link #x()} and
     * {@link #y()} at once, also while the remote is connected. The buttons keep their names.
     */
    public void setOrientation(Orientation orientation) {
        this.orientation = orientation;
    }

    /**
     * Waits up to about {@code timeoutMillis} for the remote and pairs with it; see {@link BluetoothHidHost#connect}.
     *
     * @return whether the remote is connected
     */
    public boolean connect(int timeoutMillis) {
        mouseButtons = 0;
        x = 0;
        y = 0;
        pressed = NONE;
        return host.connect(NAME, timeoutMillis);
    }

    /** Whether the remote is still connected. It switches itself off when it is not used for a while. */
    public boolean isConnected() {
        return host.isConnected();
    }

    /** Disconnects from the remote, which stays on, so that another board or a phone can connect to it. */
    public void disconnect() {
        host.disconnect();
    }

    /**
     * Takes the remote's next report, if one is waiting, and updates {@link #x()}, {@link #y()} and {@link #pressed()}.
     * Call it often: every report waits its turn, and each call takes one.
     *
     * @return whether there was a report
     */
    public boolean poll() {
        pressed = NONE;
        int length = host.read(report, report.length);
        if (length == 0) {
            return false;
        }
        if (report[0] == MOUSE_REPORT && length >= MOUSE_REPORT_LENGTH) {
            if (Math.abs(report[2]) > MOUSE_MAX_MOVE || Math.abs(report[3]) > MOUSE_MAX_MOVE) {
                return true;
            }
            int buttons = report[1] & 0xFF;
            int added = buttons & ~mouseButtons;
            mouseButtons = buttons;
            if ((added & MOUSE_LEFT) != 0) {
                pressed = A;
            } else if ((added & MOUSE_BACK) != 0) {
                pressed = B;
            }
            x = report[2];
            y = report[3];
        } else if (report[0] == CONSUMER_REPORT && length >= CONSUMER_REPORT_LENGTH) {
            int usage = (report[1] & 0xFF) | (report[2] & 0xFF) << 8;
            if (usage == VOLUME_UP) {
                pressed = C;
            } else if (usage == VOLUME_DOWN) {
                pressed = D;
            }
        }
        return true;
    }

    /** The stick's horizontal position: negative to the left, positive to the right, 0 when it is let go. */
    public int x() {
        return orientation == Orientation.VERTICAL ? y : x;
    }

    /** The stick's vertical position: negative up, positive down, 0 when it is let go. */
    public int y() {
        return orientation == Orientation.VERTICAL ? -x : y;
    }

    /** The button the last {@link #poll()} found pressed, {@link #A} to {@link #D}, or {@link #NONE}. */
    public int pressed() {
        return pressed;
    }
}
