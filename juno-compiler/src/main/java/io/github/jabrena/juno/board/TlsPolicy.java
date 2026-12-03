package io.github.jabrena.juno.board;

import io.github.jabrena.juno.CompileException;

import java.util.Locale;

/** Compiler policy selected for HTTPS/TLS analysis. Phase 2A reports the policy; later phases enforce it. */
public enum TlsPolicy {
    DEFAULT("default"),
    AUDIT("audit"),
    HTTPS_ONLY("https-only"),
    STRICT_TLS("strict-tls");

    private final String id;

    TlsPolicy(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static TlsPolicy fromId(String id) {
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        for (TlsPolicy policy : values()) {
            if (policy.id.equals(normalized)) {
                return policy;
            }
        }
        throw new CompileException("Unknown TLS policy '" + id + "'; supported policies are default, audit, https-only, strict-tls");
    }
}
