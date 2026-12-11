package demo;

import io.github.jabrena.juno.hardware.device.joystick.JoystickShield;
import io.github.jabrena.juno.hardware.serial.Serial;

/** The JoyStick Shield V1.A: both axes and the seven buttons. */
public final class JoystickShieldApi {
    public static void main(String[] args) {
        JoystickShield joystick = new JoystickShield();

        Serial.println(joystick.readX());
        Serial.println(joystick.readY());
        Serial.println(joystick.getButtonA().isPressed());
        Serial.println(joystick.getButtonB().wasPressed());
        Serial.println(joystick.getButtonC().isPressed());
        Serial.println(joystick.getButtonD().isPressed());
        Serial.println(joystick.getButtonE().isPressed());
        Serial.println(joystick.getButtonF().isPressed());
        Serial.println(joystick.getJoystickButton().isPressed());
    }
}
