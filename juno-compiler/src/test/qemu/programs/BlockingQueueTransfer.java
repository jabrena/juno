package demo;

import io.github.jabrena.juno.annotations.AiThinkerEsp32CamBoard;
import io.github.jabrena.juno.annotations.ArduinoNanoEsp32Board;
import io.github.jabrena.juno.annotations.ArduinoUnoR4WiFiBoard;
import io.github.jabrena.juno.annotations.Board;
import io.github.jabrena.juno.annotations.LilygoTDisplayS3Board;
import io.github.jabrena.juno.annotations.M5StackCardputerBoard;
import io.github.jabrena.juno.annotations.M5StackChainCaptainBoard;
import io.github.jabrena.juno.annotations.M5StackCoreP4xBoard;
import io.github.jabrena.juno.annotations.RaspberryPico2WifiBoard;
import io.github.jabrena.juno.hardware.serial.Serial;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Deterministic bounded-queue behavior shared by OpenJDK and Juno. The first line is the workload of the example
 * BlockingQueueExample. A sum alone cannot tell a queue that blocks and keeps its order from one that does neither, so
 * the rest checks each on its own: the producer stops at the third put until main takes, the consumer stops at a take
 * until main puts, elements leave in arrival order across the ring's end, an interrupt ends either wait and leaves the
 * queue as it was, and boxed elements survive the collections a small arena needs.
 */
@Board({ArduinoUnoR4WiFiBoard.class, RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class,
        M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, LilygoTDisplayS3Board.class,
        AiThinkerEsp32CamBoard.class, M5StackCoreP4xBoard.class})
public final class BlockingQueueTransfer {
    static final int TRANSFERS = 2000;
    static volatile int produced;
    static volatile int consumed;
    static volatile boolean waiting;
    static volatile int outcome;

    static void produce(BlockingQueue<Integer> queue, int items) {
        try {
            for (int item = 1; item <= items; item++) {
                queue.put(item);
                produced = item;
            }
        } catch (InterruptedException e) {
            outcome = 1;
        }
    }

    static void consume(BlockingQueue<Integer> queue, int items, int[] sum) {
        try {
            for (int item = 0; item < items; item++) {
                waiting = true;
                sum[0] += queue.take();
                consumed = item + 1;
            }
        } catch (InterruptedException e) {
            outcome = 2;
        }
    }

    static void workload() throws InterruptedException {
        BlockingQueue<Integer> queue = new ArrayBlockingQueue<>(2);
        int[] sum = new int[1];
        Thread consumer = Thread.startVirtualThread(() -> consume(queue, 4, sum));
        Thread producer = Thread.startVirtualThread(() -> produce(queue, 4));
        producer.join();
        consumer.join();
        Serial.println(sum[0]);
    }

    static void putWaitsWhenFull() throws InterruptedException {
        BlockingQueue<Integer> queue = new ArrayBlockingQueue<>(2);
        produced = 0;
        Thread producer = Thread.startVirtualThread(() -> produce(queue, 3));
        while (produced < 2) {
            Thread.yield();
        }
        Thread.sleep(50);
        Serial.println(produced);
        Serial.println(queue.size());
        Serial.println(queue.remainingCapacity());
        Serial.println(queue.offer(9) ? 1 : 0);
        Serial.println(producer.isAlive() ? 1 : 0);
        Serial.println(queue.take());
        producer.join();
        Serial.println(produced);
        Serial.println(queue.take());
        Serial.println(queue.take());
        Serial.println(queue.poll() == null ? 1 : 0);
    }

    static void takeWaitsWhenEmpty() throws InterruptedException {
        BlockingQueue<Integer> queue = new ArrayBlockingQueue<>(2);
        int[] sum = new int[1];
        consumed = 0;
        waiting = false;
        Thread consumer = Thread.startVirtualThread(() -> consume(queue, 1, sum));
        while (!waiting) {
            Thread.yield();
        }
        Thread.sleep(50);
        Serial.println(consumed);
        Serial.println(consumer.isAlive() ? 1 : 0);
        queue.put(7);
        consumer.join();
        Serial.println(consumed);
        Serial.println(sum[0]);
    }

    static void interruptEndsTheWait() throws InterruptedException {
        BlockingQueue<Integer> queue = new ArrayBlockingQueue<>(1);
        int[] sum = new int[1];
        outcome = 0;
        waiting = false;
        Thread consumer = Thread.startVirtualThread(() -> consume(queue, 1, sum));
        while (!waiting) {
            Thread.yield();
        }
        consumer.interrupt();
        consumer.join();
        Serial.println(outcome);
        produced = 0;
        Thread producer = Thread.startVirtualThread(() -> produce(queue, 2));
        while (produced < 1) {
            Thread.yield();
        }
        producer.interrupt();
        producer.join();
        Serial.println(outcome);
        Serial.println(queue.size());
        Serial.println(queue.take());
    }

    // Three slots and 2000 elements: the ring wraps many times, and the boxes outgrow the arena of the smaller boards.
    static void keepsArrivalOrder() throws InterruptedException {
        ArrayBlockingQueue<Integer> queue = new ArrayBlockingQueue<>(3);
        Thread producer = Thread.startVirtualThread(() -> produce(queue, TRANSFERS));
        int misplaced = 0;
        for (int item = 1; item <= TRANSFERS; item++) {
            if (queue.take() != item) {
                misplaced++;
            }
        }
        producer.join();
        Serial.println(misplaced);
        Serial.println(queue.size());
    }

    public static void main() throws Exception {
        workload();
        putWaitsWhenFull();
        takeWaitsWhenEmpty();
        interruptEndsTheWait();
        keepsArrivalOrder();
    }
}
