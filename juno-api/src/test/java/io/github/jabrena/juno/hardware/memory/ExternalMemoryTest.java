package io.github.jabrena.juno.hardware.memory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ExternalMemory")
class ExternalMemoryTest {
    @Test
    @DisplayName("The static API has a fixed bounded handle capacity")
    void shouldExposeTheHandleLimit() {
        assertThat(ExternalMemory.MAX_LIVE_HANDLES).isEqualTo(16);
        assertThat(ExternalMemory.OK).isZero();
        assertThat(ExternalMemory.ERROR_INVALID_HANDLE).isNegative();
    }

    @Test
    @DisplayName("The API class is final")
    void shouldBeFinalUtilityClass() {
        assertThat(ExternalMemory.class).isFinal();
    }

    @Test
    @DisplayName("The external-array factories are static natives returning primitive arrays")
    void shouldDeclareTheExternalArrayFactories() throws Exception {
        Method bytes = ExternalMemory.class.getMethod("newByteArray", int.class);
        Method shorts = ExternalMemory.class.getMethod("newShortArray", int.class);
        Method ints = ExternalMemory.class.getMethod("newIntArray", int.class);

        assertThat(new Class<?>[] {bytes.getReturnType(), shorts.getReturnType(), ints.getReturnType()})
                .containsExactly(byte[].class, short[].class, int[].class);
        assertThat(new Method[] {bytes, shorts, ints})
                .allMatch(method -> Modifier.isStatic(method.getModifiers()) && Modifier.isNative(method.getModifiers()));
    }
}
