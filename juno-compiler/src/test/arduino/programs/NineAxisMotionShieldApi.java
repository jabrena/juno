package demo;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.device.imu.NineAxisMotionShield;
import io.github.jabrena.juno.hardware.gpio.Gpio;
import io.github.jabrena.juno.hardware.i2c.I2c;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;

/** The BNO055 orientation sensor over I2C, on every board but the UNO R3, whose 2 KB of SRAM it exceeds. */
@Board({AiThinkerEsp32CamBoard.class, ArduinoNanoEsp32Board.class, ArduinoPortentaH7Board.class,
        ArduinoUnoR4WiFiBoard.class, LilygoTDisplayS3Board.class, M5StackCardputerBoard.class,
        M5StackChainCaptainBoard.class, RaspberryPico2WifiBoard.class})
public final class NineAxisMotionShieldApi {
    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);

        Gpio gpio = MCU.getGpio();
        I2c i2c = MCU.getI2c();
        NineAxisMotionShield imu = new NineAxisMotionShield(gpio, i2c);
        imu.reset();

        Serial.println(imu.getAngle());
        Serial.println(imu.getXAccel());
        Serial.println((int) imu.getAngularVelocity());
    }
}
