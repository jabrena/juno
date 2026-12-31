/**
 * Builds the logo finder's JDM1 model and data on the host: given a crowded scene of about 1,500 pink icons
 * ({@code scene.jpg}) and one reference logo ({@code logo.png}), train a model that the LILYGO T-Display-S3 can ask,
 * icon by icon, "is this the logo?". The board example is {@code io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinder}.
 *
 * <h2>The question the model answers</h2>
 *
 * <p>A JDM1 model is linear: each action has one weight per feature and a bias, and the board picks the legal action
 * with the highest score. The logo finder has two actions, {@code 0} ("other icon") and {@code 1} ("logo"), so the
 * model is a linear classifier: an icon is the logo when the logo row outscores the other row. The board calls it once
 * per icon and keeps the icons it labels {@code 1}.
 *
 * <h2>The four design questions</h2>
 *
 * <p>Every JDM1 model answers four design questions (see
 * <a href="https://www.javaadvent.com/2026/12/running-jev-models-on-microcontrollers-with-juno.html">Running JEV
 * models on microcontrollers with Juno</a>). For the logo finder:
 *
 * <table>
 *   <caption>The logo finder's answers</caption>
 *   <tr><th>Question</th><th>Answer</th></tr>
 *   <tr>
 *     <td>1. What are the actions?</td>
 *     <td>Two: {@code 0} "other icon" and {@code 1} "logo". Both are always legal, so the board passes
 *         {@code {0, 1}} as the legal actions for every icon.</td>
 *   </tr>
 *   <tr>
 *     <td>2. What is the state?</td>
 *     <td>One icon, as 576 features: the cells of its 24x24 grid, row by row, {@code 1} for ink and {@code 0} for
 *         background. The state says nothing about where the icon is; the board keeps the position aside, to mark the
 *         answer.</td>
 *   </tr>
 *   <tr>
 *     <td>3. Where do the right answers come from?</td>
 *     <td>Nobody labelled the scene. "Logo" comes from the reference {@code logo.png}, augmented into many renderings;
 *         "other" comes from the scene's own icons, plus the model's own mistakes fed back as hard negatives. An icon
 *         that agrees with the clean logo in at least 80% of its cells is never made a negative.</td>
 *   </tr>
 *   <tr>
 *     <td>4. How do we turn the answers into weights?</td>
 *     <td>Iteratively: the {@code juno-dm} {@code JdmTrainer} perceptron, in rounds of hard-negative mining, then
 *         quantization to INT8 weights with one scale per action, written as JDM1 by {@code JdmModelCodec}.</td>
 *   </tr>
 * </table>
 *
 * <h3>Inputs and output</h3>
 *
 * <ul>
 *   <li><b>Input, on the board:</b> the state, an {@code int[576]} of 0/1 cells for one icon, and the legal actions
 *       {@code {0, 1}}, in {@code DecisionModel.evaluate(state, legalActions)}.</li>
 *   <li><b>Output, on the board:</b> one action, {@code 0} or {@code 1}, the one whose score
 *       {@code bias + sum(weight[i] * scale * cell[i])} is higher. The search asks once per icon, and the logo is the
 *       icon answered {@code 1}.</li>
 *   <li><b>Inputs, for training:</b> {@code scene.jpg} (the icons to label "other") and {@code logo.png} (the shape
 *       to label "logo").</li>
 *   <li><b>Output, of training:</b> {@code LOGO.JDM1}, a table of 2 rows (actions) by 576 columns (features) plus a
 *       scale and a bias per row. By the JDM1 size formula, {@code 9 + actions * (8 + features)} =
 *       {@code 9 + 2 * (8 + 576)} = 1,177 bytes, the size of the tracked file.</li>
 * </ul>
 *
 * <h2>From pixels to features</h2>
 *
 * <ol>
 *   <li><b>Icons.</b> {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.ForegroundMask} marks the pink pixels
 *       of the scene and groups them into connected icons, joining pixels up to 3 px apart so a stroke JPEG
 *       compression broke stays one icon. Each icon is an
 *       {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconBox}.</li>
 *   <li><b>Grid.</b> {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconGrid} lays a 24x24 grid over the
 *       icon's square box (its longer side, centered), samples each cell at 3x3 points, and sets the cell to 1 when
 *       at least 3 of the 9 are ink. Icons are about 20-30 px, so 24x24 keeps them near full resolution, and the
 *       one-third rule keeps thin outlines such as the logo's, which a majority rule erased. Scaling every icon to the
 *       same grid makes the features independent of the icon's size; 0/1 cells let the board store a feature in one
 *       bit.</li>
 *   <li><b>Text first.</b> The features of every icon are written to {@code ICONS.TXT} as rows of {@code #} and
 *       {@code .}, the reference logo to {@code LOGO.TXT}, and {@code ICONS.BIN} is converted from the text by
 *       {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogConverter}, so what the board reads can be
 *       inspected and edited.</li>
 * </ol>
 *
 * <h2>Training examples</h2>
 *
 * <p>There is only one picture of the logo, and nobody labelled the scene. The training set is built from that:
 *
 * <ul>
 *   <li><b>Positives</b> ("logo"): {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoAugmenter} renders the
 *       reference logo the way it could appear in the scene: its dark strokes as ink, scaled to 26-37 px, rotated by a
 *       few degrees (Gaussian, sigma 6), stretched by a few percent (sigma 5%), with thinner or thicker strokes (a
 *       random threshold after bilinear scaling) and 2% speckle noise. One clean logo becomes as many varied positives
 *       as there are scene icons, so both actions see the same number of examples.</li>
 *   <li><b>Negatives</b> ("other"): every icon of the scene. The logo is one of about 1,500, so labelling all of them
 *       "other" mislabels a single example, too few to outweigh the positives.</li>
 * </ul>
 *
 * <h2>Training and hard-negative mining</h2>
 *
 * <p>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinderModelFactory} trains in rounds with the
 * {@code juno-dm} {@code JdmTrainer}, a deterministic multiclass perceptron (learning rate 0.05, 40 epochs over the
 * examples shuffled with a fixed seed), and quantizes the result to INT8 with {@code QuantizedJdmModel}: the form the
 * board runs, so every decision below is the board's decision.
 *
 * <p>After each round the quantized model scores every scene icon. An icon it calls the logo is either the logo or a
 * mistake, and the factory tells them apart by comparing its cells with the clean logo's: an icon that agrees with the
 * reference in fewer than 80% of its cells is a mistake, and is added again as a negative 20 times, so the next round
 * cannot ignore it; an icon that agrees more is a look-alike of the reference, the answer, and is left alone. Rounds
 * stop as soon as at most one icon is flagged, after 6 rounds at most. With the tracked images one mining round is
 * enough: round 0 flags 19 icons and mines 18, round 1 flags only the logo.
 *
 * <h2>Why this is enough, and its limits</h2>
 *
 * <ul>
 *   <li>The scene is used both to train (as negatives) and to search. That is the task: find one logo in this
 *       scene, not in scenes never seen. The logo itself is never labelled from the scene; it is found because it
 *       resembles the augmented reference.</li>
 *   <li>A linear model over cells is sensitive to where the strokes fall. The box normalization (center and scale)
 *       makes this work for an upright logo; a logo rotated well beyond the augmentation range, mirrored or cut by
 *       another icon would need more augmentation or more features.</li>
 *   <li>The 80% agreement rule is what protects the answer during mining. If the logo in a new scene were drawn very
 *       differently from {@code logo.png}, mining could turn it into a negative; the model test catches that.</li>
 * </ul>
 *
 * <h2>Reproducing and checking</h2>
 *
 * <p>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.LogoFinderSceneArtifacts} transforms the scene into
 * {@code ICONS.TXT}, and {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinderLogoArtifacts} transforms
 * the reference image into {@code LOGO.TXT}. Both files are maintained in test resources and are consumed by the
 * training pipeline. {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinderArtifacts} then runs the whole
 * pipeline and writes
 * {@code LOGO.JDM1}, {@code ICONS.TXT}, {@code LOGO.TXT}, {@code ICONS.BIN} and {@code SCENE.565} (the scene shrunk to
 * the panel by {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.SceneThumbnail}). Training is deterministic
 * (seed 42), so a rerun reproduces the tracked files. {@code LogoFinderModelTest} replays the board's search over the
 * tracked files with the quantized inference and requires exactly one match, at scene pixel (1186, 613), and checks
 * that {@code ICONS.BIN} and {@code SCENE.565} are exactly what the converters make from {@code ICONS.TXT} and
 * {@code ai/dm/logofinder/scene.jpg}.
 */
package io.github.jabrena.juno.usecases.ai.dm.logofinder;
