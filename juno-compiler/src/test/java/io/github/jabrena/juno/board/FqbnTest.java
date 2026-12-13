package io.github.jabrena.juno.board;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FqbnTest {

    @Test
    @DisplayName("Adds the first menu options after a colon")
    void shouldAddTheFirstOptionsAfterAColon() {
        Fqbn fqbn = Fqbn.of("arduino:mbed_portenta:envie_m7").withOptions(",split=75_25");

        assertThat(fqbn.value()).isEqualTo("arduino:mbed_portenta:envie_m7:split=75_25");
    }

    @Test
    @DisplayName("Adds more menu options after a comma, which is the only separator arduino-cli accepts")
    void shouldAddMoreOptionsAfterAComma() {
        Fqbn fqbn = Fqbn.of("arduino:mbed_portenta:envie_m7:split=75_25").withOptions(",target_core=cm4");

        assertThat(fqbn.value()).isEqualTo("arduino:mbed_portenta:envie_m7:split=75_25,target_core=cm4");
        assertThat(Fqbn.of("rp2040:rp2040:rpipico2w:ipbtstack=ipv4btcble").withOptions(",os=freertos").value())
                .isEqualTo("rp2040:rp2040:rpipico2w:ipbtstack=ipv4btcble,os=freertos");
    }

    @Test
    @DisplayName("Keeps the FQBN when there are no options to add")
    void shouldKeepTheFqbnWithoutOptions() {
        Fqbn fqbn = Fqbn.of("arduino:mbed_portenta:envie_m7");

        assertThat(fqbn.withOptions("")).isSameAs(fqbn);
    }

    @Test
    @DisplayName("Rejects options that do not start with a comma")
    void shouldRejectOptionsWithoutALeadingComma() {
        assertThatThrownBy(() -> Fqbn.of("arduino:mbed_portenta:envie_m7").withOptions(":target_core=cm4"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(":target_core=cm4");
    }

    @Test
    @DisplayName("Reads the board without options and finds one menu option")
    void shouldReadTheBoardAndFindAnOption() {
        Fqbn fqbn = Fqbn.of("arduino:mbed_portenta:envie_m7:split=75_25,target_core=cm4");

        assertThat(fqbn.board()).isEqualTo("arduino:mbed_portenta:envie_m7");
        assertThat(fqbn.hasOption("target_core=cm4")).isTrue();
        assertThat(fqbn.hasOption("split=50_50")).isFalse();
        assertThat(Fqbn.of("arduino:mbed_portenta:envie_m7").hasOption("target_core=cm4")).isFalse();
        assertThat(Fqbn.of("arduino:mbed_portenta:envie_m7")).hasToString("arduino:mbed_portenta:envie_m7");
    }
}
