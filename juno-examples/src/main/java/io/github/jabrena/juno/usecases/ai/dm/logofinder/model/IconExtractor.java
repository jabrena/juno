package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Finds the icons in {@link SceneImage} on the board and builds their catalog, the bytes {@code ICONS.BIN} holds on the
 * host: what the board searches is extracted from the scene at startup, not precomputed.
 *
 * <p>Extraction has two steps. {@link #label()} finds the icons' boxes with a {@link RunLabeler}, dropped as soon as
 * it is done so its tables can be collected; the caller then provides the catalog's storage. {@link #sample(int, int)} then fills the
 * grids of one slice of the icons with an {@link IconSampler} of its own; the boxes and rows are only read and each
 * slice writes its own records, so the slices can run in parallel subtasks.
 *
 * @since 0.3.0
 */
public final class IconExtractor {
    public static final int GRID = 24;
    private static final int HEADER_BYTES = 11;
    /** Icons between two yields, so the views and the other subtasks run while this one samples. */
    private static final int YIELD_ICONS = 16;

    private final AtomicInteger sampled = new AtomicInteger();
    private SceneRows rows;
    /** Left, top, right and bottom of each icon, in catalog order. */
    private short[] boxes;
    private byte[] catalog;
    /** The labeler while it runs, so {@link #progress()} can follow it; null otherwise. */
    private volatile RunLabeler labeler;
    /** The icons to sample, set once labeling is done; 0 until then. */
    private volatile int iconCount;

    /** Labels the scene and samples every icon: the whole extraction on the calling thread; null when too many. */
    public byte[] extract() {
        if (!label()) {
            return null;
        }
        sample(0, 1);
        return catalog();
    }

    /**
     * Labels the scene's icons and prepares their catalog for {@link #sample(int, int)}; false when the scene has
     * more shapes than the labeler can tell apart.
     */
    public boolean label() {
        findIcons();
        int bytes = catalogBytes();
        if (bytes < 0) {
            return false;
        }
        prepareCatalog(new byte[bytes]);
        return true;
    }

    /**
     * Finds the icons' boxes with a {@link RunLabeler} and lets it go. Run on a subtask of its own, the labeler lives
     * only on that subtask's stack, so once the subtask ends nothing refers to its tables and they are garbage.
     */
    public void findIcons() {
        iconCount = 0;
        sampled.set(0);
        rows = new SceneRows();
        RunLabeler running = new RunLabeler(rows);
        labeler = running;
        boxes = running.icons();
        labeler = null;
    }

    /** The catalog's size in bytes once {@link #findIcons()} ran; -1 when it found too many shapes. */
    public int catalogBytes() {
        return boxes == null ? -1 : HEADER_BYTES + boxes.length / 4 * IconSampler.RECORD_BYTES;
    }

    /**
     * Writes the catalog's header into {@code storage}, zero-filled and {@link #catalogBytes()} long, and samples into
     * it from then on. The caller decides where the catalog lives: the board puts it in external memory.
     */
    public void prepareCatalog(byte[] storage) {
        int count = boxes.length / 4;
        catalog = storage;
        catalog[0] = 'I';
        catalog[1] = 'C';
        catalog[2] = 'N';
        catalog[3] = '1';
        putU16(catalog, 4, SceneImage.WIDTH);
        putU16(catalog, 6, SceneImage.HEIGHT);
        catalog[8] = (byte) GRID;
        putU16(catalog, 9, count);
        iconCount = count;
    }

    /**
     * Samples the {@code slice}-th of {@code slices} equal runs of icons into the catalog. Different slices share
     * nothing they write, so they may run at the same time once {@link #label()} returned true.
     */
    public void sample(int slice, int slices) {
        short[] all = boxes;
        byte[] target = catalog;
        int count = all.length / 4;
        IconSampler sampler = new IconSampler(rows);
        int from = slice * count / slices;
        int to = (slice + 1) * count / slices;
        for (int index = from; index < to; index++) {
            int box = index * 4;
            sampler.sample(all[box], all[box + 1], all[box + 2], all[box + 3], target,
                    HEADER_BYTES + index * IconSampler.RECORD_BYTES);
            if ((index - from + 1) % YIELD_ICONS == 0) {
                sampled.addAndGet(YIELD_ICONS);
                Thread.yield();
            }
        }
        sampled.addAndGet((to - from) % YIELD_ICONS);
    }

    /** The catalog in the {@code ICN1} layout {@link IconCatalog} reads; complete once every slice is sampled. */
    public byte[] catalog() {
        return catalog;
    }

    /** How far the extraction has got, 0 to 100: labeling is the first half, the grids the second. */
    public int progress() {
        int count = iconCount;
        if (count > 0) {
            return 50 + sampled.get() * 50 / count;
        }
        RunLabeler running = labeler;
        return running == null ? 0 : running.progress() / 2;
    }

    static void putU16(byte[] bytes, int offset, int value) {
        bytes[offset] = (byte) (value >> 8);
        bytes[offset + 1] = (byte) value;
    }
}
