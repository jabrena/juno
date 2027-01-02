/**
 * The renderers the game's views share, gathered in one {@link io.github.jabrena.juno.usecases.ai.dm.runner.view.draw.Stage}:
 * the palette for the part of the day, the scenery, the robot and obstacle sprites, and the text overlays. The panel
 * has no frame buffer, so each renderer remembers what it last drew and repaints only what moved.
 *
 * @since 0.3.0
 */
package io.github.jabrena.juno.usecases.ai.dm.runner.view.draw;
