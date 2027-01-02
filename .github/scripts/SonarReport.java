///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 25+
//DEPS com.fasterxml.jackson.core:jackson-databind:2.23.1
//DEPS org.apache.commons:commons-csv:1.14.1

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;

/**
 * Waits for a SonarQube analysis to be processed, then writes its findings as {@code summary.md}, {@code issues.csv}
 * and {@code hotspots.csv}. The summary says what changed since an earlier report, and lists the issues of each module
 * by severity.
 *
 * <p>Usage, from the repository root and with the token in {@code SONAR_TOKEN}:
 * {@code jbang SonarReport.java <server url> <project key> <report-task.txt> <output directory> [<earlier report>]}.
 */
public final class SonarReport {
    /** Keeps the summary below the 1 MiB that GitHub accepts; the CSV file holds every issue. */
    private static final int LISTED_ISSUES = 100;
    private static final int LISTED_RULES = 20;
    private static final Duration PROCESSING_TIMEOUT = Duration.ofMinutes(15);

    private final Sonar sonar;
    private final String project;
    private final Modules modules;

    private SonarReport(Sonar sonar, String project, Modules modules) {
        this.sonar = sonar;
        this.project = project;
        this.modules = modules;
    }

    public static void main(String[] args) throws Exception {
        String token = System.getenv("SONAR_TOKEN");
        if (args.length < 4 || args.length > 5 || token == null) {
            System.err.println("Usage: SONAR_TOKEN=<token> SonarReport <server url> <project key> <report-task.txt> "
                    + "<output directory> [<earlier report>]");
            System.exit(2);
        }
        try (HttpClient http = HttpClient.newHttpClient()) {
            Sonar sonar = new Sonar(http, args[0], token);
            sonar.awaitProcessing(Path.of(args[2]), PROCESSING_TIMEOUT);
            new SonarReport(sonar, args[1], Modules.under(Path.of("")))
                    .write(Path.of(args[3]), args.length == 5 ? Path.of(args[4]) : null);
        }
    }

    private void write(Path output, Path previous) throws Exception {
        List<Issue> issues = new ArrayList<>();
        long missing = 0;
        for (Severity severity : Severity.values()) {
            Findings found = sonar.search("issues/search", "issues",
                    Map.of("components", project, "resolved", "false", "severities", severity.name()));
            found.items().forEach(item -> issues.add(Issue.of(item, severity, modules)));
            missing += found.missing();
        }
        issues.sort(Issue.BY_SEVERITY);
        Findings foundSpots = sonar.search("hotspots/search", "hotspots",
                Map.of("project", project, "status", "TO_REVIEW"));
        List<Hotspot> hotspots = foundSpots.items().stream().map(item -> Hotspot.of(item, modules)).toList();
        Map<String, String> measures = sonar.measures(project);
        if (measures.getOrDefault("ncloc", "0").equals("0")) {
            throw new IllegalStateException("SonarQube analyzed no code");
        }

        Files.createDirectories(output);
        writeCsv(output.resolve("issues.csv"), Issue.HEADER, issues.stream().map(Issue::cells).toList());
        writeCsv(output.resolve("hotspots.csv"), Hotspot.HEADER, hotspots.stream().map(Hotspot::cells).toList());
        Files.writeString(output.resolve("summary.md"),
                summary(issues, missing, hotspots, foundSpots.missing(), measures, previous));
        System.out.printf("%d issues and %d hotspots written to %s%n", issues.size(), hotspots.size(), output);
    }

    private static String summary(List<Issue> issues, long missing, List<Hotspot> hotspots, long missingSpots,
            Map<String, String> measures, Path previous) throws IOException {
        Markdown page = new Markdown();
        page.heading("# SonarQube review");
        page.table(List.of("Measure", "Value"), List.of(
                List.of("Lines of code", measures.get("ncloc")),
                List.of("Estimated technical debt", measures.containsKey("sqale_index")
                        ? Math.round(Integer.parseInt(measures.get("sqale_index")) / 60.0) + " hours" : "not reported"),
                List.of("Coverage (%)", measures.getOrDefault("coverage", "not reported")),
                List.of("Duplicated lines (%)", measures.getOrDefault("duplicated_lines_density", "not reported")),
                List.of("Open issues", issues.size() + missing),
                List.of("Security hotspots to review", hotspots.size() + missingSpots)));
        if (missing + missingSpots > 0) {
            page.text("> SonarQube could not return " + missing + " issues and " + missingSpots
                    + " hotspots, so the tables and files below leave them out.");
        }
        page.heading("## Since the previous review");
        Path earlier = previous == null ? null : previous.resolve("issues.csv");
        if (earlier != null && Files.isRegularFile(earlier)) {
            Trend trend = Trend.between(readIdentities(earlier), issues.stream().map(Issue::identity).toList());
            page.table(List.of("Open before", "Resolved", "New", "Open now"),
                    List.of(List.of(trend.before(), trend.resolved(), trend.added(), trend.now())));
        } else {
            page.text("There is no earlier report to compare with.");
        }
        List<String> severities = Arrays.stream(Severity.values()).map(Severity::label).toList();
        page.heading("## Issues by severity");
        page.table(prepend("Severity", Arrays.stream(Type.values()).map(Type::label).toList()),
                Arrays.stream(Severity.values()).map(severity -> prepend(severity.label(),
                        Arrays.stream(Type.values()).map(type -> count(issues,
                                issue -> issue.severity() == severity && issue.type() == type)).toList())).toList());
        page.heading("## Findings by module");
        TreeSet<String> names = Stream.concat(issues.stream().map(Issue::module), hotspots.stream().map(Hotspot::module))
                .collect(Collectors.toCollection(TreeSet::new));
        page.table(append(prepend("Module", severities), "Hotspots"), names.stream().map(name -> append(
                prepend(name, Arrays.stream(Severity.values()).map(severity -> count(issues,
                        issue -> issue.severity() == severity && issue.module().equals(name))).toList()),
                count(hotspots, spot -> spot.module().equals(name)))).toList());
        names.forEach(name -> module(page, name, issues.stream().filter(issue -> issue.module().equals(name)).toList()));
        page.heading("## Most frequent rules (up to " + LISTED_RULES + ")");
        page.table(List.of("Rule", "Issues"), counts(issues.stream().map(Issue::rule).toList()).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(LISTED_RULES).map(rule -> List.<Object>of(rule.getKey(), rule.getValue())).toList());
        page.text("Every finding is in `issues.csv` and `hotspots.csv`, in this run's `sonarqube-report` artifact.");
        return page.toString();
    }

    /** One collapsed section, with a table for each severity the module has issues of. */
    private static void module(Markdown page, String name, List<Issue> issues) {
        if (issues.isEmpty()) {
            return;
        }
        page.heading("### " + name);
        page.text("<details><summary>Issues: " + issues.size() + "</summary>");
        for (Severity severity : Severity.values()) {
            List<Issue> found = issues.stream().filter(issue -> issue.severity() == severity).toList();
            if (found.isEmpty()) {
                continue;
            }
            page.heading("#### " + severity.label() + " (" + found.size() + ")");
            page.table(List.of("Type", "Rule", "Location", "Message", "Effort"),
                    found.stream().limit(LISTED_ISSUES).map(Issue::details).toList());
            if (found.size() > LISTED_ISSUES) {
                page.text((found.size() - LISTED_ISSUES) + " more in `issues.csv`.");
            }
        }
        page.text("</details>");
    }

    private static <T> long count(List<T> items, Predicate<T> condition) {
        return items.stream().filter(condition).count();
    }

    private static <T> Map<T, Long> counts(List<T> items) {
        return items.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    private static List<Object> prepend(Object first, List<?> rest) {
        return Stream.concat(Stream.of(first), rest.stream()).toList();
    }

    private static List<Object> append(List<?> start, Object last) {
        return Stream.concat(start.stream(), Stream.of(last)).toList();
    }

    private static void writeCsv(Path file, String[] header, List<List<Object>> rows) throws IOException {
        try (CSVPrinter printer = new CSVPrinter(Files.newBufferedWriter(file),
                CSVFormat.DEFAULT.builder().setHeader(header).get())) {
            printer.printRecords(rows);
        }
    }

    private static List<Identity> readIdentities(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file)) {
            List<Identity> identities = new ArrayList<>();
            for (CSVRecord row : CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get().parse(reader)) {
                identities.add(new Identity(row.get("rule"), row.get("file"), row.get("message")));
            }
            return identities;
        }
    }

    private enum Severity {
        BLOCKER, CRITICAL, MAJOR, MINOR, INFO;

        String label() {
            return name().charAt(0) + name().substring(1).toLowerCase();
        }
    }

    private enum Type {
        BUG("Bug"), VULNERABILITY("Vulnerability"), CODE_SMELL("Code smell");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }

    /** What stays the same when an edit elsewhere in the file moves an issue to another line. */
    private record Identity(String rule, String file, String message) {
    }

    private record Issue(Severity severity, Type type, String rule, String module, String file, int line,
            String message, String effort) {
        static final String[] HEADER = {"severity", "type", "rule", "module", "file", "line", "message", "effort"};
        /** The most severe first, then by type and rule so that similar issues stay together. */
        static final Comparator<Issue> BY_SEVERITY = Comparator.comparing(Issue::severity).thenComparing(Issue::type)
                .thenComparing(Issue::rule).thenComparing(Issue::file).thenComparingInt(Issue::line);

        static Issue of(JsonNode item, Severity severity, Modules modules) {
            String file = Modules.file(item);
            return new Issue(severity, Type.valueOf(item.path("type").asText()), item.path("rule").asText(),
                    modules.of(file), file, item.path("line").asInt(), item.path("message").asText(),
                    item.path("effort").asText());
        }

        Identity identity() {
            return new Identity(rule, file, message);
        }

        List<Object> cells() {
            return List.of(severity, type.label(), rule, module, file, line == 0 ? "" : line, message, effort);
        }

        List<Object> details() {
            return List.of(type.label(), rule, "`" + file + (line == 0 ? "" : ":" + line) + "`",
                    message, effort);
        }
    }

    private record Hotspot(String priority, String rule, String module, String file, int line, String message) {
        static final String[] HEADER = {"priority", "rule", "module", "file", "line", "message"};

        static Hotspot of(JsonNode item, Modules modules) {
            String file = Modules.file(item);
            return new Hotspot(item.path("vulnerabilityProbability").asText(), item.path("ruleKey").asText(),
                    modules.of(file), file, item.path("line").asInt(), item.path("message").asText());
        }

        List<Object> cells() {
            return List.of(priority, rule, module, file, line == 0 ? "" : line, message);
        }
    }

    private record Trend(long before, long resolved, long added, long now) {
        static Trend between(List<Identity> before, List<Identity> now) {
            return new Trend(before.size(), onlyInFirst(before, now), onlyInFirst(now, before), now.size());
        }

        private static long onlyInFirst(List<Identity> first, List<Identity> second) {
            Map<Identity, Long> others = counts(second);
            return counts(first).entrySet().stream()
                    .mapToLong(entry -> Math.max(0, entry.getValue() - others.getOrDefault(entry.getKey(), 0L))).sum();
        }
    }

    /** The directories with a {@code pom.xml}, deepest first, so that a file belongs to its innermost module. */
    private record Modules(List<String> paths) {
        static Modules under(Path root) throws IOException {
            try (Stream<Path> files = Files.find(root, 6, (path, attributes) -> path.endsWith("pom.xml"))) {
                return new Modules(files.map(Path::getParent).filter(path -> path != null && !path.toString().isEmpty())
                        .map(path -> path.toString().replace('\\', '/'))
                        .filter(path -> !List.of(path.split("/")).contains("target"))
                        .sorted(Comparator.comparingInt(String::length).reversed()).toList());
            }
        }

        /** The path in a finding's component, {@code <project key>:<path>}. */
        static String file(JsonNode item) {
            String component = item.path("component").asText();
            return component.substring(component.indexOf(':') + 1);
        }

        String of(String file) {
            return paths.stream().filter(path -> file.startsWith(path + "/")).findFirst().orElse("(root)");
        }
    }

    private record Findings(List<JsonNode> items, long missing) {
    }

    /** The parts of SonarQube's web API that this report reads. */
    private static final class Sonar {
        private static final int PAGE_SIZE = 500;
        /** SonarQube returns no result beyond this one for a single search. */
        private static final int SEARCH_LIMIT = 10_000;

        private final HttpClient http;
        private final String url;
        private final String token;
        private final ObjectMapper json = new ObjectMapper();

        Sonar(HttpClient http, String url, String token) {
            this.http = http;
            this.url = url;
            this.token = token;
        }

        /** The upload returns before the server has processed it; until then a search misses the findings. */
        void awaitProcessing(Path taskFile, Duration timeout) throws Exception {
            String id = Files.readAllLines(taskFile).stream().filter(line -> line.startsWith("ceTaskId="))
                    .findFirst().orElseThrow().substring("ceTaskId=".length());
            long deadline = System.nanoTime() + timeout.toNanos();
            while (System.nanoTime() < deadline) {
                JsonNode task = get("ce/task", Map.of("id", id)).path("task");
                switch (task.path("status").asText()) {
                    case "SUCCESS" -> {
                        return;
                    }
                    case "FAILED", "CANCELED" -> throw new IllegalStateException(
                            "SonarQube could not process the analysis: " + task.path("errorMessage").asText());
                    default -> Thread.sleep(Duration.ofSeconds(5));
                }
            }
            throw new IllegalStateException("SonarQube did not process the analysis within " + timeout);
        }

        Findings search(String path, String key, Map<String, String> parameters) throws Exception {
            List<JsonNode> items = new ArrayList<>();
            for (int page = 1;; page++) {
                Map<String, String> query = new HashMap<>(parameters);
                query.put("ps", Integer.toString(PAGE_SIZE));
                query.put("p", Integer.toString(page));
                JsonNode answer = get(path, query);
                answer.path(key).forEach(items::add);
                long total = answer.path("paging").path("total").asLong();
                if (answer.path(key).isEmpty() || items.size() >= Math.min(total, SEARCH_LIMIT)) {
                    return new Findings(items, total - items.size());
                }
            }
        }

        Map<String, String> measures(String project) throws Exception {
            Map<String, String> values = new HashMap<>();
            get("measures/component", Map.of("component", project,
                    "metricKeys", "ncloc,sqale_index,coverage,duplicated_lines_density"))
                    .path("component").path("measures")
                    .forEach(measure -> values.put(measure.path("metric").asText(), measure.path("value").asText()));
            return values;
        }

        private JsonNode get(String path, Map<String, String> parameters) throws Exception {
            String query = parameters.entrySet().stream().map(entry -> entry.getKey() + "="
                    + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
            HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(url + "/api/" + path + "?" + query))
                    .timeout(Duration.ofMinutes(1)).header("Authorization", "Bearer " + token).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("SonarQube answered " + response.statusCode() + " to " + path + ": "
                        + response.body());
            }
            return json.readTree(response.body());
        }
    }

    private static final class Markdown {
        private final StringBuilder text = new StringBuilder();

        void heading(String heading) {
            text(heading);
        }

        void text(String paragraph) {
            text.append(paragraph).append("\n\n");
        }

        void table(List<?> header, List<? extends List<?>> rows) {
            row(header);
            text.append("|").append("---|".repeat(header.size())).append('\n');
            rows.forEach(this::row);
            text.append('\n');
        }

        private void row(List<?> cells) {
            text.append(cells.stream().map(cell -> cell.toString().replace("|", "\\|").replaceAll("\\R", " "))
                    .collect(Collectors.joining(" | ", "| ", " |\n")));
        }

        @Override
        public String toString() {
            return text.toString();
        }
    }
}
