package io.github.jabrena.juno.api.hardware.device.lidar;

import io.github.jabrena.juno.hardware.device.lidar.RplidarA2;

/**
 * The latest complete revolution, handed from the task that polls the lidar to the HTTP server's task. Both sides
 * only copy under the lock, so the lidar loop never waits for a slow client: the server copies the revolution out,
 * then writes it to the network outside the lock. Distances fit a {@code short} (the A2M8 measures up to 16 m).
 *
 * @since 0.3.0
 */
final class LidarSnapshot {
    private final short[] distances = new short[RplidarA2.DEGREES];
    private int revolution;

    /** Replaces the snapshot with {@code scan}, revolution number {@code revolution}. */
    synchronized void publish(int revolution, int[] scan) {
        for (int degree = 0; degree < RplidarA2.DEGREES; degree++) {
            distances[degree] = (short) scan[degree];
        }
        this.revolution = revolution;
    }

    /** Copies the snapshot into {@code target} and returns its revolution number, 0 before the first one. */
    synchronized int copyInto(short[] target) {
        for (int degree = 0; degree < RplidarA2.DEGREES; degree++) {
            target[degree] = distances[degree];
        }
        return revolution;
    }
}
