package io.github.jabrena.juno.maven;

import io.github.jabrena.juno.board.Board;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Detected serial port")
class DetectedPortTest {
    private static final String UNO_R4_WIFI = Board.UNO_R4_WIFI.fqbn();

    @Test
    @DisplayName("Describes a recognized board and hosts its FQBN")
    void shouldDescribeARecognizedBoardAndHostItsFqbn() {
        // Given
        DetectedPort port = new DetectedPort("/dev/cu.usbmodem1", "serial", List.of("Arduino UNO R4 WiFi"),
                List.of(UNO_R4_WIFI), "0x2341");

        // When
        String description = port.describe();

        // Then
        assertThat(description)
                .isEqualTo("  /dev/cu.usbmodem1 [serial] - Arduino UNO R4 WiFi (" + UNO_R4_WIFI + ")");
        assertThat(port.hosts(UNO_R4_WIFI)).isTrue();
    }

    @Test
    @DisplayName("Hosts an FQBN whose board menu options the port does not report")
    void shouldHostAnFqbnWithBoardMenuOptions() {
        // Given
        DetectedPort port = new DetectedPort("/dev/cu.usbmodem11201", "serial", List.of("Raspberry Pi Pico 2W"),
                List.of("rp2040:rp2040:rpipico2w"), "0x2E8A");

        // When
        boolean hosted = port.hosts("rp2040:rp2040:rpipico2w:ipbtstack=ipv4btcble,os=freertos");

        // Then
        assertThat(hosted).isTrue();
        assertThat(port.hosts("rp2040:rp2040:rpipico:os=freertos")).isFalse();
    }

    @Test
    @DisplayName("Describes an unknown board without a protocol and hosts no FQBN")
    void shouldDescribeAnUnknownBoardWithoutProtocolAndHostNoFqbn() {
        // Given
        DetectedPort port = new DetectedPort("/dev/cu.Bluetooth", "", List.of(), List.of(), "");

        // When
        String description = port.describe();

        // Then
        assertThat(description).isEqualTo("  /dev/cu.Bluetooth - unknown board");
        assertThat(port.hosts(UNO_R4_WIFI)).isFalse();
    }

    @Test
    @DisplayName("Recognizes an Espressif USB serial port as a Cardputer port")
    void shouldRecognizeAnEspressifUsbSerialPortAsACardputerPort() {
        // Given
        DetectedPort port = new DetectedPort("/dev/cu.usbmodem1201", "serial", List.of(), List.of(), "0x303A");

        // When & Then
        assertThat(port.hosts("m5stack:esp32:m5stack_cardputer")).isTrue();
        assertThat(port.hosts("m5stack:esp32:m5stack_cardputer:FlashSize=8M,PartitionScheme=default_8MB")).isTrue();
        assertThat(port.hosts("m5stack:esp32:m5stack_chain_captain")).isTrue();
        assertThat(port.hosts("m5stack:esp32:m5stack_corep4x:FlashSize=16M,PartitionScheme=default_8MB")).isTrue();
        assertThat(port.hosts(UNO_R4_WIFI)).isFalse();
    }

    @Test
    @DisplayName("Recognizes an Espressif generic-family USB serial port as a T-Display-S3 port")
    void shouldRecognizeAnEspressifFamilyPortAsATDisplayS3Port() {
        // Given
        DetectedPort port = new DetectedPort("/dev/cu.usbmodem1201", "serial", List.of("ESP32 Family Device"),
                List.of("esp32:esp32:esp32_family"), "0x303A");

        // When & Then
        assertThat(port.hosts("esp32:esp32:lilygo_t_display_s3")).isTrue();
        assertThat(port.hosts("esp32:esp32:esp32cam")).isFalse();
    }

    @Test
    @DisplayName("Recognizes a BOOTSEL UF2 drive as a Raspberry Pi Pico port")
    void shouldRecognizeABootselUf2DriveAsAPicoPort() {
        // Given
        DetectedPort port = new DetectedPort("UF2_Board", "uf2conv", List.of(), List.of(), "");

        // When & Then
        assertThat(port.hosts("rp2040:rp2040:rpipico2w")).isTrue();
        assertThat(port.hosts(UNO_R4_WIFI)).isFalse();
    }
}
