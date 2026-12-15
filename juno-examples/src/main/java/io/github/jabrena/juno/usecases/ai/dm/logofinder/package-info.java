/**
 * Logo finder: a JEV1 decision model searches a crowded icon scene for one logo on the LILYGO T-Display-S3, splitting
 * the icons over a structured task scope, then draws the scene and marks where the logo is.
 *
 * <p>The model and the data are prepared on the host (see the test package
 * {@code io.github.jabrena.juno.usecases.ai.dm.logofinder}); the board only runs the search. This page follows one run
 * of {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinder} on the board.
 *
 * <h2>What the board links</h2>
 *
 * <ul>
 *   <li>{@code ai/dm/logofinder/LOGO.JEV}: the model, linked with {@code -Djuno.dm.model}. It has two actions,
 *       {@code 0} ("other icon") and {@code 1} ("logo"), and 576 features, one per cell of a 24x24 grid.</li>
 *   <li>{@code ai/dm/logofinder/ICONS.BIN}: every icon of the scene (1,481), already reduced to its 24x24 grid: per
 *       icon its center in scene pixels (two u16) and its 576 cells packed one bit each, 76 bytes in all.</li>
 *   <li>{@code ai/dm/logofinder/SCENE.565}: the scene shrunk to 302x170 in RGB565, only to be shown.</li>
 * </ul>
 *
 * <p>The board never looks at the scene's pixels to search: the icons were found and turned into features on the host.
 * The search is "ask the model about every icon".
 *
 * <h2>Startup</h2>
 *
 * <ol>
 *   <li>Serial starts at 115200 baud, and the board waits 2 s so the monitor can attach.</li>
 *   <li>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.IconCatalog#load IconCatalog.load} reads the whole of
 *       {@code ICONS.BIN} (112 KB) into one {@code byte[]} in the arena, which is why the build passes
 *       {@code -Djuno.Xmx=144k}. A linked resource is a stream with a single read position, so it is read once,
 *       here, and not by the search subtasks.</li>
 *   <li>{@code MCU.getDecisionModel().begin()} loads the linked {@code LOGO.JEV}.</li>
 *   <li>If the catalog or the model is missing, the board prints why on serial every 5 s and goes no further.</li>
 *   <li>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoSearch} allocates its per-slice buffers: one
 *       {@code int[576]} feature buffer and one result slot per subtask.</li>
 * </ol>
 *
 * <h2>The loop: show, wait, search, mark</h2>
 *
 * <ol>
 *   <li><b>Show.</b> {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.SceneView#draw SceneView.draw} streams
 *       {@code SCENE.565} onto the panel one row at a time through a 640-byte row buffer, turning each run of
 *       one color into a single {@code fillRect}, so the black background costs little. The footer reads "Press a
 *       button to find the logo".</li>
 *   <li><b>Wait.</b> Presses made earlier are discarded, then both buttons are polled every 20 ms until one is
 *       pressed.</li>
 *   <li><b>Search.</b> The footer reads "Searching with JEV...", and the search below runs 5 times so its average
 *       time can be reported.</li>
 *   <li><b>Mark.</b> The panel shows the grid of the icon the model picked, enlarged in the corner away from it, and the
 *       footer reads "Found in N ms. Press to reset". While the board waits for the next press, a box and two circles
 *       around the logo blink between bright and dim cyan every 400 ms. Scene pixels map to the panel by the thumbnail's
 *       scale: {@code x = left + sceneX * thumbnailWidth / sceneWidth}, and likewise for {@code y}.</li>
 *   <li><b>Reset.</b> The next press goes back to step 1: the bare scene again.</li>
 * </ol>
 *
 * <h2>The search</h2>
 *
 * <p>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoSearch#parallel LogoSearch.parallel} splits the 1,481 icons
 * into 4 equal slices ({@code slice * count / 4} up to {@code (slice + 1) * count / 4}) and opens a
 * {@link java.util.concurrent.StructuredTaskScope} that forks one subtask per slice and joins them all before the
 * scope closes. Each subtask, for each icon of its slice:
 *
 * <ol>
 *   <li>unpacks the icon's 576 bits into its own {@code int[576]} with
 *       {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.IconCatalog#features IconCatalog.features}: 1 for ink,
 *       0 for background;</li>
 *   <li>calls {@code model.evaluate(features, {0, 1})}. For each of the two actions the board's engine computes
 *       {@code bias + sum(weight[i] * scale * feature[i])} over the cells that are ink, with the INT8 weights and the
 *       per-action scale of the model, and returns the action with the higher score;</li>
 *   <li>when the answer is {@code 1} ("logo"), records the icon: the first one in the slice, and how many.</li>
 * </ol>
 *
 * <p>Each subtask writes only its own feature buffer and result slot, and the model is only read, so the subtasks
 * share nothing they write and need no locks. The owner reads the slots only after {@code join}, which the structured
 * scope guarantees happens after every subtask has finished. It then returns the first icon found, in slice order, and
 * counts the matches over all slices: a good model gives exactly one.
 *
 * <h2>What the board reports</h2>
 *
 * <pre>
 * scene shown: press a button to search
 * icons: 1481, grid 24x24
 * structured scope: icon 965 (1 match), 409987 us per search
 * logo at scene pixel 1186,613
 * </pre>
 *
 * <h2>Performance</h2>
 *
 * <p>One search takes about 410 ms: 1,481 icons, each 576 bits unpacked and scored against two actions, about 280 us
 * per icon. The 4 subtasks do not make it faster than one thread today: the generated code calls
 * {@code model.evaluate} while holding the runtime lock that the ESP32-S3's two cores share, so the subtasks take
 * turns, and the turn-taking costs a few percent. The S3 has two cores, so even without that lock 4 subtasks could
 * at best halve the time.
 *
 * <h2>Memory</h2>
 *
 * <p>The catalog, the row buffer, the feature buffers and the result slots are allocated once at startup. Each search
 * still allocates a little: the structured scope and its 4 subtasks, and the footer text with the time. The runtime
 * collects that garbage, and a search happens only on a button press.
 */
package io.github.jabrena.juno.usecases.ai.dm.logofinder;
