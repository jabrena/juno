package io.github.jabrena.juno.hardware.internal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("A program's own InputStream classes")
class ProgramInputStreamsTest {
    /** Counts up from 1, and fails or ends after {@code last}. */
    private static final class Counter extends ProgramInputStream {
        private final int last;
        private final boolean failing;
        private int value;

        private Counter(int last, boolean failing) {
            this.last = last;
            this.failing = failing;
        }

        @Override
        public int read() throws IOException {
            if (value == last && failing) {
                throw new IOException("broken");
            }
            return value < last ? ++value : -1;
        }
    }

    @Test
    @DisplayName("Reads through the program's read() with InputStream's default bodies")
    void shouldReadThroughTheProgramsOwnRead() throws Exception {
        InputStream stream = new Counter(5, false);
        byte[] buffer = new byte[4];

        assertThat(ProgramInputStreams.read(stream)).isEqualTo(1);
        assertThat(ProgramInputStreams.available(stream)).isZero();
        assertThat(ProgramInputStreams.read(stream, buffer, 1, 2)).isEqualTo(2);
        assertThat(buffer).containsExactly(0, 2, 3, 0);
        assertThat(ProgramInputStreams.read(stream, buffer, 0, 0)).isZero();
        assertThat(stream.read(buffer)).isEqualTo(2);
        assertThat(buffer).containsExactly(4, 5, 3, 0);
        assertThat(stream.read(buffer)).isEqualTo(-1);
        ProgramInputStreams.close(stream);
    }

    @Test
    @DisplayName("Returns the bytes read before a failure, then reports it")
    void shouldReturnTheBytesReadBeforeAFailure() throws Exception {
        InputStream stream = new Counter(2, true);
        byte[] buffer = new byte[4];

        assertThat(stream.read(buffer)).isEqualTo(2);
        assertThatThrownBy(() -> stream.read(buffer)).isInstanceOf(IOException.class).hasMessage("broken");
    }

    @Test
    @DisplayName("Rejects a range outside the buffer")
    void shouldRejectARangeOutsideTheBuffer() {
        InputStream stream = new Counter(5, false);

        for (int[] range : new int[][] {{-1, 1}, {0, -1}, {3, 2}}) {
            assertThatThrownBy(() -> stream.read(new byte[4], range[0], range[1]))
                    .isInstanceOf(IndexOutOfBoundsException.class);
        }
    }

    @Test
    @DisplayName("Leaves any other stream to its own methods")
    void shouldLeaveAnyOtherStreamToItsOwnMethods() throws Exception {
        InputStream stream = new ByteArrayInputStream(new byte[] {7, 8, 9});
        byte[] buffer = new byte[2];

        assertThat(ProgramInputStreams.read(stream)).isEqualTo(7);
        assertThat(ProgramInputStreams.available(stream)).isEqualTo(2);
        assertThat(ProgramInputStreams.read(stream, buffer, 0, 2)).isEqualTo(2);
        assertThat(buffer).containsExactly(8, 9);
        ProgramInputStreams.close(stream);
    }

    @Test
    @DisplayName("Loads properties from a board stream and refuses a program's own")
    void shouldLoadPropertiesFromABoardStreamOnly() throws Exception {
        Properties properties = new Properties();

        ProgramInputStreams.load(properties, new ByteArrayInputStream("a=1".getBytes()));

        assertThat(properties.getProperty("a")).isEqualTo("1");
        assertThatThrownBy(() -> ProgramInputStreams.load(properties, new Counter(1, false)))
                .isInstanceOf(UnsupportedOperationException.class).hasMessageContaining("SD card");
    }
}
