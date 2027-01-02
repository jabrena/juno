package io.github.jabrena.juno.api.hardware.memory;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoPortentaH7Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.MCU;
import io.github.jabrena.juno.hardware.memory.BoardMemory;
import io.github.jabrena.juno.hardware.memory.ExternalMemory;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.hardware.time.Clock;
import io.github.jabrena.juno.util.Delay;

/**
 * Keeps 640 KiB of ordinary Java arrays in external memory (PSRAM on the ESP32-S3 boards, SDRAM on the Portenta H7),
 * more than the whole arena of the T-Display-S3, then times the same table walk in internal SRAM and in external memory.
 *
 * <p>The arrays come from {@code ExternalMemory.newShortArray}, {@code newIntArray} and {@code newByteArray}: the
 * program indexes them like any other array, and the arena's allocation counter does not move while they are created.
 * Every array is allocated once at startup; the benchmark rounds repeat without allocating.
 *
 * @since 0.3.0
 */
@Board({LilygoTDisplayS3Board.class, ArduinoNanoEsp32Board.class, ArduinoPortentaH7Board.class,
        M5StackChainCaptainBoard.class, M5StackCoreP4xBoard.class})
public final class ExternalMemoryArrays {
    private static final int MAP_SHORTS = 256 * 1024;
    private static final int LOOKUP_INTS = 16 * 1024;
    private static final int FLAG_BYTES = 64 * 1024;
    private static final int BENCH_SHORTS = 16 * 1024;
    private static final int READS = 200_000;

    private ExternalMemoryArrays() {
    }

    public static void main(String[] args) {
        Serial.begin(115_200);
        Delay.millis(2_000);
        BoardMemory memory = MCU.getBoardMemory();
        Clock clock = MCU.getClock();
        short[] sramTable = new short[BENCH_SHORTS];

        int arenaBefore = memory.arenaAllocatedBytes();
        short[] map = ExternalMemory.newShortArray(MAP_SHORTS);
        int[] lookup = ExternalMemory.newIntArray(LOOKUP_INTS);
        byte[] flags = ExternalMemory.newByteArray(FLAG_BYTES);
        short[] externalTable = ExternalMemory.newShortArray(BENCH_SHORTS);
        int arenaDelta = memory.arenaAllocatedBytes() - arenaBefore;
        if (map == null || lookup == null || flags == null || externalTable == null) {
            while (true) {
                Serial.println("External arrays: allocation failed");
                Delay.millis(5_000);
            }
        }
        boolean intact = fill(map, lookup, flags) && verify(map, lookup, flags);
        fillTable(sramTable);
        fillTable(externalTable);

        for (int round = 1; ; round++) {
            Serial.print("External arrays round ");
            Serial.println(round);
            Serial.print("external bytes=");
            Serial.print(map.length * 2 + lookup.length * 4 + flags.length + externalTable.length * 2);
            Serial.print(" intact=");
            Serial.print(intact);
            Serial.print(" arenaDelta=");
            Serial.print(arenaDelta);
            Serial.print(" arenaCapacity=");
            Serial.println(memory.arenaCapacityBytes());
            report(clock, "sequential 32 KiB sram=", sramTable, true);
            report(clock, "sequential 32 KiB external=", externalTable, true);
            report(clock, "random 32 KiB sram=", sramTable, false);
            report(clock, "random 32 KiB external=", externalTable, false);
            report(clock, "random 512 KiB external=", map, false);
            Delay.millis(5_000);
        }
    }

    private static boolean fill(short[] map, int[] lookup, byte[] flags) {
        for (int index = 0; index < map.length; index++) {
            map[index] = (short) (index * 31);
        }
        for (int index = 0; index < lookup.length; index++) {
            lookup[index] = index * 65_599;
        }
        for (int index = 0; index < flags.length; index++) {
            flags[index] = (byte) (index ^ 0x5A);
        }
        return map.length == MAP_SHORTS && lookup.length == LOOKUP_INTS && flags.length == FLAG_BYTES;
    }

    private static boolean verify(short[] map, int[] lookup, byte[] flags) {
        for (int index = 0; index < map.length; index++) {
            if (map[index] != (short) (index * 31)) {
                return false;
            }
        }
        for (int index = 0; index < lookup.length; index++) {
            if (lookup[index] != index * 65_599) {
                return false;
            }
        }
        for (int index = 0; index < flags.length; index++) {
            if (flags[index] != (byte) (index ^ 0x5A)) {
                return false;
            }
        }
        return true;
    }

    private static void fillTable(short[] table) {
        for (int index = 0; index < table.length; index++) {
            table[index] = (short) (index & 0x7FF);
        }
    }

    private static void report(Clock clock, String label, short[] table, boolean sequential) {
        int start = clock.micros();
        int sum = sequential ? sequentialSum(table) : randomSum(table);
        int elapsed = clock.micros() - start;
        Serial.print(label);
        Serial.print(elapsed);
        Serial.print("us sum=");
        Serial.println(sum);
    }

    private static int sequentialSum(short[] table) {
        int sum = 0;
        int index = 0;
        for (int read = 0; read < READS; read++) {
            sum += table[index];
            index++;
            if (index == table.length) {
                index = 0;
            }
        }
        return sum;
    }

    /** Random reads like a BSP walk: an LCG picks each index, masked to the table, whose length is a power of two. */
    private static int randomSum(short[] table) {
        int sum = 0;
        int seed = 12_345;
        int mask = table.length - 1;
        for (int read = 0; read < READS; read++) {
            seed = seed * 1_103_515_245 + 12_345;
            sum += table[(seed >>> 8) & mask];
        }
        return sum;
    }
}
