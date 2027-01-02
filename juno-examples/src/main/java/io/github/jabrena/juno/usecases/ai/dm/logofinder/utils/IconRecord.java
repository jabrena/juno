package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

/**
 * One icon of the catalog: its center in scene pixels and its 0/1 grid cells, row by row.
 *
 * @since 0.3.0
 */
public record IconRecord(int x, int y, int[] cells) {
}
