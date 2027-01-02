package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

/**
 * The ids the logo-finder views are registered under, so a view can ask for another without referencing it.
 *
 * @since 0.3.0
 */
public final class LogoFinderViews {
    /** The Typesafe logo the search looks for; a press, or 5 s, goes on to {@link #JAVA}. */
    public static final int LOGO = 0;
    /** The Java logo for 3 s; then, or on a press, {@link #START}. */
    public static final int JAVA = 1;
    /** The scene and a prompt, after preparing the search the first time; a press runs the search. */
    public static final int START = 2;
    /** The icon the model picked and the search time; a press goes back to {@link #START}. */
    public static final int RESULT = 3;

    private LogoFinderViews() {
    }
}
