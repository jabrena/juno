package io.github.jabrena.juno.collections;

import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.hardware.serial.Serial;
import org.eclipse.collections.impl.list.mutable.primitive.BooleanArrayList;
import org.eclipse.collections.impl.list.mutable.primitive.ByteArrayList;
import org.eclipse.collections.impl.list.mutable.primitive.CharArrayList;
import org.eclipse.collections.impl.list.mutable.primitive.DoubleArrayList;
import org.eclipse.collections.impl.list.mutable.primitive.FloatArrayList;
import org.eclipse.collections.impl.list.mutable.primitive.LongArrayList;
import org.eclipse.collections.impl.list.mutable.primitive.ShortArrayList;

/**
 * Demonstrates Eclipse Collections primitive lists for every primitive specialization except int.
 *
 * @since 0.3.0
 */
@Board({ArduinoNanoEsp32Board.class, LilygoTDisplayS3Board.class, M5StackChainCaptainBoard.class,
        M5StackCoreP4xBoard.class})
public final class EclipseCollectionsPrimitiveListsAllTypes {
    private EclipseCollectionsPrimitiveListsAllTypes() {
    }

    public static void main(String[] args) {
        BooleanArrayList booleans = new BooleanArrayList();
        booleans.add(true);
        ByteArrayList bytes = new ByteArrayList();
        bytes.add((byte) 8);
        CharArrayList characters = new CharArrayList();
        characters.add('J');
        ShortArrayList shorts = new ShortArrayList();
        shorts.add((short) 16);
        LongArrayList longs = new LongArrayList();
        longs.add(32L);
        FloatArrayList floats = new FloatArrayList();
        floats.add(64.0f);
        DoubleArrayList doubles = new DoubleArrayList();
        doubles.add(128.0);

        Serial.println("primitive list sizes: "
                + booleans.size() + bytes.size() + characters.size() + shorts.size()
                + longs.size() + floats.size() + doubles.size());
        Serial.println(booleans.get(0));
        Serial.println(bytes.get(0));
        Serial.println(characters.get(0));
        Serial.println(shorts.get(0));
        Serial.println(longs.get(0));
        Serial.println(floats.get(0));
        Serial.println(doubles.get(0));
    }
}
