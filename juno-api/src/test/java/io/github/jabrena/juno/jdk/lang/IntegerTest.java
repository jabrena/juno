package io.github.jabrena.juno.jdk.lang;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class IntegerTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 1, -1, java.lang.Integer.MIN_VALUE, java.lang.Integer.MAX_VALUE})
    @DisplayName("a box answers the int it was made from")
    void boxHoldsItsValue(int value) {
        assertThat(Integer.valueOf(value).intValue()).isEqualTo(value);
    }
}
