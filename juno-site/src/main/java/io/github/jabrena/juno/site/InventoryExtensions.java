package io.github.jabrena.juno.site;

import io.quarkus.qute.TemplateExtension;

/** Template helpers for the class names in {@code data/inventory.yml}. */
@TemplateExtension
public final class InventoryExtensions {

    private static final String SOURCES =
            "https://github.com/jabrena/juno/blob/main/juno-api/src/main/java/io/github/jabrena/juno/";

    private InventoryExtensions() {
    }

    /** The class name without its package, e.g. {@code Gpio} for {@code hardware.gpio.Gpio}. */
    public static String simpleName(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }

    /** The class's source on GitHub, or an empty string for a JDK class, which has no source in juno-api. */
    public static String sourceUrl(String className) {
        if (className.startsWith("java.") || className.startsWith("com.")) {
            return "";
        }
        return SOURCES + className.replace('.', '/') + ".java";
    }
}
