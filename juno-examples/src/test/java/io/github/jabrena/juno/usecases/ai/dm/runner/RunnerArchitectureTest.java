package io.github.jabrena.juno.usecases.ai.dm.runner;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Juno Run is the game plus a machine player: {@code ai} reads the game's model, and only the views that offer and
 * run the machine know about it, so the game plays the same with no model linked.
 */
class RunnerArchitectureTest {
    private static final String RUNNER = "io.github.jabrena.juno.usecases.ai.dm.runner";

    @Test
    @DisplayName("The game's model and services never depend on the machine player")
    void shouldKeepTheGameFreeOfTheMachinePlayer() {
        JavaClasses runner = new ClassFileImporter().importPath(Path.of("target/classes"));

        noClasses().that().resideInAnyPackage(RUNNER + ".model..", RUNNER + ".service..")
                .should().dependOnClassesThat().resideInAPackage(RUNNER + ".ai..")
                .because("the game must play the same whether or not a JDM1 model is linked")
                .check(runner);
    }
}
