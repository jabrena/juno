package io.github.jabrena.juno.collections;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.serial.BaudRate;
import io.github.jabrena.juno.hardware.serial.Serial;
import io.github.jabrena.juno.util.Delay;
import org.eclipse.collections.impl.list.mutable.primitive.IntArrayList;
import org.eclipse.collections.impl.list.primitive.IntInterval;
import org.eclipse.collections.impl.list.primitive.LongInterval;
import org.eclipse.collections.impl.set.mutable.primitive.IntHashSet;

/**
 * Demonstrates Eclipse Collections collections that store primitive ints without boxing.
 *
 * @since 0.1.0
 */
@Board({ArduinoNanoEsp32Board.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class EclipseCollectionsPrimitiveLists {

    public static void main(String[] args) {
        Serial.begin(BaudRate.BAUD_115200);
        Delay.millis(2000);
        Serial.println("Eclipse Collections primitive lists");

        IntInterval temperatures = IntInterval.fromTo(18, 23);
        Serial.println("temperature range count: " + temperatures.size());
        Serial.println("temperature range sum: " + temperatures.sum());

        LongInterval longTemperatures = LongInterval.fromTo(1_000_000_000L, 1_000_000_004L);
        Serial.println("long temperature range count: " + longTemperatures.size());
        Serial.println("long temperature range sum: " + longTemperatures.sum());
        Serial.println("long temperature range minimum: " + longTemperatures.min());
        Serial.println("long temperature range maximum: " + longTemperatures.max());
        Serial.println("long temperature range contains 1000000002: " + longTemperatures.contains(1_000_000_002L));

        // Allocate fixed backing storage once; growing a collection reaches java.util.Arrays.copyOf, which is
        // outside the Phase 1 board-side JDK subset.
        IntArrayList readings = new IntArrayList(23, 19, 21, 19);
        readings.sortThis();
        readings.set(1, 20);
        Serial.println("reading count: " + readings.size());
        Serial.println("reading sum: " + readings.sum());
        Serial.println("smallest reading: " + readings.min());
        Serial.println("largest reading: " + readings.max());
        Serial.println("contains 21: " + readings.contains(21));

        Serial.println("first reading: " + readings.get(0));
        readings.remove(19);

        IntHashSet distinctReadings = new IntHashSet();
        distinctReadings.add(20);
        distinctReadings.add(21);
        distinctReadings.add(23);
        Serial.println("distinct readings: " + distinctReadings.size());
        Serial.println("distinct readings contains 21: " + distinctReadings.contains(21));
        distinctReadings.remove(23);

    }

}
