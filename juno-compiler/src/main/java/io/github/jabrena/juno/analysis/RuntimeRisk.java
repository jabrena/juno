package io.github.jabrena.juno.analysis;

import io.github.jabrena.juno.classfile.MethodRef;

/**
 * One stable, machine-readable runtime-risk finding.
 *
 * @since 0.1.0
 */
public record RuntimeRisk(String code, RiskSeverity severity, MethodRef method, String message) {
}
