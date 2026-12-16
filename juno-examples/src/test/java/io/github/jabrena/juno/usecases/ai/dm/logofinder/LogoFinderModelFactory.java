package io.github.jabrena.juno.usecases.ai.dm.logofinder;

import io.github.jabrena.juno.dm.JevModel;
import io.github.jabrena.juno.dm.JevTrainer;
import io.github.jabrena.juno.dm.JevTrainingExample;
import io.github.jabrena.juno.dm.QuantizedJevInference;
import io.github.jabrena.juno.dm.QuantizedJevModel;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.ForegroundMask;
import io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconGrid;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Trains the two-action JEV1 logo detector: action {@link #OTHER} for any icon, {@link #LOGO} for the logo.
 *
 * <p>Positives are augmented renderings of the reference logo. Negatives are the scene's own icons: the logo is one
 * icon among about 1,500, so labelling all of them "other" costs almost nothing. After each round, every scene icon
 * the quantized model still calls a logo becomes a hard negative, repeated so the perceptron cannot ignore it, unless
 * it looks like the reference itself (most of its cells agree with the clean logo): that one is the answer, not a
 * mistake. Rounds stop when at most one icon is flagged.
 */
public final class LogoFinderModelFactory {
    public static final int OTHER = 0;
    public static final int LOGO = 1;
    static final int[] LEGAL = {OTHER, LOGO};
    private static final int ROUNDS = 6;
    private static final int HARD_NEGATIVE_COPIES = 20;
    private static final float LEARNING_RATE = 0.05f;
    private static final int EPOCHS = 40;
    /** An icon whose cells agree with the clean logo in at least this share is a look-alike of the reference. */
    private static final double REFERENCE_AGREEMENT = 0.80;

    private final IconGrid grid;
    private final long seed;

    public LogoFinderModelFactory(IconGrid grid, long seed) {
        this.grid = grid;
        this.seed = seed;
    }

    public QuantizedJevModel train(List<int[]> sceneIcons, ForegroundMask logo) {
        Random random = new Random(seed);
        LogoAugmenter augmenter = new LogoAugmenter(logo, grid, random);
        int[] clean = augmenter.clean();
        List<JevTrainingExample> base = new ArrayList<>();
        for (int[] icon : sceneIcons) {
            base.add(example(icon, OTHER));
        }
        for (int index = 0; index < sceneIcons.size(); index++) {
            base.add(example(augmenter.next(), LOGO));
        }
        List<JevTrainingExample> hard = new ArrayList<>();
        QuantizedJevModel model = null;
        for (int round = 0; round < ROUNDS; round++) {
            List<JevTrainingExample> examples = new ArrayList<>(base);
            examples.addAll(hard);
            Collections.shuffle(examples, new Random(seed + round));
            JevModel trained = new JevTrainer(LEGAL.length, grid.features(), LEARNING_RATE, EPOCHS).train(examples);
            model = QuantizedJevModel.from(trained);
            QuantizedJevInference inference = new QuantizedJevInference(model);
            int flagged = 0;
            int mined = 0;
            for (int[] icon : sceneIcons) {
                if (inference.evaluate(IconGrid.asFloats(icon), LEGAL, LEGAL.length) != LOGO) {
                    continue;
                }
                flagged++;
                if (agreement(icon, clean) < REFERENCE_AGREEMENT) {
                    mined++;
                    for (int copy = 0; copy < HARD_NEGATIVE_COPIES; copy++) {
                        hard.add(example(icon, OTHER));
                    }
                }
            }
            System.out.printf("round %d: %d icon(s) flagged, %d mined as hard negatives%n", round, flagged, mined);
            if (flagged <= 1) {
                break;
            }
        }
        return model;
    }

    static double agreement(int[] first, int[] second) {
        int same = 0;
        for (int index = 0; index < first.length; index++) {
            if (first[index] == second[index]) {
                same++;
            }
        }
        return same / (double) first.length;
    }

    private static JevTrainingExample example(int[] features, int action) {
        return new JevTrainingExample(IconGrid.asFloats(features), LEGAL, action);
    }
}
