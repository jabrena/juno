package io.github.jabrena.juno.maven;

/**
 * Runs external commands; tests substitute a fake so no real process (or board) is ever touched.
 *
 * @since 0.1.0
 */
interface CommandExecutor {
    CommandResult execute(Command command);
}
