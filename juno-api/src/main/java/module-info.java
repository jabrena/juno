/**
 * The modular Java programming model used by Juno programs.
 *
 * @since 0.1.0
 */
module io.github.jabrena.juno.api {
    // WifiProvisioner serves its form with the JDK HttpServer; the board runs Juno's own.
    requires jdk.httpserver;
    requires static org.jspecify;
    requires static java.management;
    requires static jdk.management;

    exports io.github.jabrena.juno.ai;
    exports io.github.jabrena.juno.annotations;
    exports io.github.jabrena.juno.hardware;
    exports io.github.jabrena.juno.hardware.audio;
    exports io.github.jabrena.juno.hardware.device.camera;
    exports io.github.jabrena.juno.hardware.device.carrier;
    exports io.github.jabrena.juno.hardware.device.grove;
    exports io.github.jabrena.juno.hardware.device.grove.display;
    exports io.github.jabrena.juno.hardware.device.grove.sensors;
    exports io.github.jabrena.juno.hardware.device.imu;
    exports io.github.jabrena.juno.hardware.device.ir;
    exports io.github.jabrena.juno.hardware.device.ir.hx;
    exports io.github.jabrena.juno.hardware.device.kasa;
    exports io.github.jabrena.juno.hardware.device.lcd;
    exports io.github.jabrena.juno.hardware.device.lidar;
    exports io.github.jabrena.juno.hardware.device.motor;
    exports io.github.jabrena.juno.hardware.device.sd;
    exports io.github.jabrena.juno.hardware.device.servo;
    exports io.github.jabrena.juno.hardware.device.tft;
    exports io.github.jabrena.juno.hardware.device.ti;
    exports io.github.jabrena.juno.hardware.device.usb;
    exports io.github.jabrena.juno.hardware.display;
    exports io.github.jabrena.juno.hardware.fonts;
    exports io.github.jabrena.juno.hardware.gpio;
    exports io.github.jabrena.juno.hardware.hid;
    exports io.github.jabrena.juno.hardware.i2c;
    exports io.github.jabrena.juno.hardware.keyboard;
    exports io.github.jabrena.juno.hardware.net;
    exports io.github.jabrena.juno.hardware.net.email;
    exports io.github.jabrena.juno.hardware.net.http;
    exports io.github.jabrena.juno.hardware.net.udp;
    exports io.github.jabrena.juno.hardware.power;
    exports io.github.jabrena.juno.hardware.security;
    exports io.github.jabrena.juno.hardware.serial;
    exports io.github.jabrena.juno.hardware.spi;
    exports io.github.jabrena.juno.hardware.time;
    exports io.github.jabrena.juno.hardware.touch;
    exports io.github.jabrena.juno.javax.net.ssl;
    exports io.github.jabrena.juno.jdk.lang;
    exports io.github.jabrena.juno.jdk.net;
    exports io.github.jabrena.juno.jdk.net.http;
    exports io.github.jabrena.juno.jdk.net.httpserver;
    exports io.github.jabrena.juno.jdk.security;
    exports io.github.jabrena.juno.jdk.security.cert;
    exports io.github.jabrena.juno.jdk.security.spec;
    exports io.github.jabrena.juno.jdk.util;
    exports io.github.jabrena.juno.remote.lego.pf;
    exports io.github.jabrena.juno.remote.lego.poweredup;
    exports io.github.jabrena.juno.remote.lego.rcx;
    exports io.github.jabrena.juno.robotics;
    exports io.github.jabrena.juno.robotics.cv.aruco;
    exports io.github.jabrena.juno.robotics.navigation;
    exports io.github.jabrena.juno.util;
    exports io.github.jabrena.juno.util.image;
    exports io.github.jabrena.juno.util.mvc;
}
