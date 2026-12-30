package io.github.jabrena.juno.hardware.device.joystick;

import io.github.jabrena.juno.hardware.device.m5stack.StampAddOnC6;
import io.github.jabrena.juno.hardware.hid.BluetoothHidHost;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayDeque;
import java.util.HexFormat;
import java.util.Queue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("VrParkJoystick: the VR-PARK Bluetooth LE remote")
class VrParkJoystickTest {
    private final Queue<byte[]> reports = new ArrayDeque<>();
    private final BluetoothHidHost host = mock(BluetoothHidHost.class);
    private final VrParkJoystick joystick = new VrParkJoystick(host);

    @BeforeEach
    void deliverTheQueuedReports() {
        when(host.read(any(), anyInt())).thenAnswer(call -> {
            byte[] report = reports.poll();
            if (report == null) {
                return 0;
            }
            System.arraycopy(report, 0, call.getArgument(0), 0, report.length);
            return report.length;
        });
    }

    private void send(String hex) {
        reports.add(HexFormat.of().parseHex(hex));
    }

    @ParameterizedTest(name = "{0} is x={1}, y={2}")
    @CsvSource({"0200efef00, -17, -17", "0200000f00, 0, 15", "0200ef0000, -17, 0", "02000f0000, 15, 0"})
    @DisplayName("Reads the stick from the reports recorded from the remote")
    void shouldReadTheStick(String report, int x, int y) {
        send(report);

        assertThat(joystick.poll()).isTrue();

        assertThat(joystick.x()).isEqualTo(x);
        assertThat(joystick.y()).isEqualTo(y);
        assertThat(joystick.pressed()).isEqualTo(VrParkJoystick.NONE);
    }

    @ParameterizedTest(name = "{0} is x={1}, y={2} upright")
    @CsvSource({"0200ef0000, 0, 17", "02000f0000, 0, -15", "020000ef00, -17, 0", "0200000f00, 15, 0"})
    @DisplayName("Turns the stick with the remote held upright, and back")
    void shouldTurnTheStickWhenHeldUpright(String report, int x, int y) {
        send(report);
        joystick.poll();
        int sidewaysX = joystick.x();
        int sidewaysY = joystick.y();

        joystick.setOrientation(VrParkJoystick.Orientation.VERTICAL);

        assertThat(joystick.x()).isEqualTo(x);
        assertThat(joystick.y()).isEqualTo(y);

        joystick.setOrientation(VrParkJoystick.Orientation.HORIZONTAL);

        assertThat(joystick.x()).isEqualTo(sidewaysX);
        assertThat(joystick.y()).isEqualTo(sidewaysY);
    }

    @ParameterizedTest(name = "{0} is button {2}")
    @CsvSource({"0201000000, 0200000000, 0", "0208000000, 0200000000, 1", "03e900, 030000, 2", "03ea00, 030000, 3"})
    @DisplayName("Reports each button once, when it is pressed")
    void shouldReportEachPressOnce(String press, String release, int button) {
        send(press);
        send(release);

        assertThat(joystick.poll()).isTrue();
        assertThat(joystick.pressed()).isEqualTo(button);
        assertThat(joystick.poll()).isTrue();
        assertThat(joystick.pressed()).isEqualTo(VrParkJoystick.NONE);
        assertThat(joystick.poll()).isFalse();
    }

    @Test
    @DisplayName("Does not press a button again while the stick moves with it held")
    void shouldNotRepeatAHeldButton() {
        send("0201000000");
        send("02010f0000");
        joystick.poll();

        joystick.poll();

        assertThat(joystick.pressed()).isEqualTo(VrParkJoystick.NONE);
        assertThat(joystick.x()).isEqualTo(15);
    }

    @Test
    @DisplayName("Ignores the reports of the remote's other modes and short reports")
    void shouldIgnoreOtherReports() {
        send("0400000000");
        send("0201");
        send("03e9");

        for (int i = 0; i < 3; i++) {
            assertThat(joystick.poll()).isTrue();
            assertThat(joystick.pressed()).isEqualTo(VrParkJoystick.NONE);
        }
        assertThat(joystick.x()).isZero();
    }

    @Test
    @DisplayName("Skips the swipes recorded from the remote after @ and A, with their false press of A")
    void shouldSkipSwipes() {
        String[] swipe = {"0200800000", "02007f0000", "0200008000", "0200007f00", "0200000000", "0201005500",
                "020100aa00", "02017f0000", "0201800000", "0200000000"};
        for (String report : swipe) {
            send(report);
        }

        for (String report : swipe) {
            assertThat(joystick.poll()).as(report).isTrue();
            assertThat(joystick.pressed()).as(report).isEqualTo(VrParkJoystick.NONE);
            assertThat(joystick.x()).as(report).isZero();
            assertThat(joystick.y()).as(report).isZero();
        }
    }

    @Test
    @DisplayName("Connects by the remote's name and forgets where the stick was")
    void shouldConnectByName() {
        send("02000f0000");
        joystick.poll();
        when(host.connect(VrParkJoystick.NAME, 15_000)).thenReturn(true);
        when(host.isConnected()).thenReturn(true);

        assertThat(joystick.connect(15_000)).isTrue();

        assertThat(joystick.isConnected()).isTrue();
        assertThat(joystick.x()).isZero();
    }

    @Test
    @DisplayName("Disconnects through its host")
    void shouldDisconnect() {
        joystick.disconnect();

        verify(host).disconnect();
    }

    @Test
    @DisplayName("The CoreP4X's add-on hands out one host")
    void shouldShareTheAddOnsHost() {
        assertThat(new StampAddOnC6().getBluetoothHidHost()).isSameAs(new StampAddOnC6().getBluetoothHidHost());
        assertThat(new StampAddOnC6().getBluetoothLe()).isSameAs(new StampAddOnC6().getBluetoothLe());
    }
}
