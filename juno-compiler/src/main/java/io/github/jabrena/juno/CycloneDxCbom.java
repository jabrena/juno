package io.github.jabrena.juno;

import io.github.jabrena.juno.board.TlsCapabilities;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A deterministic CycloneDX 1.6 CBOM view of one compilation's reachable network security operations.
 *
 * @since 0.3.0
 */
public final class CycloneDxCbom {
    private final String json;

    public CycloneDxCbom(CompilationReport report) {
        this.json = render(report);
    }

    /** The versioned CycloneDX-compatible JSON document. */
    public String json() {
        return json;
    }

    private String render(CompilationReport report) {
        HttpReachability reachability = report.httpReachability();
        List<String> components = new ArrayList<>();
        if (reachability.usesHttp()) {
            components.add(component("juno:transport:http", "Plain HTTP transport", "library", List.of(
                    property("juno.security.scheme", "http"),
                    property("juno.evidence", "reachable-linker-operation"))));
        }
        if (reachability.schemes().contains(HttpReachability.Scheme.UNKNOWN)) {
            components.add(component("juno:transport:unknown", "Runtime-selected HTTP scheme", "library", List.of(
                    property("juno.security.scheme", "unknown"),
                    property("juno.evidence", "runtime-generated-uri"))));
        }
        if (reachability.usesHttps()) {
            TlsCapabilities capabilities = report.tlsCapabilities();
            List<String> properties = new ArrayList<>();
            properties.add(property("juno.security.scheme", "https"));
            properties.add(property("juno.evidence", "reachable-linker-operation"));
            properties.add(property("juno.tls.minimum-version", capabilities.minimumVersion().name().toLowerCase(Locale.ROOT)));
            properties.add(property("juno.tls.maximum-version", capabilities.maximumVersion().name().toLowerCase(Locale.ROOT)));
            properties.add(property("juno.tls.implementation", capabilities.implementation()));
            properties.add(property("juno.tls.trust-source", reachability.features().contains(
                    HttpReachability.Feature.CUSTOM_TRUST) ? "program-supplied-trust-anchor" : capabilities.trustAnchors().name().toLowerCase(Locale.ROOT)));
            properties.add(property("juno.tls.root-bundle-hash", reachability.features().contains(
                    HttpReachability.Feature.CUSTOM_TRUST) ? "unknown" : capabilities.trustBundleHash()));
            properties.add(property("juno.tls.certificate-chain-validation", capabilities.certificateChainValidation().name().toLowerCase(Locale.ROOT)));
            properties.add(property("juno.tls.certificate-date-validation", capabilities.certificateValidityDates().name().toLowerCase(Locale.ROOT)));
            properties.add(property("juno.tls.hostname-verification", capabilities.hostnameVerification().name().toLowerCase(Locale.ROOT)));
            properties.add(property("juno.tls.client-certificates", capabilities.clientCertificates().name().toLowerCase(Locale.ROOT)));
            properties.add(property("juno.tls.trust-bundle-identity", capabilities.trustBundleIdentity()));
            properties.add(property("juno.tls.evidence", "compiler-board-capability-model"));
            for (HttpReachability.Feature feature : HttpReachability.Feature.values()) {
                if (reachability.features().contains(feature)) {
                    properties.add(property("juno.http.feature",
                            feature.name().toLowerCase(Locale.ROOT).replace('_', '-')));
                }
            }
            components.add(component("juno:transport:https", "HTTPS transport", "cryptographic-asset", properties));
        }

        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"bomFormat\": \"CycloneDX\",\n");
        json.append("  \"specVersion\": \"1.6\",\n");
        json.append("  \"version\": 1,\n");
        json.append("  \"metadata\": {\n");
        json.append("    \"component\": {");
        json.append("\"type\": \"application\", ");
        json.append("\"bom-ref\": \"juno:program\", ");
        json.append("\"name\": \"").append(escape(report.entryPoint().displayName())).append("\"},\n");
        json.append("    \"properties\": [\n");
        json.append("      ").append(property("juno.board", report.board().displayName())).append(',').append('\n');
        json.append("      ").append(property("juno.tls.policy", report.tlsPolicy().id())).append(',').append('\n');
        json.append("      ").append(property("juno.tls.findings", report.tlsPolicyEvaluation().findings().toString())).append('\n');
        json.append("    ]\n");
        json.append("  },\n");
        json.append("  \"components\": [\n");
        for (int index = 0; index < components.size(); index++) {
            json.append("    ").append(components.get(index));
            if (index + 1 < components.size()) {
                json.append(',');
            }
            json.append('\n');
        }
        json.append("  ]\n");
        json.append('}');
        return json.toString();
    }

    private String component(String bomRef, String name, String type, List<String> properties) {
        StringBuilder json = new StringBuilder("{\"type\": \"");
        json.append(type).append("\", \"bom-ref\": \"").append(escape(bomRef));
        json.append("\", \"name\": \"").append(escape(name)).append("\", \"properties\": [\n");
        for (int index = 0; index < properties.size(); index++) {
            json.append("        ").append(properties.get(index));
            if (index + 1 < properties.size()) {
                json.append(',');
            }
            json.append('\n');
        }
        return json.append("      ]\n    }").toString();
    }

    private String property(String name, String value) {
        return "{\"name\": \"" + escape(name) + "\", \"value\": \"" + escape(value) + "\"}";
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "\\r").replace("\n", "\\n");
    }
}
