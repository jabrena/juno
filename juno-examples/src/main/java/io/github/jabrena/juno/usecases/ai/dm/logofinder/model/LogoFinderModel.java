package io.github.jabrena.juno.usecases.ai.dm.logofinder.model;

import io.github.jabrena.juno.ai.DecisionModel;
import io.github.jabrena.juno.ai.ModelStatus;
import io.github.jabrena.juno.hardware.memory.ExternalMemory;
import io.github.jabrena.juno.hardware.time.Clock;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;

/**
 * The logo-finder model: extracts the icons from {@link SceneImage} on a virtual thread started at boot, so the work
 * overlaps the opening views; loads the JDM1 model; then runs the decision-model search over the icons. The start view
 * shows the extraction's progress until it is done.
 *
 * <p>The extraction runs in {@link StructuredTaskScope}s: one subtask labels the scene, so the labeler's tables are
 * garbage once it ends, and the catalog goes to PSRAM; then {@value #EXTRACTION_SLICES} subtasks sample the
 * icons' grids, most of the work, so both cores of the board take part. Each subtask allocates its own sampling
 * buffers, garbage once the scope closes; the extractor itself is dropped once the catalog is built.
 *
 * @since 0.3.0
 */
public final class LogoFinderModel implements Search {
    private static final int EXTRACTION_SLICES = 4;
    private final DecisionModel decisionModel;
    private final Clock clock;
    /** The running extraction, null before it starts and once it is done. */
    private volatile IconExtractor extractor;
    private IconCatalog catalog;
    private LogoSearch search;
    private int extractionMillis;
    private volatile boolean extracted;
    private volatile boolean failed;

    public LogoFinderModel(DecisionModel decisionModel, Clock clock) {
        this.decisionModel = decisionModel;
        this.clock = clock;
    }

    /** Starts extracting the icons on a virtual thread; {@link #progress()} and {@link #ready()} follow it. */
    public void startExtraction() {
        Thread.startVirtualThread(this::extractIcons);
    }

    /** Loads the linked JDM1 model into PSRAM. */
    public ModelStatus loadModel() {
        return decisionModel.begin();
    }

    private void extractIcons() {
        int start = clock.millis();
        IconExtractor working = new IconExtractor();
        extractor = working;
        boolean labeled = labelInSubtask(working);
        IconCatalog extractedCatalog = labeled && sampleInParallel(working) ? IconCatalog.of(working.catalog()) : null;
        extractor = null;
        if (extractedCatalog == null) {
            failed = true;
            return;
        }
        catalog = extractedCatalog;
        search = new LogoSearch(extractedCatalog, decisionModel);
        extractionMillis = clock.millis() - start;
        extracted = true;
    }

    /**
     * Labels the scene on a subtask of its own, then allocates the catalog in PSRAM. The labeler's tables are
     * referenced only from that subtask's stack, freed when it ends, so the collector reclaims them for the views. The
     * catalog, about 110 KB kept for the whole run, lives in external memory and leaves the arena alone.
     */
    private boolean labelInSubtask(IconExtractor working) {
        try (var scope = StructuredTaskScope.open()) {
            scope.fork(working::findIcons);
            scope.join();
        } catch (InterruptedException | ExecutionException interrupted) {
            return false;
        }
        int bytes = working.catalogBytes();
        byte[] storage = bytes < 0 ? null : ExternalMemory.newByteArray(bytes);
        if (storage == null) {
            return false;
        }
        working.prepareCatalog(storage);
        return true;
    }

    /** Samples the labeled icons in {@value #EXTRACTION_SLICES} subtasks; false when interrupted or a subtask failed. */
    private boolean sampleInParallel(IconExtractor working) {
        try (var scope = StructuredTaskScope.open()) {
            for (int slice = 0; slice < EXTRACTION_SLICES; slice++) {
                int current = slice;
                scope.fork(() -> working.sample(current, EXTRACTION_SLICES));
            }
            scope.join();
            return true;
        } catch (InterruptedException | ExecutionException interrupted) {
            return false;
        }
    }

    /** How far the icon extraction has got, 0 to 100. */
    public int progress() {
        IconExtractor working = extractor;
        if (working != null) {
            return working.progress();
        }
        return extracted ? 100 : 0;
    }

    /** Whether the icons were extracted, so a search can run. */
    public boolean ready() {
        return extracted;
    }

    /** Whether the extraction gave up: the scene has more shapes than it can label. */
    public boolean extractionFailed() {
        return failed;
    }

    /** How long the extraction took, in milliseconds; meaningful once {@link #ready()}. */
    public int extractionMillis() {
        return extractionMillis;
    }

    /** The extracted icons; null until {@link #ready()}. */
    public IconCatalog catalog() {
        return catalog;
    }

    /** Searches once and returns what it found. */
    @Override
    public SearchResult find() {
        if (!extracted) {
            return new NoLogoFound();
        }
        try {
            return search.parallel();
        } catch (InterruptedException | ExecutionException interrupted) {
            // Nothing interrupts the board's main thread, and a subtask that fails reports no logo.
            return new NoLogoFound();
        }
    }
}
