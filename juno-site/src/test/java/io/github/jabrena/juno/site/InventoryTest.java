package io.github.jabrena.juno.site;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps {@code data/inventory.yml} in step with juno-api and with the site's own pages. */
@QuarkusTest
class InventoryTest {

    private static final Path API = Path.of("../juno-api/src/main/java/io/github/jabrena/juno");
    private static final Path INVENTORY = Path.of("src/main/resources/data/inventory.yml");
    /** Packages the inventory leaves out on purpose. */
    private static final List<String> NOT_LISTED = List.of("robotics.navigation.", "robotics.cv.");
    private static final Set<String> BOARDS = Set.of("CoreP4X", "Chain Captain", "T-Display-S3", "Cardputer",
            "ESP32-CAM", "Portenta H7", "Nano ESP32", "UNO Q", "UNO R4 WiFi", "UNO R3", "Pico 2 W");

    @Test
    void pageRendersTheRowsAndIsInTheMainNavigation() {
        RestAssured.given().when().get("/inventory/").then().statusCode(200)
                .body(containsString("Ultrasonic Ranger"))
                .body(containsString("hardware/device/kasa/KasaSmartPlug.java"))
                .body(containsString("<code>HttpClient</code>"));
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(containsString("/inventory\""));
        RestAssured.given().when().get("/inventory.js").then().statusCode(200);
    }

    @Test
    void everyPublicApiClassIsListedAndEveryListedClassExists() throws IOException {
        Set<String> listed = new TreeSet<>(values("classes"));
        listed.addAll(values("related"));
        listed.removeIf(name -> name.startsWith("java.") || name.startsWith("com."));

        assertEquals(publicApiClasses(), listed, "data/inventory.yml and juno-api differ");
    }

    @Test
    void everyLinkedPageExists() throws IOException {
        for (String path : values("path")) {
            String[] parts = path.split("#");
            String page = RestAssured.given().when().get("/" + parts[0] + "/").then().statusCode(200)
                    .extract().asString();
            if (parts.length > 1) {
                assertTrue(page.contains("id=\"" + parts[1] + "\""), "no such section: " + path);
            }
        }
    }

    @Test
    void linksToASectionKeepTheirFragment() throws IOException {
        String inventory = RestAssured.given().when().get("/inventory/").then().statusCode(200).extract().asString();

        assertFalse(inventory.contains("%23"), "a section's # was encoded into the page's address");
        for (String path : values("path")) {
            if (path.contains("#")) {
                assertTrue(inventory.contains(path + "\""), "no link to " + path);
            }
        }
    }

    @Test
    void everyBoardNameIsKnown() throws IOException {
        Set<String> used = values("boards").stream().map(name -> name.replace(" (add-on)", ""))
                .collect(Collectors.toSet());

        assertEquals(BOARDS, used);
    }

    /** The non-empty strings of one key, over every entry; each key's value is on its own line. */
    private static Set<String> values(String key) throws IOException {
        List<String> lines = Files.readAllLines(INVENTORY);
        Pattern quoted = Pattern.compile("\"([^\"]+)\"");
        return lines.stream().filter(line -> line.startsWith("    " + key + ": "))
                .flatMap(line -> quoted.matcher(line).results()).map(match -> match.group(1))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> publicApiClasses() throws IOException {
        Set<String> classes = new TreeSet<>();
        for (String root : List.of("ai", "annotations", "hardware", "remote", "robotics", "util")) {
            try (Stream<Path> files = Files.walk(API.resolve(root))) {
                for (Path file : files.filter(InventoryTest::isApiSource).toList()) {
                    if (Files.readAllLines(file).stream().anyMatch(line -> line.startsWith("public "))) {
                        String name = API.relativize(file).toString().replace(file.getFileSystem().getSeparator(), ".");
                        if (NOT_LISTED.stream().noneMatch(name::startsWith)) {
                            classes.add(name.substring(0, name.length() - ".java".length()));
                        }
                    }
                }
            }
        }
        return classes;
    }

    private static boolean isApiSource(Path file) {
        String name = file.toString();
        return name.endsWith(".java") && !name.endsWith("package-info.java")
                && !file.getParent().endsWith("internal");
    }
}
