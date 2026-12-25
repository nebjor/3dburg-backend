package com.slicercore;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The ADRs under {@code docs/adr} carry their status, their relations and the tests that hold
 * them as YAML front matter, so that "which decision is still in force" is data instead of a
 * sentence somebody has to remember to edit in two files. This test is what keeps that data
 * true: a relation written on one side only, a status that ignores a later ADR, a test class
 * that was renamed away, or a table in {@code docs/README.md} that no longer matches fail the
 * build. The table is generated; rewrite it with
 * {@code ./mvnw -q test -Dtest=AdrMetadataTest -Dadr.index.write=true}.
 */
class AdrMetadataTest {

    private static final Path ADR_DIR = Path.of("docs", "adr");
    private static final Path DOCS_README = Path.of("docs", "README.md");
    private static final Path FEATURE_PACKAGES = Path.of("src", "main", "java", "com", "slicercore");
    private static final Path TEST_SOURCES = Path.of("src", "test", "java");

    /** Set to {@code true} to rewrite the index in {@code docs/README.md} instead of failing on a stale one. */
    private static final String WRITE_PROPERTY = "adr.index.write";
    private static final String INDEX_START = "<!-- adr-index:start -->";
    private static final String INDEX_END = "<!-- adr-index:end -->";

    private static final String ACCEPTED = "accepted";
    private static final String AMENDED = "amended";
    private static final String PARTLY_SUPERSEDED = "partly-superseded";
    private static final String SUPERSEDED = "superseded";
    private static final Set<String> STATUSES = Set.of(ACCEPTED, AMENDED, PARTLY_SUPERSEDED, SUPERSEDED);

    /** Each relation is written on both ADRs: the forward field on the newer, its inverse on the older. */
    private static final Map<String, String> INVERSE_OF = inverseRelations();
    private static final Map<String, String> COUNTERPART_OF = bothDirections(INVERSE_OF);
    private static final Set<String> REQUIRED_FIELDS =
            Set.of("id", "title", "status", "date", "tags", "enforced_by", "summary");

    /** Tags are feature packages; these two name what no single package owns. */
    private static final Set<String> CROSS_CUTTING_TAGS = Set.of("architecture", "storage");

    private static final List<Adr> adrs = new ArrayList<>();
    private static final List<String> unreadable = new ArrayList<>();

    record Adr(String fileName, int id, String title, String status, LocalDate date, String summary,
               List<String> tags, List<String> enforcedBy, Map<String, List<Integer>> relations) {

        List<Integer> related(String relation) {
            return relations.getOrDefault(relation, List.of());
        }

        String number() {
            return number(id);
        }

        static String number(int id) {
            return "%04d".formatted(id);
        }
    }

    @BeforeAll
    static void readEveryAdr() throws IOException {
        adrs.clear();
        unreadable.clear();
        try (Stream<Path> files = Files.list(ADR_DIR)) {
            for (Path file : files.filter(f -> f.getFileName().toString().endsWith(".md")).sorted().toList()) {
                try {
                    adrs.add(parse(file));
                } catch (IllegalArgumentException e) {
                    unreadable.add(file.getFileName() + ": " + e.getMessage());
                }
            }
        }
    }

    @Test
    void everyAdrStartsWithCompleteFrontMatter() {
        assertThat(unreadable).as("ADR files whose front matter is missing, incomplete or malformed").isEmpty();
        assertThat(adrs).as("ADR files found in %s", ADR_DIR).isNotEmpty();
    }

    @Test
    void theIdIsUniqueAndIsTheNumberInTheFileName() {
        List<String> problems = new ArrayList<>();
        Set<Integer> seen = new TreeSet<>();
        for (Adr adr : adrs) {
            if (!seen.add(adr.id())) {
                problems.add(adr.fileName() + ": id " + adr.id() + " is used by another ADR as well");
            }
            if (!adr.fileName().startsWith(adr.number() + "-")) {
                problems.add(adr.fileName() + ": id " + adr.id() + " does not match the number in the file name");
            }
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void everyRelationIsWrittenOnBothAdrsAndPointsBackInTime() {
        Map<Integer, Adr> byId = adrs.stream().collect(Collectors.toMap(Adr::id, a -> a, (a, b) -> a));
        List<String> problems = new ArrayList<>();
        for (Adr adr : adrs) {
            COUNTERPART_OF.forEach((relation, counterpart) -> {
                for (int otherId : adr.related(relation)) {
                    Adr other = byId.get(otherId);
                    if (other == null) {
                        problems.add("%s: %s names ADR %s, which does not exist"
                                .formatted(adr.fileName(), relation, Adr.number(otherId)));
                    } else if (!other.related(counterpart).contains(adr.id())) {
                        problems.add("%s: %s: [%d] needs %s: [%d] in %s".formatted(
                                adr.fileName(), relation, otherId, counterpart, adr.id(), other.fileName()));
                    }
                    boolean laterChangesEarlier =
                            INVERSE_OF.containsKey(relation) ? otherId < adr.id() : otherId > adr.id();
                    if (!laterChangesEarlier) {
                        problems.add("%s: %s: [%d] would let an earlier ADR change a later one"
                                .formatted(adr.fileName(), relation, otherId));
                    }
                }
            });
        }
        assertThat(problems).isEmpty();
    }

    /** The reason for the whole exercise: an ADR that a later one changed must not go on reading "accepted". */
    @Test
    void theStatusFollowsFromWhatLaterAdrsDidToTheDecision() {
        List<String> problems = new ArrayList<>();
        for (Adr adr : adrs) {
            String expected = !adr.related("superseded_by").isEmpty() ? SUPERSEDED
                    : !adr.related("partly_superseded_by").isEmpty() ? PARTLY_SUPERSEDED
                    : !adr.related("amended_by").isEmpty() ? AMENDED
                    : ACCEPTED;
            if (!expected.equals(adr.status())) {
                problems.add("%s: status is %s, its *_by fields make it %s"
                        .formatted(adr.fileName(), adr.status(), expected));
            }
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void tagsAreFeaturePackagesOrOneOfTheCrossCuttingTags() {
        List<String> problems = new ArrayList<>();
        for (Adr adr : adrs) {
            if (adr.tags().isEmpty()) {
                problems.add(adr.fileName() + ": tags is empty");
            }
            for (String tag : adr.tags()) {
                if (!CROSS_CUTTING_TAGS.contains(tag) && !Files.isDirectory(FEATURE_PACKAGES.resolve(tag))) {
                    problems.add("%s: tag %s is neither a package under %s nor one of %s"
                            .formatted(adr.fileName(), tag, FEATURE_PACKAGES, CROSS_CUTTING_TAGS));
                }
            }
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void everyTestNamedInEnforcedByExists() throws IOException {
        Set<String> testClasses;
        try (Stream<Path> sources = Files.walk(TEST_SOURCES)) {
            testClasses = sources.map(p -> p.getFileName().toString())
                    .filter(name -> name.endsWith(".java"))
                    .map(name -> name.substring(0, name.length() - ".java".length()))
                    .collect(Collectors.toSet());
        }
        List<String> problems = new ArrayList<>();
        for (Adr adr : adrs) {
            for (String testClass : adr.enforcedBy()) {
                if (!testClasses.contains(testClass)) {
                    problems.add("%s: enforced_by names %s, but no %s.java exists under %s"
                            .formatted(adr.fileName(), testClass, testClass, TEST_SOURCES));
                }
            }
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void theIndexInTheDocsReadmeIsGeneratedFromTheFrontMatter() throws IOException {
        String readme = read(DOCS_README);
        int start = readme.indexOf(INDEX_START);
        int end = readme.indexOf(INDEX_END);
        assertThat(start).as("%s contains %s followed by %s", DOCS_README, INDEX_START, INDEX_END)
                .isNotNegative().isLessThan(end);

        String generated = "\n" + index() + "\n";
        String committed = readme.substring(start + INDEX_START.length(), end);
        if (Boolean.getBoolean(WRITE_PROPERTY) && !committed.equals(generated)) {
            Files.writeString(DOCS_README, readme.substring(0, start + INDEX_START.length()) + generated
                    + readme.substring(end));
            return;
        }
        assertThat(committed)
                .as("ADR index in %s; regenerate it with ./mvnw -q test -Dtest=%s -D%s=true",
                        DOCS_README, getClass().getSimpleName(), WRITE_PROPERTY)
                .isEqualTo(generated);
    }

    private static String index() {
        StringBuilder table = new StringBuilder("| ADR | Status | What it answers |\n|---|---|---|\n");
        for (Adr adr : adrs) {
            table.append("| [`adr/%1$s`](adr/%1$s) | %2$s | %3$s |\n"
                    .formatted(adr.fileName(), statusCell(adr), adr.summary().replace("|", "\\|")));
        }
        return table.toString().stripTrailing();
    }

    /** The status with the ADRs that caused it, e.g. {@code partly-superseded by 0011}. */
    private static String statusCell(Adr adr) {
        List<String> parts = new ArrayList<>();
        for (String inverse : INVERSE_OF.values()) {
            if (!adr.related(inverse).isEmpty()) {
                String label = inverse.substring(0, inverse.length() - "_by".length()).replace('_', '-');
                parts.add(label + " by "
                        + adr.related(inverse).stream().map(Adr::number).collect(Collectors.joining(", ")));
            }
        }
        return parts.isEmpty() ? adr.status() : String.join("; ", parts);
    }

    private static Adr parse(Path file) {
        String text = read(file);
        if (!text.startsWith("---\n")) {
            throw new IllegalArgumentException("does not start with a YAML front matter block (---)");
        }
        int close = text.indexOf("\n---\n", 3);
        if (close < 0) {
            throw new IllegalArgumentException("front matter is not closed by a line with ---");
        }
        Object loaded;
        try {
            loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(text.substring(4, close + 1));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("front matter is not valid YAML: " + e.getMessage(), e);
        }
        if (!(loaded instanceof Map<?, ?> fields)) {
            throw new IllegalArgumentException("front matter is not a YAML mapping");
        }

        Set<String> known = new TreeSet<>(REQUIRED_FIELDS);
        known.addAll(COUNTERPART_OF.keySet());
        Set<String> present = fields.keySet().stream().map(String::valueOf)
                .collect(Collectors.toCollection(TreeSet::new));
        Set<String> missing = new TreeSet<>(REQUIRED_FIELDS);
        missing.removeAll(present);
        Set<String> unknown = new TreeSet<>(present);
        unknown.removeAll(known);
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("front matter lacks " + missing);
        }
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("front matter has unknown fields " + unknown + "; known are " + known);
        }

        if (!(fields.get("id") instanceof Integer id) || id < 1) {
            throw new IllegalArgumentException("id must be the ADR number as a plain integer, e.g. 12 for ADR 0012");
        }
        String title = text(fields, "title");
        String status = text(fields, "status");
        if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("status " + status + " is not one of " + new TreeSet<>(STATUSES));
        }
        // The heading is what a reader sees, the title what the tooling sees; they must not drift apart.
        String heading = "# ADR %s \u2014 %s".formatted(Adr.number(id), title);
        if (!text.substring(close).lines().anyMatch(heading::equals)) {
            throw new IllegalArgumentException("has no heading '" + heading + "' matching id and title");
        }

        Map<String, List<Integer>> relations = new LinkedHashMap<>();
        for (String relation : COUNTERPART_OF.keySet()) {
            if (fields.containsKey(relation)) {
                relations.put(relation, list(fields, relation, Integer.class));
            }
        }
        return new Adr(file.getFileName().toString(), id, title, status, date(fields.get("date")),
                text(fields, "summary"), list(fields, "tags", String.class), list(fields, "enforced_by", String.class),
                relations);
    }

    private static String text(Map<?, ?> fields, String name) {
        if (!(fields.get(name) instanceof String value) || value.isBlank()) {
            throw new IllegalArgumentException(name + " must be a non-empty string");
        }
        return value.strip();
    }

    private static <T> List<T> list(Map<?, ?> fields, String name, Class<T> elementType) {
        if (!(fields.get(name) instanceof List<?> values) || !values.stream().allMatch(elementType::isInstance)) {
            String expected = elementType == Integer.class ? "ADR numbers such as [3, 11]" : "names";
            throw new IllegalArgumentException(name + " must be a list of " + expected);
        }
        return values.stream().map(elementType::cast).toList();
    }

    /** SnakeYAML reads an unquoted {@code 2026-10-21} as a timestamp at midnight UTC. */
    private static LocalDate date(Object value) {
        if (value instanceof Date date) {
            return date.toInstant().atZone(ZoneOffset.UTC).toLocalDate();
        }
        throw new IllegalArgumentException("date must be written as yyyy-MM-dd without quotes");
    }

    /** Line endings are normalised so a CRLF checkout compares equal to what the generator writes. */
    private static String read(Path file) {
        try {
            return Files.readString(file).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, String> inverseRelations() {
        Map<String, String> inverse = new LinkedHashMap<>();
        inverse.put("supersedes", "superseded_by");
        inverse.put("partly_supersedes", "partly_superseded_by");
        inverse.put("amends", "amended_by");
        return inverse;
    }

    private static Map<String, String> bothDirections(Map<String, String> inverseOf) {
        Map<String, String> counterpart = new LinkedHashMap<>(inverseOf);
        inverseOf.forEach((relation, inverse) -> counterpart.put(inverse, relation));
        return counterpart;
    }
}
