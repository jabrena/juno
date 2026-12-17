package io.github.jabrena.juno.usecases.ai.dm.logofinder.view;

/** The ids the logo-finder views are registered under, so a view can ask for another without referencing it. */
public final class LogoFinderViews {
    /** The bare scene and a prompt; a press runs the search. */
    public static final int START = 0;
    /** The icon the model picked and the search time; a press goes back to {@link #START}. */
    public static final int RESULT = 1;

    private LogoFinderViews() {
    }
}
