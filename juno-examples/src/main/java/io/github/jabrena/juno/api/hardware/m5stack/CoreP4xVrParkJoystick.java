package io.github.jabrena.juno.api.hardware.m5stack;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.joystick.VrParkJoystick;
import io.github.jabrena.juno.hardware.device.joystick.VrParkJoystick.Orientation;
import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.touch.TouchScreen;
import io.github.jabrena.juno.util.Delay;

/**
 * Shows a VR-PARK Bluetooth LE joystick on the CoreP4X's display, through its Stamp-AddOn C6: a white square follows
 * the stick, and the buttons A, B, C and D light up where they are on the joystick, with the last two digits of the
 * count of their presses. Touch the screen to say how the joystick is held, sideways or upright: the stick's
 * directions and the buttons' places turn with it. The joystick sends the same bytes for its front left button (L) as
 * for A, and for its front right one (R) as for B, so the example cannot know which was pressed and lights up both. Its
 * @ button only changes the joystick's mode: hold @ and press D when the square does not follow the stick. Disconnect
 * the joystick from the phone first, switch it off and on, and touch Connect: the board leaves the joystick alone until
 * then, so several boards can take turns with it. Disconnect, at the top right, hands the joystick over to the next
 * one. Every movement and press is also reported on USB serial.
 *
 * @since 0.3.0
 */
@Board(M5StackCoreP4xBoard.class)
public final class CoreP4xVrParkJoystick {
    private static final int CONNECT_MILLIS = 15_000;
    private static final int NOT_FOUND_MILLIS = 1500;
    private static final int LIGHT_MILLIS = 250;

    private static final int PAD_X = 20;
    private static final int PAD_Y = 150;
    private static final int PAD_SIZE = 200;
    private static final int STICK_SIZE = 50;
    private static final int STICK_TRAVEL = 70;
    private static final int GRAY = 0x4208;

    private static final int BUTTON_SIZE = 70;
    /** The four places around the middle of the joystick's buttons: above, below, left and right. */
    private static final int[] PLACE_X = {325, 325, 245, 405};
    private static final int[] PLACE_Y = {135, 295, 215, 215};
    /** The place of A, B, C and D when the joystick is held sideways, and when it is held upright. */
    private static final int[] SIDEWAYS = {3, 2, 0, 1};
    private static final int[] UPRIGHT = {0, 1, 2, 3};
    private static final int[] BUTTON_COLOR = {Display.GREEN, Display.RED, Display.CYAN, Display.YELLOW};

    private static final int FRONT_Y = 395;
    private static final int FRONT_WIDTH = 135;
    private static final int FRONT_HEIGHT = 60;
    private static final int FRONT_LEFT_X = 20;
    private static final int FRONT_RIGHT_X = 170;

    private static final int CONNECT_X = 90;
    private static final int CONNECT_Y = 190;
    private static final int CONNECT_WIDTH = 300;
    private static final int CONNECT_HEIGHT = 110;

    private static final int DISCONNECT_X = 345;
    private static final int DISCONNECT_Y = 40;
    private static final int DISCONNECT_WIDTH = 130;
    private static final int DISCONNECT_HEIGHT = 60;

    private static final int[] PRESSES = new int[BUTTON_COLOR.length];

    private static boolean upright;

    private CoreP4xVrParkJoystick() {
    }

    /** Waits for a touch on Connect, then shows the joystick until it disconnects, and starts over. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);
        Display display = MCU.getDisplay();
        TouchScreen touch = MCU.getTouchScreen();
        StampAddOnC6 addOn = new StampAddOnC6();
        VrParkJoystick joystick = new VrParkJoystick(addOn.getBluetoothHidHost());
        while (true) {
            if (!addOn.begin()) {
                status(display, "No Stamp-AddOn C6", Display.RED);
                Delay.millis(2000);
                continue;
            }
            status(display, "Switch joystick on", Display.YELLOW);
            waitForConnect(display, touch);
            status(display, "Searching...", Display.CYAN);
            if (joystick.connect(CONNECT_MILLIS)) {
                Serial.println("Connected");
                follow(display, touch, joystick);
                Serial.println("Disconnected");
            } else {
                status(display, "Joystick not found", Display.RED);
                Delay.millis(NOT_FOUND_MILLIS);
            }
        }
    }

    /** Draws the Connect button and returns once it is touched. */
    private static void waitForConnect(Display display, TouchScreen touch) {
        display.fillRect(CONNECT_X, CONNECT_Y, CONNECT_WIDTH, CONNECT_HEIGHT, Display.BLUE);
        display.setTextSize(5);
        display.setTextColor(Display.WHITE, Display.BLUE);
        display.setCursor(CONNECT_X + 45, CONNECT_Y + 35);
        display.print("Connect");
        while (true) {
            if (touch.readTouch() && touch.touchX() >= CONNECT_X && touch.touchX() < CONNECT_X + CONNECT_WIDTH
                    && touch.touchY() >= CONNECT_Y && touch.touchY() < CONNECT_Y + CONNECT_HEIGHT) {
                return;
            }
            Delay.millis(10);
        }
    }

    private static void follow(Display display, TouchScreen touch, VrParkJoystick joystick) {
        for (int button = 0; button < PRESSES.length; button++) {
            PRESSES[button] = 0;
        }
        hold(display, joystick);
        int shownX = 0;
        int shownY = 0;
        boolean touched = true;
        int lit = VrParkJoystick.NONE;
        int litFor = 0;
        while (joystick.isConnected()) {
            while (joystick.poll()) {
                int pressed = joystick.pressed();
                if (pressed != VrParkJoystick.NONE) {
                    if (lit != VrParkJoystick.NONE && lit != pressed) {
                        button(display, lit, false);
                    }
                    PRESSES[pressed]++;
                    button(display, pressed, true);
                    Serial.print("button ");
                    Serial.println((char) ('A' + pressed));
                    lit = pressed;
                    litFor = 0;
                }
                int x = direction(joystick.x());
                int y = direction(joystick.y());
                if (x != shownX || y != shownY) {
                    stick(display, shownX, shownY, GRAY);
                    stick(display, x, y, Display.WHITE);
                    shownX = x;
                    shownY = y;
                    Serial.print("stick ");
                    Serial.print(x);
                    Serial.print(' ');
                    Serial.println(y);
                }
            }
            Delay.millis(10);
            litFor += 10;
            if (lit != VrParkJoystick.NONE && litFor >= LIGHT_MILLIS) {
                button(display, lit, false);
                lit = VrParkJoystick.NONE;
            }
            boolean touching = touch.readTouch();
            if (touching && !touched) {
                if (touch.touchX() >= DISCONNECT_X && touch.touchY() < DISCONNECT_Y + DISCONNECT_HEIGHT) {
                    joystick.disconnect();
                    return;
                }
                upright = !upright;
                hold(display, joystick);
                shownX = 0;
                shownY = 0;
                lit = VrParkJoystick.NONE;
            }
            touched = touching;
        }
    }

    /** Draws everything for the way the joystick is held, and tells the joystick's driver. */
    private static void hold(Display display, VrParkJoystick joystick) {
        joystick.setOrientation(upright ? Orientation.VERTICAL : Orientation.HORIZONTAL);
        status(display, upright ? "Held upright" : "Held sideways", Display.GREEN);
        display.setTextSize(2);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.setCursor(20, 95);
        display.print("Touch to turn");
        display.setCursor(20, 118);
        display.print("Stuck? Hold @, press D");
        display.fillRect(PAD_X, PAD_Y, PAD_SIZE, PAD_SIZE, GRAY);
        stick(display, 0, 0, Display.WHITE);
        display.fillRect(DISCONNECT_X, DISCONNECT_Y, DISCONNECT_WIDTH, DISCONNECT_HEIGHT, Display.RED);
        display.setTextSize(2);
        display.setTextColor(Display.WHITE, Display.RED);
        display.setCursor(DISCONNECT_X + 5, DISCONNECT_Y + 22);
        display.print("Disconnect");
        for (int button = 0; button < PRESSES.length; button++) {
            button(display, button, false);
        }
    }

    private static int direction(int movement) {
        if (movement == 0) {
            return 0;
        }
        return movement < 0 ? -1 : 1;
    }

    private static void status(Display display, String text, int color) {
        display.fillScreen(Display.BLACK);
        display.setTextSize(4);
        display.setTextColor(color, Display.BLACK);
        display.setCursor(20, 50);
        display.print(text);
        Serial.println(text);
    }

    private static void stick(Display display, int x, int y, int color) {
        int middle = (PAD_SIZE - STICK_SIZE) / 2;
        display.fillRect(PAD_X + middle + x * STICK_TRAVEL, PAD_Y + middle + y * STICK_TRAVEL, STICK_SIZE, STICK_SIZE,
                color);
    }

    private static void button(Display display, int button, boolean lit) {
        int background = lit ? BUTTON_COLOR[button] : GRAY;
        int foreground = lit ? Display.BLACK : Display.WHITE;
        int place = upright ? UPRIGHT[button] : SIDEWAYS[button];
        int x = PLACE_X[place];
        int y = PLACE_Y[place];
        display.fillRect(x, y, BUTTON_SIZE, BUTTON_SIZE, background);
        display.setTextColor(foreground, background);
        display.setTextSize(4);
        display.setCursor(x + 24, y + 8);
        display.print((char) ('A' + button));
        display.setTextSize(2);
        display.setCursor(x + 24, y + 48);
        int presses = PRESSES[button] % 100;
        display.print((char) ('0' + presses / 10));
        display.print((char) ('0' + presses % 10));
        if (button == VrParkJoystick.A) {
            label(display, FRONT_LEFT_X, "L = A", foreground, background);
        } else if (button == VrParkJoystick.B) {
            label(display, FRONT_RIGHT_X, "R = B", foreground, background);
        }
    }

    private static void label(Display display, int x, String text, int foreground, int background) {
        display.fillRect(x, FRONT_Y, FRONT_WIDTH, FRONT_HEIGHT, background);
        display.setTextColor(foreground, background);
        display.setTextSize(3);
        display.setCursor(x + 5, FRONT_Y + 18);
        display.print(text);
    }
}
