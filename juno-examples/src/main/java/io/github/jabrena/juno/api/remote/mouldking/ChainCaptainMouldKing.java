package io.github.jabrena.juno.api.remote.mouldking;

import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.button.Button;
import io.github.jabrena.juno.hardware.display.Display;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.remote.mouldking.MKChannel;
import io.github.jabrena.juno.remote.mouldking.MKMotor;
import io.github.jabrena.juno.remote.mouldking.MKPort;
import io.github.jabrena.juno.remote.mouldking.RemoteMouldKing40;
import io.github.jabrena.juno.util.Delay;

/**
 * Drives the four outputs of the first Mould King 4.0 module from the Chain Captain's buttons.
 *
 * @since 0.3.0
 */
@Board(M5StackChainCaptainBoard.class)
public final class ChainCaptainMouldKing {
    /** Kept fixed so that a module already obeying this Captain still does after the Captain restarts. */
    private static final int APP_ID = 0x4A55;
    private static final int CONNECT_MILLIS = 2000;
    private static final int BUTTON_PREVIOUS = 0;
    private static final int BUTTON_OK = 1;
    private static final int BUTTON_NEXT = 2;
    private static final int ROW_Y = 44;
    private static final int ROW_HEIGHT = 40;
    private static final int BAR_CENTER = 150;
    private static final int BAR_HALF = 80;
    private static final int BAR_HEIGHT = 20;
    private static final int FOOTER_Y = 230;
    private static final int GRAY = 0x8410;
    private static final char[] PORT_NAMES = {'A', 'B', 'C', 'D'};
    private static final MKPort[] PORTS = {MKPort.A, MKPort.B, MKPort.C, MKPort.D};

    private ChainCaptainMouldKing() {
    }

    /** Connects to channel 1, then selects an output and adjusts its speed with the buttons. */
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(1000);

        Display display = MCU.getDisplay();
        Button[] buttons = MCU.getButtons();
        RemoteMouldKing40 remote = new RemoteMouldKing40(MCU.getBluetoothLe(), APP_ID);
        MKMotor[] motors = motors(remote);

        connect(display, remote);
        int selected = 0;
        showControls(display, motors, selected);
        while (true) {
            boolean previous = buttons[BUTTON_PREVIOUS].wasPressed();
            boolean decrease = buttons[BUTTON_OK].wasPressed();
            boolean increase = buttons[BUTTON_NEXT].wasPressed();
            if (previous) {
                selected = (selected + PORTS.length - 1) % PORTS.length;
                showControls(display, motors, selected);
            } else if (decrease) {
                setSpeed(motors[selected], motors[selected].getSpeed() - 1);
                showControls(display, motors, selected);
            } else if (increase) {
                setSpeed(motors[selected], motors[selected].getSpeed() + 1);
                showControls(display, motors, selected);
            }
            Delay.millis(10);
        }
    }

    private static MKMotor[] motors(RemoteMouldKing40 remote) {
        return new MKMotor[] {
            new MKMotor(remote, MKChannel.CHANNEL_1, MKPort.A),
            new MKMotor(remote, MKChannel.CHANNEL_1, MKPort.B),
            new MKMotor(remote, MKChannel.CHANNEL_1, MKPort.C),
            new MKMotor(remote, MKChannel.CHANNEL_1, MKPort.D)
        };
    }

    private static void connect(Display display, RemoteMouldKing40 remote) {
        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setCursor(0, 100);
        display.setTextColor(Display.YELLOW, Display.BLACK);
        display.print("Connecting Dev 1");
        boolean advertising = remote.connect();
        Serial.print("connect telegram ");
        Serial.println(advertising ? "on air" : "failed: the radio did not start");
        Delay.millis(CONNECT_MILLIS);
        remote.stop(MKChannel.CHANNEL_1);
    }

    private static void setSpeed(MKMotor motor, int speed) {
        motor.setSpeed(speed);
        Serial.print("port speed ");
        Serial.println(motor.getSpeed());
    }

    private static void showControls(Display display, MKMotor[] motors, int selected) {
        display.fillScreen(Display.BLACK);
        display.setTextSize(2);
        display.setCursor(0, 4);
        display.setTextColor(Display.CYAN, Display.BLACK);
        display.print("Mould King  Dev 1");
        for (int port = 0; port < motors.length; port++) {
            showRow(display, motors[port], port, selected);
        }
        footer(display, "PREV motor  OK slower  NEXT faster");
    }

    private static void showRow(Display display, MKMotor motor, int port, int selected) {
        int y = ROW_Y + port * ROW_HEIGHT;
        int speed = motor.getSpeed();
        boolean isSelected = port == selected;
        display.setTextSize(3);
        display.setCursor(0, y);
        display.setTextColor(isSelected ? Display.YELLOW : GRAY, Display.BLACK);
        display.print(isSelected ? '>' : ' ');
        display.print(PORT_NAMES[port]);
        display.setTextSize(2);
        display.setCursor(44, y + 4);
        display.setTextColor(Display.WHITE, Display.BLACK);
        display.print(speed > 0 ? '+' : speed < 0 ? '-' : ' ');
        display.print((char) ('0' + Math.abs(speed)));

        int barY = y + 2;
        display.fillRect(BAR_CENTER - BAR_HALF, barY, BAR_HALF * 2, BAR_HEIGHT, Display.BLACK);
        display.drawRect(BAR_CENTER - BAR_HALF, barY, BAR_HALF * 2, BAR_HEIGHT, GRAY);
        int length = BAR_HALF * Math.abs(speed) / RemoteMouldKing40.MAX_SPEED;
        int color = speed > 0 ? Display.GREEN : Display.RED;
        if (speed > 0) {
            display.fillRect(BAR_CENTER, barY + 1, length, BAR_HEIGHT - 2, color);
        } else if (speed < 0) {
            display.fillRect(BAR_CENTER - length, barY + 1, length, BAR_HEIGHT - 2, color);
        }
        display.fillRect(BAR_CENTER - 1, barY, 2, BAR_HEIGHT, Display.WHITE);
    }

    private static void footer(Display display, String hint) {
        display.setTextSize(1);
        display.setCursor(0, FOOTER_Y);
        display.setTextColor(GRAY, Display.BLACK);
        display.print(hint);
        display.setTextSize(2);
    }
}
