package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;

/** One icon of the catalog: its center in scene pixels and its 0/1 grid cells, row by row. */
public record IconRecord(int x, int y, int[] cells) {
}
