package io.github.jabrena.juno.api.hardware.device.joystick;

import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.device.joystick.JoystickShield;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;

/**
 * Tests the JoyStick Shield V1.A over Serial: prints a line each time one of the buttons A, B, C, D, E, F or the
 * thumbstick (K) is pressed, and a line with the X/Y readings and the direction whenever the thumbstick moves out of
 * the centre or changes direction. Every second without activity it prints the resting X/Y readings.
 *
 * @since 0.3.0
 */
public final class JoystickShieldDemo {
    /** How far, in ADC steps, the stick must leave the middle of the range before it counts as moved. */
    private static final int DEAD_ZONE = 150;
    private static final int MIDDLE = 512;
    private static final int IDLE_REPORT_TICKS = 50;

    private JoystickShieldDemo() {}

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        JoystickShield joystick = new JoystickShield();
        Button buttonA = joystick.getButtonA();
        Button buttonB = joystick.getButtonB();
        Button buttonC = joystick.getButtonC();
        Button buttonD = joystick.getButtonD();
        Button buttonE = joystick.getButtonE();
        Button buttonF = joystick.getButtonF();
        Button buttonK = joystick.getJoystickButton();
        Serial.println("Joystick shield ready: move the stick or press A B C D E F");

        String lastDirection = "CENTER";
        int idleTicks = 0;
        while (true) {
            boolean active = false;
            if (buttonA.wasPressed()) {
                Serial.println("Button A pressed");
                active = true;
            }
            if (buttonB.wasPressed()) {
                Serial.println("Button B pressed");
                active = true;
            }
            if (buttonC.wasPressed()) {
                Serial.println("Button C pressed");
                active = true;
            }
            if (buttonD.wasPressed()) {
                Serial.println("Button D pressed");
                active = true;
            }
            if (buttonE.wasPressed()) {
                Serial.println("Button E pressed");
                active = true;
            }
            if (buttonF.wasPressed()) {
                Serial.println("Button F pressed");
                active = true;
            }
            if (buttonK.wasPressed()) {
                Serial.println("Joystick K pressed");
                active = true;
            }

            int x = joystick.readX();
            int y = joystick.readY();
            String direction = direction(x, y);
            if (!direction.equals(lastDirection)) {
                Serial.print("Stick ");
                Serial.print(direction);
                Serial.print(" x=");
                Serial.print(x);
                Serial.print(" y=");
                Serial.println(y);
                lastDirection = direction;
                active = true;
            }

            if (active) {
                idleTicks = 0;
            } else {
                idleTicks++;
                if (idleTicks >= IDLE_REPORT_TICKS) {
                    Serial.print("Idle x=");
                    Serial.print(x);
                    Serial.print(" y=");
                    Serial.println(y);
                    idleTicks = 0;
                }
            }
            Delay.millis(20);
        }
    }

    private static String direction(int x, int y) {
        int dx = x - MIDDLE;
        int dy = y - MIDDLE;
        boolean right = dx > DEAD_ZONE;
        boolean left = dx < -DEAD_ZONE;
        boolean up = dy > DEAD_ZONE;
        boolean down = dy < -DEAD_ZONE;
        if (up && right) {
            return "UP-RIGHT";
        }
        if (up && left) {
            return "UP-LEFT";
        }
        if (down && right) {
            return "DOWN-RIGHT";
        }
        if (down && left) {
            return "DOWN-LEFT";
        }
        if (up) {
            return "UP";
        }
        if (down) {
            return "DOWN";
        }
        if (right) {
            return "RIGHT";
        }
        if (left) {
            return "LEFT";
        }
        return "CENTER";
    }
}
