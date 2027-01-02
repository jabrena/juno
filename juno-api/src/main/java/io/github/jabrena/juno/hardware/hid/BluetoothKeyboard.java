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
 *
 * @since 0.3.0
 */
public interface BluetoothKeyboard {
    /** The left Control key. */
    int LEFT_CTRL = 0x80;
    /** The left Shift key. */
    int LEFT_SHIFT = 0x81;
    /** The left Alt key, Option on a Mac. */
    int LEFT_ALT = 0x82;
    /** The left Command key on a Mac, the Windows key on a PC. */
    int LEFT_GUI = 0x83;
    /** The right Control key. */
    int RIGHT_CTRL = 0x84;
    /** The right Shift key. */
    int RIGHT_SHIFT = 0x85;
    /** The right Alt key, Option or AltGr. */
    int RIGHT_ALT = 0x86;
    /** The right Command key on a Mac, the Windows key on a PC. */
    int RIGHT_GUI = 0x87;

    /** The Return (Enter) key. */
    int RETURN = 0xB0;
    /** The Escape key. */
    int ESC = 0xB1;
    /** The Backspace key, Delete on a Mac. */
    int BACKSPACE = 0xB2;
    /** The Tab key. */
    int TAB = 0xB3;
    /** The Caps Lock key. */
    int CAPS_LOCK = 0xC1;
    /** The F1 function key. */
    int F1 = 0xC2;
    /** The F2 function key. */
    int F2 = 0xC3;
    /** The F3 function key. */
    int F3 = 0xC4;
    /** The F4 function key. */
    int F4 = 0xC5;
    /** The F5 function key. */
    int F5 = 0xC6;
    /** The F6 function key. */
    int F6 = 0xC7;
    /** The F7 function key. */
    int F7 = 0xC8;
    /** The F8 function key. */
    int F8 = 0xC9;
    /** The F9 function key. */
    int F9 = 0xCA;
    /** The F10 function key. */
    int F10 = 0xCB;
    /** The F11 function key. */
    int F11 = 0xCC;
    /** The F12 function key. */
    int F12 = 0xCD;
    /** The Insert key. */
    int INSERT = 0xD1;
    /** The Home key. */
    int HOME = 0xD2;
    /** The Page Up key. */
    int PAGE_UP = 0xD3;
    /** The forward Delete key. */
    int DELETE = 0xD4;
    /** The End key. */
    int END = 0xD5;
    /** The Page Down key. */
    int PAGE_DOWN = 0xD6;
    /** The Right Arrow key. */
    int RIGHT_ARROW = 0xD7;
    /** The Left Arrow key. */
    int LEFT_ARROW = 0xD8;
    /** The Down Arrow key. */
    int DOWN_ARROW = 0xD9;
    /** The Up Arrow key. */
    int UP_ARROW = 0xDA;

    /**
     * Starts the BLE HID service and advertises the board as a keyboard named {@code name}, the name the host lists when
     * pairing. Later calls do nothing. After a host disconnects, the board advertises again.
     *
     * @param name the keyboard name the host shows
     */
    void begin(String name);

    /**
     * Whether a host is connected, so key presses reach it.
     *
     * @return {@code true} while a host is connected
     */
    boolean isConnected();

    /**
     * Holds {@code key} down until {@link #release} or {@link #releaseAll}.
     *
     * @param key a printable ASCII character or one of this interface's key constants
     */
    void press(int key);

    /**
     * Lets go of {@code key}.
     *
     * @param key a key {@link #press} held down
     */
    void release(int key);

    /** Lets go of every key, modifiers included. */
    void releaseAll();

    /**
     * Presses and releases {@code key}: one keystroke.
     *
     * @param key a printable ASCII character or one of this interface's key constants
     */
    void write(int key);

    /**
     * Disconnects the host and forgets every host the board has bonded with, then advertises again, so the next host
     * pairs from scratch. The host keeps its own record of the pairing: remove the board there too before pairing it
     * again. Does nothing before {@link #begin}.
     */
    void unpair();
}
