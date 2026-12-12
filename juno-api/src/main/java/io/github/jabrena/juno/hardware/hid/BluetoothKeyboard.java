package io.github.jabrena.juno.hardware.hid;

/**
 * The board acting as a Bluetooth LE HID keyboard (HID over GATT): a computer, tablet or phone pairs with it as it would
 * with any wireless keyboard, and the board then presses and releases keys on it. Get it from
 * {@link io.github.jabrena.juno.hardware.MCU#getBluetoothKeyboard()} once, at startup; a unit test passes
 * {@code mock(BluetoothKeyboard.class)} instead.
 *
 * <p>It exists on the ESP32 boards, whose core's BLE library provides the HID service: the Nano ESP32, the AI Thinker
 * ESP32-CAM, the M5Stack Cardputer and the LILYGO T-Display-S3; the compiler rejects it on every other board.
 *
 * <p>A key is either a printable ASCII character ({@code 'a'}, {@code 'A'}, {@code '7'}, {@code ' '}), typed with the
 * US layout and Shift added when the character needs it, or one of the constants declared here, whose values follow
 * the Arduino {@code Keyboard} library's: a modifier ({@link #LEFT_CTRL}...{@link #RIGHT_GUI}) or a non-printing key
 * ({@link #LEFT_ARROW}, {@link #PAGE_DOWN}, {@link #F5}...). Up to six keys besides the modifiers are held at once;
 * pressing a seventh is ignored. The calls allocate nothing, and those made while no host is connected are dropped.
 */
public interface BluetoothKeyboard {
    int LEFT_CTRL = 0x80;
    int LEFT_SHIFT = 0x81;
    int LEFT_ALT = 0x82;
    /** The left Command key on a Mac, the Windows key on a PC. */
    int LEFT_GUI = 0x83;
    int RIGHT_CTRL = 0x84;
    int RIGHT_SHIFT = 0x85;
    int RIGHT_ALT = 0x86;
    int RIGHT_GUI = 0x87;

    int RETURN = 0xB0;
    int ESC = 0xB1;
    int BACKSPACE = 0xB2;
    int TAB = 0xB3;
    int CAPS_LOCK = 0xC1;
    int F1 = 0xC2;
    int F2 = 0xC3;
    int F3 = 0xC4;
    int F4 = 0xC5;
    int F5 = 0xC6;
    int F6 = 0xC7;
    int F7 = 0xC8;
    int F8 = 0xC9;
    int F9 = 0xCA;
    int F10 = 0xCB;
    int F11 = 0xCC;
    int F12 = 0xCD;
    int INSERT = 0xD1;
    int HOME = 0xD2;
    int PAGE_UP = 0xD3;
    int DELETE = 0xD4;
    int END = 0xD5;
    int PAGE_DOWN = 0xD6;
    int RIGHT_ARROW = 0xD7;
    int LEFT_ARROW = 0xD8;
    int DOWN_ARROW = 0xD9;
    int UP_ARROW = 0xDA;

    /**
     * Starts the BLE HID service and advertises the board as a keyboard named {@code name}, the name the host lists when
     * pairing. Later calls do nothing. After a host disconnects, the board advertises again.
     */
    void begin(String name);

    /** Whether a host is connected, so key presses reach it. */
    boolean isConnected();

    /** Holds {@code key} down until {@link #release} or {@link #releaseAll}. */
    void press(int key);

    /** Lets go of {@code key}. */
    void release(int key);

    /** Lets go of every key, modifiers included. */
    void releaseAll();

    /** Presses and releases {@code key}: one keystroke. */
    void write(int key);

    /**
     * Disconnects the host and forgets every host the board has bonded with, then advertises again, so the next host
     * pairs from scratch. The host keeps its own record of the pairing: remove the board there too before pairing it
     * again. Does nothing before {@link #begin}.
     */
    void unpair();
}
