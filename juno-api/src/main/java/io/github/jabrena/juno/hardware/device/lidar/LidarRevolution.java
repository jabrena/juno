package io.github.jabrena.juno.hardware.device.lidar;

/**
 * One lidar revolution being collected, for {@link RplidarS2}: the nearest return of each whole degree, handed to the
 * caller's scan array once the next revolution starts. The partial revolution a scan joins mid-way is dropped.
 *
 * <p>Allocation: the constructor allocates the 360-entry working array; every call is allocation-free.
 *
 * @since 0.3.0
 */
final class LidarRevolution {
    private final int[] working = new int[RplidarS2.DEGREES];
    private boolean started;
    private int revolutions;
    private int samples;

    /** Forgets everything collected, for a new scan. */
    void restart() {
        started = false;
        revolutions = 0;
        samples = 0;
        clear();
    }

    /** Keeps {@code distance} for {@code degree} when it is a return nearer than the one kept so far. */
    void store(int degree, int distance) {
        samples++;
        int kept = working[degree];
        if (distance > 0 && (kept == 0 || distance < kept)) {
            working[degree] = distance;
        }
    }

    /**
     * Closes the revolution being collected: copies it into {@code scan} unless it is the first, partial one. Returns
     * whether {@code scan} received a revolution.
     */
    boolean finish(int[] scan) {
        boolean finished = false;
        if (started) {
            for (int degree = 0; degree < RplidarS2.DEGREES; degree++) {
                scan[degree] = working[degree];
            }
            revolutions++;
            finished = true;
        }
        started = true;
        clear();
        return finished;
    }

    /** Revolutions {@link #finish(int[])} handed over since the last {@link #restart()}. */
    int revolutions() {
        return revolutions;
    }

    /** Samples {@link #store(int, int)} received since the last {@link #restart()}. */
    int samples() {
        return samples;
    }

    private void clear() {
        for (int degree = 0; degree < RplidarS2.DEGREES; degree++) {
            working[degree] = 0;
        }
    }
}
