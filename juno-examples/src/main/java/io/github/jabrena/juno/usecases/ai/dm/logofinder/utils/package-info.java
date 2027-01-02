/**
 * Host-side utilities for preparing the Logo Finder resources.
 *
 * <p>To convert the readable icon catalog into the binary resource linked by the board, run:
 *
 * <pre>{@code
 * ./mvnw -f juno-examples/pom.xml compile
 * java -cp juno-examples/target/classes \
 *   io.github.jabrena.juno.usecases.ai.dm.logofinder.utils.IconCatalogConverter \
 *   juno-examples/src/main/resources/ai/dm/logofinder/ICONS.TXT \
 *   juno-examples/src/main/resources/ai/dm/logofinder/ICONS.BIN
 * }</pre>
 *
 * <p>{@code ICONS.TXT} is intentionally human-readable: its scene dimensions, icon centers and 24x24 grids can
 * be inspected or edited before {@link IconCatalogConverter} writes the compact {@code ICONS.BIN} representation.
 *
 * @since 0.3.0
 */
package io.github.jabrena.juno.usecases.ai.dm.logofinder.utils;
