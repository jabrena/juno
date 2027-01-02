package io.github.jabrena.juno.api.hardware.device.joystick;

import io.github.jabrena.juno.annotations.ArduinoUnoQBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.joystick.VrParkJoystick;
import io.github.jabrena.juno.hardware.device.joystick.VrParkJoystick.Orientation;
import io.github.jabrena.juno.hardware.device.tft.TftTouchShield;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Shows a VR-PARK Bluetooth LE joystick on the UNO Q with the 2.8" TFT touch shield: a white square follows the stick,
 * and the buttons A, B, C and D light up where they are on the joystick, with the last two digits of the count of their
 * presses. Touch the screen to say how the joystick is held, sideways or upright: the stick's directions and the
 * buttons' places turn with it. The joystick sends the same bytes for its front left button (L) as for A, and for its
 * front right one (R) as for B, so the example lights up both. Its @ button only changes the joystick's mode: hold @
 * and press D when the square does not follow the stick. Disconnect the joystick from the phone first, switch it off
 * and on, and touch Connect: the board leaves the joystick alone until then, so several boards can take turns with it.
 * Disconnect, at the top right, hands the joystick over to the next one. Every movement and press is also reported on
 * USB serial.
 *
 * @since 0.3.0
 */
@Board(ArduinoUnoQBoard.class)
public final class VrParkJoystickTFT {
    private static final int CONNECT_MILLIS = 15_000;
    private static final int NOT_FOUND_MILLIS = 1500;
    private static final int LIGHT_MILLIS = 250;
    private static final int TOUCH_MILLIS = 100;
    private static final int REPORTS_PER_ROUND = 8;

    private static final int PAD_X = 10;
    private static final int PAD_Y = 52;
    private static final int PAD_SIZE = 130;
    private static final int STICK_SIZE = 34;
    private static final int STICK_TRAVEL = 44;
    private static final int GRAY = 0x4208;

    private static final int BUTTON_SIZE = 44;
    /** The four places around the middle of the joystick's buttons: above, below, left and right. */
    private static final int[] PLACE_X = {214, 214, 166, 262};
    private static final int[] PLACE_Y = {47, 143, 95, 95};
    /** The place of A, B, C and D when the joystick is held sideways, and when it is held upright. */
    private static final int[] SIDEWAYS = {3, 2, 0, 1};
    private static final int[] UPRIGHT = {0, 1, 2, 3};
    private static final int[] BUTTON_COLOR = {TftTouchShield.GREEN, TftTouchShield.RED, TftTouchShield.CYAN,
            TftTouchShield.YELLOW};

    private static final int FRONT_Y = 198;
    private static final int FRONT_WIDTH = 145;
    private static final int FRONT_HEIGHT = 34;
    private static final int FRONT_LEFT_X = 10;
    private static final int FRONT_RIGHT_X = 165;

    private static final int CONNECT_X = 60;
    private static final int CONNECT_Y = 90;
    private static final int CONNECT_WIDTH = 200;
    private static final int CONNECT_HEIGHT = 70;

    private static final int DISCONNECT_X = 190;
    private static final int DISCONNECT_Y = 2;
    private static final int DISCONNECT_WIDTH = 126;
    private static final int DISCONNECT_HEIGHT = 40;

    private static final int[] PRESSES = new int[BUTTON_COLOR.length];

    private static boolean upright;

    private VrParkJoystickTFT() {
    }

    /** Waits for a touch on Connect, then shows the joystick until it disconnects, and starts over. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        TftTouchShield tft = new TftTouchShield();
        tft.setRotation(TftTouchShield.LANDSCAPE);
        VrParkJoystick joystick = new VrParkJoystick(MCU.getBluetoothHidHost());
        while (true) {
            status(tft, "Switch joystick on", TftTouchShield.YELLOW);
            waitForConnect(tft);
            status(tft, "Searching...", TftTouchShield.CYAN);
            if (joystick.connect(CONNECT_MILLIS)) {
                Serial.println("Connected");
                follow(tft, joystick);
                Serial.println("Disconnected");
            } else {
                status(tft, "Joystick not found", TftTouchShield.RED);
                Delay.millis(NOT_FOUND_MILLIS);
            }
        }
    }

    /** Draws the Connect button and returns once it is touched. */
    private static void waitForConnect(TftTouchShield tft) {
        tft.fillRect(CONNECT_X, CONNECT_Y, CONNECT_WIDTH, CONNECT_HEIGHT, TftTouchShield.BLUE);
        tft.setTextSize(3);
        tft.setTextColor(TftTouchShield.WHITE, TftTouchShield.BLUE);
        tft.setCursor(CONNECT_X + 37, CONNECT_Y + 23);
        tft.print("Connect");
        while (true) {
            if (tft.readTouch() && tft.touchX() >= CONNECT_X && tft.touchX() < CONNECT_X + CONNECT_WIDTH
                    && tft.touchY() >= CONNECT_Y && tft.touchY() < CONNECT_Y + CONNECT_HEIGHT) {
                return;
            }
            Delay.millis(20);
        }
    }

    private static void status(TftTouchShield tft, String text, int color) {
        tft.fillScreen(TftTouchShield.BLACK);
        title(tft, text, color);
        Serial.println(text);
    }

    private static void follow(TftTouchShield tft, VrParkJoystick joystick) {
        for (int button = 0; button < PRESSES.length; button++) {
            PRESSES[button] = 0;
        }
        hold(tft, joystick);
        int shownX = 0;
        int shownY = 0;
        int lit = VrParkJoystick.NONE;
        int litAt = 0;
        int touchedAt = 0;
        boolean touched = true;
        while (joystick.isConnected()) {
            for (int report = 0; report < REPORTS_PER_ROUND && joystick.poll(); report++) {
                int pressed = joystick.pressed();
                if (pressed != VrParkJoystick.NONE) {
                    if (lit != VrParkJoystick.NONE && lit != pressed) {
                        button(tft, lit, false);
                    }
                    PRESSES[pressed]++;
                    button(tft, pressed, true);
                    Serial.print("button ");
                    Serial.println((char) ('A' + pressed));
                    lit = pressed;
                    litAt = now();
                }
                int x = direction(joystick.x());
                int y = direction(joystick.y());
                if (x != shownX || y != shownY) {
                    stick(tft, shownX, shownY, GRAY);
                    stick(tft, x, y, TftTouchShield.WHITE);
                    shownX = x;
                    shownY = y;
                    Serial.print("stick ");
                    Serial.print(x);
                    Serial.print(' ');
                    Serial.println(y);
                }
            }
            if (lit != VrParkJoystick.NONE && now() - litAt >= LIGHT_MILLIS) {
                button(tft, lit, false);
                lit = VrParkJoystick.NONE;
            }
            if (now() - touchedAt >= TOUCH_MILLIS) {
                touchedAt = now();
                boolean touching = tft.readTouch();
                if (touching && !touched) {
                    if (tft.touchX() >= DISCONNECT_X && tft.touchY() < DISCONNECT_Y + DISCONNECT_HEIGHT) {
                        joystick.disconnect();
                        return;
                    }
                    upright = !upright;
                    hold(tft, joystick);
                    shownX = 0;
                    shownY = 0;
                    lit = VrParkJoystick.NONE;
                }
                touched = touching;
            }
            Delay.millis(5);
        }
    }

    private static int now() {
        return (int) MCU.getClock().millis();
    }

    /** Draws everything for the way the joystick is held, and tells the joystick's driver. */
    private static void hold(TftTouchShield tft, VrParkJoystick joystick) {
        joystick.setOrientation(upright ? Orientation.VERTICAL : Orientation.HORIZONTAL);
        tft.fillScreen(TftTouchShield.BLACK);
        title(tft, upright ? "Held upright" : "Held sideways", TftTouchShield.GREEN);
        Serial.println(upright ? "held upright" : "held sideways");
        tft.setTextSize(1);
        tft.setTextColor(TftTouchShield.WHITE, TftTouchShield.BLACK);
        tft.setCursor(10, 32);
        tft.print("Touch to turn. Stuck? @ and D");
        tft.fillRect(PAD_X, PAD_Y, PAD_SIZE, PAD_SIZE, GRAY);
        stick(tft, 0, 0, TftTouchShield.WHITE);
        tft.fillRect(DISCONNECT_X, DISCONNECT_Y, DISCONNECT_WIDTH, DISCONNECT_HEIGHT, TftTouchShield.RED);
        tft.setTextSize(2);
        tft.setTextColor(TftTouchShield.WHITE, TftTouchShield.RED);
        tft.setCursor(DISCONNECT_X + 3, DISCONNECT_Y + 12);
        tft.print("Disconnect");
        for (int button = 0; button < PRESSES.length; button++) {
            button(tft, button, false);
        }
    }

    private static int direction(int movement) {
        if (movement == 0) {
            return 0;
        }
        return movement < 0 ? -1 : 1;
    }

    private static void title(TftTouchShield tft, String text, int color) {
        tft.setTextSize(2);
        tft.setTextColor(color, TftTouchShield.BLACK);
        tft.setCursor(10, 10);
        tft.print(text);
    }

    private static void stick(TftTouchShield tft, int x, int y, int color) {
        int middle = (PAD_SIZE - STICK_SIZE) / 2;
        tft.fillRect(PAD_X + middle + x * STICK_TRAVEL, PAD_Y + middle + y * STICK_TRAVEL, STICK_SIZE, STICK_SIZE,
                color);
    }

    private static void button(TftTouchShield tft, int button, boolean lit) {
        int background = lit ? BUTTON_COLOR[button] : GRAY;
        int foreground = lit ? TftTouchShield.BLACK : TftTouchShield.WHITE;
        int place = upright ? UPRIGHT[button] : SIDEWAYS[button];
        int x = PLACE_X[place];
        int y = PLACE_Y[place];
        tft.fillRect(x, y, BUTTON_SIZE, BUTTON_SIZE, background);
        tft.setTextColor(foreground, background);
        tft.setTextSize(3);
        tft.setCursor(x + 14, y + 5);
        tft.print((char) ('A' + button));
        tft.setTextSize(1);
        tft.setCursor(x + 16, y + 32);
        int presses = PRESSES[button] % 100;
        tft.print((char) ('0' + presses / 10));
        tft.print((char) ('0' + presses % 10));
        if (button == VrParkJoystick.A) {
            front(tft, FRONT_LEFT_X, "L = A", foreground, background);
        } else if (button == VrParkJoystick.B) {
            front(tft, FRONT_RIGHT_X, "R = B", foreground, background);
        }
    }

    private static void front(TftTouchShield tft, int x, String text, int foreground, int background) {
        tft.fillRect(x, FRONT_Y, FRONT_WIDTH, FRONT_HEIGHT, background);
        tft.setTextColor(foreground, background);
        tft.setTextSize(2);
        tft.setCursor(x + 42, FRONT_Y + 10);
        tft.print(text);
    }
}
