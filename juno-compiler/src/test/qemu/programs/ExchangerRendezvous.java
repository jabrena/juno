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

import java.util.concurrent.Exchanger;
import java.util.concurrent.StructuredTaskScope;

/**
 * Deterministic Exchanger behavior shared by OpenJDK and Juno. The first line is the workload of the example
 * ExchangerExample. The rest checks that the first caller waits until its partner comes, that null can be exchanged,
 * that an interrupted or cancelled caller takes its offer back, so the next pair still meets, and that every round of a
 * long exchange pairs the two values of that round.
 */
@Board({ArduinoUnoR4WiFiBoard.class, RaspberryPico2WifiBoard.class, ArduinoNanoEsp32Board.class,
        M5StackCardputerBoard.class, M5StackChainCaptainBoard.class, LilygoTDisplayS3Board.class,
        AiThinkerEsp32CamBoard.class, M5StackCoreP4xBoard.class})
public final class ExchangerRendezvous {
    static final int ROUNDS = 1000;
    static final Exchanger<String> EXCHANGER = new Exchanger<>();
    static final Exchanger<Integer> NUMBERS = new Exchanger<>();
    static volatile boolean waiting;
    static volatile int misplaced;

    static final class Participant {
        final String offered;
        volatile String observed = "nothing";
        volatile boolean interrupted;
        Thread thread;

        Participant(String offered) {
            this.offered = offered;
        }

        void exchange() {
            try {
                waiting = true;
                observed = EXCHANGER.exchange(offered);
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
    }

    static void workload() throws InterruptedException {
        Participant left = new Participant("left");
        Participant right = new Participant("right");
        Thread first = Thread.startVirtualThread(() -> left.exchange());
        Thread second = Thread.startVirtualThread(() -> right.exchange());
        first.join();
        second.join();
        Serial.println(left.observed + ":" + right.observed);
    }

    static void startWaiting(Participant participant) throws InterruptedException {
        waiting = false;
        participant.thread = Thread.startVirtualThread(() -> participant.exchange());
        while (!waiting) {
            Thread.yield();
        }
        Thread.sleep(50);
    }

    static void firstCallerWaits() throws InterruptedException {
        Participant early = new Participant("early");
        startWaiting(early);
        Serial.println(early.observed);
        Serial.println(early.thread.isAlive() ? 1 : 0);
        Serial.println(EXCHANGER.exchange("late"));
        early.thread.join();
        Serial.println(early.observed);
    }

    static void nullIsAValue() throws InterruptedException {
        Participant early = new Participant("early");
        startWaiting(early);
        Serial.println(EXCHANGER.exchange(null));
        early.thread.join();
        Serial.println(early.observed == null ? 1 : 0);
    }

    static void interruptTakesTheOfferBack() throws InterruptedException {
        Participant gone = new Participant("gone");
        startWaiting(gone);
        gone.thread.interrupt();
        gone.thread.join();
        Serial.println(gone.interrupted ? 1 : 0);
        Serial.println(gone.observed);
        workload();
    }

    static void cancellationTakesTheOfferBack() throws Exception {
        try (var scope = StructuredTaskScope.open(
                StructuredTaskScope.Joiner.<String>anySuccessfulOrThrow())) {
            scope.fork(() -> EXCHANGER.exchange("cancelled"));
            scope.fork(() -> {
                Thread.sleep(50);
                return "fast";
            });
            Serial.println(scope.join());
        }
        workload();
    }

    static void swapNumbers(int offset, int partnerOffset) {
        try {
            for (int round = 0; round < ROUNDS; round++) {
                if (NUMBERS.exchange(round + offset) != round + partnerOffset) {
                    misplaced = misplaced + 1;
                }
            }
        } catch (InterruptedException e) {
            misplaced = -1;
        }
    }

    static void everyRoundPairsItsOwnValues() throws InterruptedException {
        Thread partner = Thread.startVirtualThread(() -> swapNumbers(10_000, 1));
        swapNumbers(1, 10_000);
        partner.join();
        Serial.println(misplaced);
    }

    public static void main() throws Exception {
        workload();
        firstCallerWaits();
        nullIsAValue();
        interruptTakesTheOfferBack();
        cancellationTakesTheOfferBack();
        everyRoundPairsItsOwnValues();
    }
}
