package io.github.jabrena.juno.usecases.ai.dm.logofinder;

sealed interface SearchResult permits Found, NoLogoFound {
}
