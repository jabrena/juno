package io.github.jabrena.juno.jdk.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BitSetTest {
    @Test
    void startsEmptyAndStoresIndividualBits() {
        BitSet bits = new BitSet();

        assertThat(bits.get(0)).isFalse();
        bits.set(0);
        bits.set(31);
        bits.set(32);

        assertThat(bits.get(0)).isTrue();
        assertThat(bits.get(31)).isTrue();
        assertThat(bits.get(32)).isTrue();
        assertThat(bits.get(1)).isFalse();
    }

    @Test
    void supportsInitialCapacityAndRangeUpdates() {
        BitSet bits = new BitSet(64);
        bits.set(4, 8, true);

        assertThat(bits.get(3)).isFalse();
        assertThat(bits.get(4)).isTrue();
        assertThat(bits.get(7)).isTrue();
        assertThat(bits.get(8)).isFalse();

        bits.set(5, false);
        bits.clear(7);

        assertThat(bits.get(4)).isTrue();
        assertThat(bits.get(5)).isFalse();
        assertThat(bits.get(6)).isTrue();
        assertThat(bits.get(7)).isFalse();
    }

    @Test
    void growsWhenASetBitExceedsInitialCapacity() {
        BitSet bits = new BitSet(1);

        bits.set(65, true);

        assertThat(bits.get(65)).isTrue();
        assertThat(bits.get(64)).isFalse();
    }
}
