/**
 * The machine player: the feature encoder that describes a frame of the game to the JDM1 decision model, and the
 * player that asks the linked {@code RUNNER.JDM1} whether to press. It reads the game's model the way a player sees
 * the screen; the game itself never depends on this package. The training that writes {@code RUNNER.JDM1} lives
 * beside it in the test sources.
 *
 * @since 0.3.0
 */
package io.github.jabrena.juno.usecases.ai.dm.runner.ai;
