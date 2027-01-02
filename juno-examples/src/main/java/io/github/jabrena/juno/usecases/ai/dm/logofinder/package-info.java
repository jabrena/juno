/**
 * Logo finder: a JDM1 decision model searches a crowded icon scene for one logo on the LILYGO T-Display-S3, splitting
 * the icons over a structured task scope, then draws the scene and marks where the logo is.
 *
 * <p>The model and the run-length scene are prepared on the host (see the test package
 * {@code io.github.jabrena.juno.usecases.ai.dm.logofinder}); the board finds the icons in the scene and runs the
 * search. This page follows one run
 * of {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.LogoFinder} on the board.
 *
 * <h2>What the board links</h2>
 *
 * <ul>
 *   <li>{@code ai/dm/logofinder/LOGO.JDM1}: the model, linked with {@code -Djuno.dm.model}. It has two actions,
 *       {@code 0} ("other icon") and {@code 1} ("logo"), and 576 features, one per cell of a 24x24 grid.</li>
 *   <li>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.model.SceneImage}: the scene at full resolution
 *       (1671x941) as pink-or-black run lengths, about 113 KB split over constant tables that stay in flash.</li>
 * </ul>
 *
 * <p>The host still writes {@code ICONS.BIN} and {@code SCENE.565}, for training and for a test: the board's own
 * catalog must equal {@code ICONS.BIN} byte for byte.
 *
 * <h2>Startup</h2>
 *
 * <ol>
 *   <li>The start view draws the scene, then the footer reads "Loading JDM1 model..." while
 *       {@code MCU.getDecisionModel().begin()} loads the linked {@code LOGO.JDM1}.</li>
 *   <li>The footer reads "Extracting icons from the scene..." while
 *       {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconExtractor} reads the scene's runs row by row,
 *       joins runs at most 3 pixels apart into icons with a union-find, keeps the icons 12 to 70 pixels on a side,
 *       and samples each into its 24x24 grid. The extraction starts on a virtual thread at boot, while the opening
 *       views show, and runs on {@link java.util.concurrent.StructuredTaskScope} subtasks: one labels the scene, so
 *       its tables are garbage once it ends, then four sample slices of the icons on both cores, decoding only the
 *       span of each row an icon covers. The 110 KB catalog goes to PSRAM through
 *       {@code ExternalMemory.newByteArray}, so the arena only holds the labeling tables while they are needed,
 *       hence {@code -Djuno.Xmx=192k}.</li>
 *   <li>The footer then gives how many icons were found and how long it took.</li>
 *   <li>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.model.LogoSearch} allocates its per-slice buffers: one
 *       {@code int[576]} feature buffer and one result slot per subtask.</li>
 * </ol>
 *
 * <h2>The loop: show, wait, search, mark</h2>
 *
 * <ol>
 *   <li><b>Show.</b> {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.view.SceneView#draw SceneView.draw} reads
 *       the scene's runs and OR-s every scene row into the panel row it falls on (302x170), then fills each span of
 *       ink with one {@code fillRect}, so the black background costs nothing.</li>
 *   <li><b>Wait.</b> Presses made earlier are discarded, then both buttons are polled every 20 ms until one is
 *       pressed.</li>
 *   <li><b>Search.</b> The footer reads "Searching with JDM1...", and the search below runs until it finds the logo,
 *       at most 5 times.</li>
 *   <li><b>Mark.</b> The panel shows the grid of the icon the model picked, enlarged in the corner away from it, and the
 *       footer reads "Found in N ms. Press to reset". While the board waits for the next press, a box and two circles
 *       around the logo blink between bright and dim cyan every 400 ms. Scene pixels map to the panel by the drawn
 *       scene's scale: {@code x = left + sceneX * drawnWidth / sceneWidth}, and likewise for {@code y}.</li>
 *   <li><b>Reset.</b> The next press goes back to step 1: the bare scene again.</li>
 * </ol>
 *
 * <h2>The search</h2>
 *
 * <p>{@link io.github.jabrena.juno.usecases.ai.dm.logofinder.model.LogoSearch#parallel LogoSearch.parallel} splits the 1,454 icons
 * into 4 equal slices ({@code slice * count / 4} up to {@code (slice + 1) * count / 4}) and opens a
 * {@link java.util.concurrent.StructuredTaskScope} with the {@code anySuccessfulOrThrow} policy. Each subtask scans
 * its slice until it finds a logo:
 *
 * <ol>
 *   <li>unpacks the icon's 576 bits into its own {@code int[576]} with
 *       {@link io.github.jabrena.juno.usecases.ai.dm.logofinder.model.IconCatalog#features IconCatalog.features}: 1 for ink,
 *       0 for background;</li>
 *   <li>calls {@code model.evaluate(features, {0, 1})}. For each of the two actions the board's engine computes
 *       {@code bias + sum(weight[i] * scale * feature[i])} over the cells that are ink, with the INT8 weights and the
 *       per-action scale of the model, and returns the action with the higher score;</li>
 *   <li>when the answer is {@code 1} ("logo"), returns the icon immediately.</li>
 * </ol>
 *
 * <p>Each subtask writes only its own feature buffer, and the model is only read, so the subtasks share nothing they
 * write and need no locks. A subtask throws when its slice has no logo; the first subtask that finds one completes the
 * joiner, returns its icon index and cancels its siblings. A good model gives one successful result.
 *
 * <h2>Performance</h2>
 *
 * <p>One search takes about 410 ms: 1,454 icons, each 576 bits unpacked and scored against two actions, about 280 us
 * per icon. The 4 subtasks can now stop the other slices when one finds the logo, although they do not make the model
 * evaluation itself faster today: the generated code calls
 * {@code model.evaluate} while holding the runtime lock that the ESP32-S3's two cores share, so the subtasks take
 * turns, and the turn-taking costs a few percent. The S3 has two cores, so even without that lock 4 subtasks could
 * at best halve the time.
 *
 * <h2>Memory</h2>
 *
 * <p>The catalog, the labeling buffers, the row buffer and the feature buffers are allocated once at startup. Each search
 * still allocates a little: the structured scope and its 4 subtasks, and the footer text with the time. The runtime
 * collects that garbage, and a search happens only on a button press.
 *
 * @since 0.3.0
 */
package io.github.jabrena.juno.usecases.ai.dm.logofinder;
