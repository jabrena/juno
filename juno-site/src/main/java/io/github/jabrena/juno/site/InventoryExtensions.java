package io.github.jabrena.juno.site;

import io.quarkus.qute.TemplateExtension;

/**
 * Template helpers for the class names and page paths in {@code data/inventory.yml}.
 *
 * @since 0.3.0
 */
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

    /** A site path without its section, because {@code site.url} would encode the {@code #} and break the link. */
    public static String pagePath(String path) {
        int section = path.indexOf('#');
        return section < 0 ? path : path.substring(0, section);
    }

    /** The section of a site path, from its {@code #} on, or an empty string. */
    public static String pageSection(String path) {
        return path.substring(pagePath(path).length());
    }

    /** The class's source on GitHub, or an empty string for a JDK class, which has no source in juno-api. */
    public static String sourceUrl(String className) {
        if (className.startsWith("java.") || className.startsWith("com.")) {
            return "";
        }
        return SOURCES + className.replace('.', '/') + ".java";
    }
}
