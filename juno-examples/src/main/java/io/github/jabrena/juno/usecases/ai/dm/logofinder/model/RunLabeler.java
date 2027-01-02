package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

/**
 * Finds the icons of {@link SceneImage}: two pixels at most {@value #JOIN_RADIUS} apart, across or diagonally, belong
 * to the same icon. The image is read as runs, so the labeling compares each ink run with the runs of the rows above
 * and the runs before it on its own row, and keeps the labels in a union-find that always merges into the older label.
 * An icon's label is then the one its first run got, so the icons come out in the order of their first pixel, as the
 * host's flood fill finds them.
 *
 * <p>Its tables are large and only needed while labeling, so a labeler is used once and dropped: what it hands on is
 * the boxes of the icons that pass the size filter.
 *
 * @since 0.3.0
 */
final class RunLabeler {
    private static final int JOIN_RADIUS = 3;
    private static final int MIN_AREA = 40;
    private static final int MIN_SIDE = 12;
    private static final int MAX_SIDE = 70;
    /** Provisional labels the scene may need; it uses about 1,900. */
    private static final int MAX_LABELS = 3072;
    private static final int ROWS_KEPT = JOIN_RADIUS + 1;
    /**
     * Rows between two yields: labeling runs on a virtual thread while the opening views draw, and a virtual thread is
     * not preempted, so it lets the others run this often.
     */
    private static final int YIELD_ROWS = 16;

    private final SceneRows rows;
    /** The ink runs of the last {@value #ROWS_KEPT} rows, row {@code y} at {@code (y % ROWS_KEPT) * MAX_ROW_RUNS}. */
    private final int[] runStarts = new int[ROWS_KEPT * SceneImage.MAX_ROW_RUNS];
    private final int[] runEnds = new int[ROWS_KEPT * SceneImage.MAX_ROW_RUNS];
    private final int[] runLabels = new int[ROWS_KEPT * SceneImage.MAX_ROW_RUNS];
    private final int[] runCounts = new int[ROWS_KEPT];
    private final int[] parent = new int[MAX_LABELS + 1];
    private final short[] left = new short[MAX_LABELS + 1];
    private final short[] top = new short[MAX_LABELS + 1];
    private final short[] right = new short[MAX_LABELS + 1];
    private final short[] bottom = new short[MAX_LABELS + 1];
    private final int[] area = new int[MAX_LABELS + 1];
    private int labels;
    /** How far {@link #icons()} has got, 0 to 100. */
    private volatile int progress;

    RunLabeler(SceneRows rows) {
        this.rows = rows;
    }

    /**
     * The boxes of the scene's icons in order, four values each: left, top, right, bottom; null when the scene needs
     * more than {@value #MAX_LABELS} labels.
     */
    short[] icons() {
        if (!labelRuns()) {
            return null;
        }
        int count = 0;
        for (int id = 1; id <= labels; id++) {
            if (isIcon(id)) {
                count++;
            }
        }
        short[] boxes = new short[count * 4];
        int box = 0;
        for (int id = 1; id <= labels; id++) {
            if (isIcon(id)) {
                boxes[box] = left[id];
                boxes[box + 1] = top[id];
                boxes[box + 2] = right[id];
                boxes[box + 3] = bottom[id];
                box += 4;
            }
        }
        progress = 100;
        return boxes;
    }

    /** How far the labeling has got, 0 to 100; another thread may read it while {@link #icons()} runs. */
    int progress() {
        return progress;
    }

    /** Labels every ink run, row by row; false when the scene needs more than {@value #MAX_LABELS} labels. */
    private boolean labelRuns() {
        labels = 0;
        for (int y = 0; y < SceneImage.HEIGHT; y++) {
            if (y % YIELD_ROWS == 0) {
                progress = y * 100 / SceneImage.HEIGHT;
                Thread.yield();
            }
            int slot = y % ROWS_KEPT;
            int base = slot * SceneImage.MAX_ROW_RUNS;
            int runs = rows.decode(y, runStarts, runEnds, base);
            runCounts[slot] = runs;
            for (int run = 0; run < runs; run++) {
                int id = joinNeighbours(y, base, run);
                if (id == 0) {
                    if (labels == MAX_LABELS) {
                        return false;
                    }
                    labels++;
                    id = labels;
                    parent[id] = id;
                    left[id] = (short) runStarts[base + run];
                    right[id] = (short) runEnds[base + run];
                    top[id] = (short) y;
                    bottom[id] = (short) y;
                    area[id] = 0;
                }
                runLabels[base + run] = id;
                extend(id, runStarts[base + run], runEnds[base + run], y);
            }
        }
        return true;
    }

    /** Merges the labels of every run close enough to run {@code run} of row {@code y}; 0 when there is none. */
    private int joinNeighbours(int y, int base, int run) {
        int start = runStarts[base + run];
        int end = runEnds[base + run];
        int id = 0;
        for (int above = 0; above <= JOIN_RADIUS; above++) {
            if (y - above < 0) {
                break;
            }
            int slot = (y - above) % ROWS_KEPT;
            int other = slot * SceneImage.MAX_ROW_RUNS;
            int limit = above == 0 ? run : runCounts[slot];
            for (int index = 0; index < limit; index++) {
                if (runStarts[other + index] <= end + JOIN_RADIUS && start <= runEnds[other + index] + JOIN_RADIUS) {
                    id = union(id, find(runLabels[other + index]));
                }
            }
        }
        return id;
    }

    /** Joins two roots into the older one, merging the younger's box into it; {@code a} may be 0 for none yet. */
    private int union(int a, int b) {
        if (a == 0) {
            return b;
        }
        int rootA = find(a);
        if (rootA == b) {
            return rootA;
        }
        int older = Math.min(rootA, b);
        int younger = Math.max(rootA, b);
        parent[younger] = older;
        left[older] = (short) Math.min(left[older], left[younger]);
        top[older] = (short) Math.min(top[older], top[younger]);
        right[older] = (short) Math.max(right[older], right[younger]);
        bottom[older] = (short) Math.max(bottom[older], bottom[younger]);
        area[older] += area[younger];
        return older;
    }

    private int find(int id) {
        int root = id;
        while (parent[root] != root) {
            parent[root] = parent[parent[root]];
            root = parent[root];
        }
        return root;
    }

    private void extend(int id, int start, int end, int y) {
        int root = find(id);
        left[root] = (short) Math.min(left[root], start);
        right[root] = (short) Math.max(right[root], end);
        top[root] = (short) Math.min(top[root], y);
        bottom[root] = (short) Math.max(bottom[root], y);
        area[root] += end - start + 1;
    }

    private boolean isIcon(int id) {
        if (parent[id] != id) {
            return false;
        }
        int width = right[id] - left[id] + 1;
        int height = bottom[id] - top[id] + 1;
        return area[id] >= MIN_AREA && width >= MIN_SIDE && height >= MIN_SIDE && width <= MAX_SIDE
                && height <= MAX_SIDE;
    }
}
