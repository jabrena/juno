package io.github.jabrena.juno.site;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.RestAssured;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

@QuarkusTest
class JunoSiteTest {

    @Test
    void homeRendersHero() {
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(containsString("Java, compiled straight to the board"))
                .body(containsString("Get started"));
    }

    @Test
    void homeUsesJunoPhotoAsHeroBackground() {
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(containsString("juno-hero"))
                .body(containsString("images/juno.png"));
    }

    @Test
    void docsPagesHaveOnlyTheTopNavigation() {
        RestAssured.given().when().get("/apis/").then().statusCode(200)
                .body(containsString("juno-topbar"))
                .body(containsString("juno-footer"))
                .body(not(containsString("sidebar main")));
    }

    @Test
    void homeHasNoSecondaryNavigation() {
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(not(containsString("juno-subnav")));
    }

    @Test
    void featuresSectionListsItsPagesInSecondaryNavigation() {
        RestAssured.given().when().get("/features/memory-model/").then().statusCode(200)
                .body(containsString("juno-subnav"))
                .body(containsString("JLS 17 Conformance"))
                .body(containsString("Java subset"));
    }

    @Test
    void gettingStartedPageRenders() {
        RestAssured.given().when().get("/getting-started/").then().statusCode(200)
                .body(containsString("Install the prerequisites"))
                .body(containsString("href=\"create-your-first-project\""))
                .body(not(containsString("juno:flash")))
                .body(not(containsString("Explore the project")));
    }

    @Test
    void boardFeaturesPageRendersInFeaturesSection() {
        RestAssured.given().when().get("/features/board-features/").then().statusCode(200)
                .body(containsString("Infrared link to LEGO RCX"))
                .body(containsString("juno-subnav"));
    }

    @Test
    void javaSubsetPageRendersInFeaturesSection() {
        RestAssured.given().when().get("/features/java-subset/").then().statusCode(200)
                .body(containsString("Program entry points"))
                .body(containsString("juno-subnav"));
    }

    @Test
    void featuresPageRenders() {
        RestAssured.given().when().get("/features/").then().statusCode(200);
    }

    @Test
    void mavenPluginPagePreservesLiteralMavenProperties() {
        RestAssured.given().when().get("/features/juno-maven-plugin/").then().statusCode(200)
                .body(containsString("${project.version}"));
    }

    @Test
    void boardsSectionListsBoardFamiliesInSecondaryNavigation() {
        RestAssured.given().when().get("/boards/arduino/arduino-portenta-h7/").then().statusCode(200)
                .body(containsString("juno-subnav"))
                .body(containsString("/boards/esp32\""))
                .body(containsString("/boards/arduino\""))
                .body(containsString("/boards/others\""))
                .body(not(containsString("Clock &amp; Delay")));
    }

    @Test
    void boardPageMarksItsFamilyInSecondaryNavigation() {
        RestAssured.given().when().get("/boards/esp32/m5stack-chain-captain/").then().statusCode(200)
                .body(containsString("<a class=\"active\" href=\"/boards/esp32\">ESP32 boards</a>"))
                .body(not(containsString("<a class=\"active\" href=\"/boards\">Overview</a>")));
    }

    @Test
    void unoQPageSaysWhatTheBoardSupportsAndIsListedWithItsFamily() {
        RestAssured.given().when().get("/boards/arduino/arduino-uno-q/").then().statusCode(200)
                .body(containsString("arduino:zephyr:unoq:link_mode=static"))
                .body(containsString("arduino-uno-q.png"));
        RestAssured.given().when().get("/boards/arduino/").then().statusCode(200)
                .body(containsString("arduino-uno-q"));
    }

    @Test
    void coreP4xPageExplainsItsWifiAddOnAndIsListedWithItsFamily() {
        RestAssured.given().when().get("/boards/esp32/m5stack-core-p4x/").then().statusCode(200)
                .body(containsString("m5stack:esp32:m5stack_corep4x"))
                .body(containsString("id=\"wi-fi-with-the-stamp-addon-c6\""))
                .body(containsString("id=\"a-bluetooth-le-joystick\""));
        RestAssured.given().when().get("/boards/esp32/").then().statusCode(200)
                .body(containsString("m5stack-core-p4x"));
    }

    @Test
    void boardFamilyPageLinksItsBoards() {
        RestAssured.given().when().get("/boards/esp32/").then().statusCode(200)
                .body(containsString("Hardware at a glance"))
                .body(containsString("m5stack-chain-captain"))
                .body(containsString("ai-thinker-esp32-cam"));
    }

    @Test
    void boardsOverviewComparesEveryBoard() {
        RestAssured.given().when().get("/boards/").then().statusCode(200)
                .body(containsString("Boards supported"))
                .body(not(containsString("juno-020-boards-supported.png")))
                .body(containsString("src=\"../images/boards/arduino-uno-r3.png\""))
                .body(containsString("src=\"../images/boards/m5stack-core-p4x.png\""))
                .body(containsString("arduino-uno-r3"))
                .body(containsString("m5stack-cardputer"))
                .body(containsString("juno-subnav"));
    }

    @Test
    void createYourFirstProjectPageExplainsArchetypeAndPlugin() {
        RestAssured.given().when().get("/getting-started/create-your-first-project/").then().statusCode(200)
                .body(containsString("mvn archetype:generate"))
                .body(containsString("juno-bom"))
                .body(containsString("junoVersion"))
                .body(containsString("mainClass"))
                .body(containsString("juno:flash"))
                .body(not(containsString("git submodule add")))
                .body(not(containsString("--recursive")));
    }

    @Test
    void thirdPartiesSectionListsShieldsGroveAndLego() {
        RestAssured.given().when().get("/third-parties/").then().statusCode(200)
                .body(containsString("juno-subnav"))
                .body(containsString("Arduino Shields"))
                .body(containsString("/third-parties/grove-system"))
                .body(containsString("/third-parties/lego-ecosystem"));
    }

    @Test
    void shieldsPageListsEveryShield() {
        RestAssured.given().when().get("/third-parties/arduino-shields/").then().statusCode(200)
                .body(containsString("TFT Touch Shield"))
                .body(containsString("PCA9685 PWM and Servo Shield"));
        RestAssured.given().when().get("/third-parties/grove-system/").then().statusCode(200)
                .body(containsString("Nano Connector Carrier"));
    }

    @Test
    void apisSectionListsHardwareApisInSecondaryNavigation() {
        RestAssured.given().when().get("/apis/").then().statusCode(200)
                .body(containsString("juno-subnav"))
                .body(containsString("Observability"))
                .body(containsString("SD Card"))
                .body(containsString("Secrets"))
                .body(containsString("Internet"))
                .body(containsString("Utils"))
                .body(containsString("Hardware"))
                .body(containsString("href=\"/apis/observability\""))
                .body(containsString("href=\"/apis/secrets\""))
                .body(containsString("juno-topnav-children"));
    }

    @Test
    void timePageRendersInApisSection() {
        RestAssured.given().when().get("/apis/internet/time/").then().statusCode(200)
                .body(containsString("LocalDateTime.now()"))
                .body(containsString("juno-subnav"));
    }

    @Test
    void mvcPageRendersInApisSection() {
        RestAssured.given().when().get("/apis/utils/mvc/").then().statusCode(200)
                .body(containsString("ViewRouter"))
                .body(containsString("juno-subnav"));
    }

    @Test
    void gpioPageShowsBlink() {
        RestAssured.given().when().get("/apis/hardware/gpio/").then().statusCode(200)
                .body(containsString("public class Blink"))
                .body(containsString("juno-subnav"));
    }

    @Test
    void homeHasHamburgerMenuForMobileNavigation() {
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(containsString("juno-menu-toggle"))
                .body(containsString("aria-controls=\"juno-topnav\""));
    }

    @Test
    void homeSecondCarouselIncludesNewHardwareImages() {
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(containsString("images/grove/grove-bmi088.jpg"))
                .body(containsString("images/grove/grove-ultrasonic-ranger.png"))
                .body(containsString("images/grove/grove-oled-ssd1315.jpg"))
                .body(containsString("images/motors/l298n-driver.png"))
                .body(containsString("images/motors/tt-gear-motor.jpeg"))
                .body(containsString("images/boards/m5stack-stamp-addon-c6.png"))
                .body(containsString("images/bt/vr-park.png"))
                .body(containsString("BMI088 IMU"))
                .body(containsString("L298N driver"))
                .body(containsString("TT gear motor"));
    }

    @Test
    void homeShufflesBothCarousels() {
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(containsString("querySelectorAll('.juno-boards-track, .juno-eco-track')"));
    }

    @Test
    void blogIsInMainNavigation() {
        RestAssured.given().when().get("/").then().statusCode(200)
                .body(containsString("Blog"));
    }

    @Test
    void blogPageListsFiveArticlesPerPageWithoutImagesOrProjects() {
        RestAssured.given().when().get("/blog/").then().statusCode(200)
                .body(containsString("juno-subnav"))
                .body(containsString("/blog/2026-11-23-juno-memory-model-design/"))
                .body(containsString("Juno Internals: how the memory model works in Juno"))
                .body(not(containsString("/blog/2026-11-30-juno-secretstore-secrets/")))
                .body(not(containsString("/blog/2026-11-14-gladiator/")))
                .body(not(containsString("/blog/2026-11-14-lichess/")))
                .body(not(containsString("Supabase: publish Grove temperatures to the cloud")))
                .body(not(containsString("post-thumbnail")))
                .body(containsString("/posts/page2/"));
    }

    @Test
    void blogSecondPageListsTheRemainingArticles() {
        RestAssured.given().when().get("/posts/page2/").then().statusCode(200)
                .body(containsString("/blog/2026-11-30-juno-secretstore-secrets/"))
                .body(not(containsString("/blog/2026-11-23-juno-memory-model-design/")))
                .body(not(containsString("/blog/2026-11-14-mailbox/")))
                .body(not(containsString("/posts/page3/")));
    }

    @Test
    void projectWriteUpsKeepTheirBlogLinks() {
        RestAssured.given().when().get("/blog/2026-11-14-gladiator/").then().statusCode(200)
                .body(containsString("Gladiator: a network arena game"));
    }

    @Test
    void oldJevAddressesLeadToTheJdmPages() {
        RestAssured.given().when().get("/apis/ai/jev/index.html").then().statusCode(200)
                .body(containsString("url=../jdm/"));
        RestAssured.given().when().get("/apis/ai/jdm/").then().statusCode(200)
                .body(containsString("What is a JDM1 model?"));
        RestAssured.given().when().get("/blog/2026-11-25-jev-decision-models/index.html").then().statusCode(200)
                .body(containsString("url=../2026-11-25-jdm1-decision-models/"));
        RestAssured.given().when().get("/blog/2026-11-25-jdm1-decision-models/").then().statusCode(200)
                .body(containsString("What a JDM1 model computes"));
    }

    @Test
    void blogArticleRendersDetail() {
        RestAssured.given().when().get("/blog/2026-11-14-mailbox/").then().statusCode(200)
                .body(containsString("Mailbox is a remote messaging system for Claude"))
                .body(containsString("usecases/mailbox"));
    }

    @Test
    void postTagsAreLabelsBecauseTheSiteHasNoTagPages() {
        RestAssured.given().when().get("/blog/2026-11-14-gladiator/").then().statusCode(200)
                .body(containsString("<span class=\"tag\">&#35; games</span>"))
                .body(not(containsString("/posts/tag/")));
    }
}
