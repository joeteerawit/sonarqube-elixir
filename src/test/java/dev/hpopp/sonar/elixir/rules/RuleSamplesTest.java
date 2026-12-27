package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.api.batch.sensor.internal.SensorContextTester;

/**
 * Runs each rule on src/test/resources/rules/KEY.ex and expects issues on
 * exactly the lines marked with "Noncompliant".
 */
class RuleSamplesTest {

    static List<ElixirRule> rules() {
        return ElixirRule.allRules();
    }

    @ParameterizedTest
    @MethodSource("rules")
    void reportsExactlyTheMarkedLines(ElixirRule rule) throws Exception {
        String source;
        try (var stream = getClass().getResourceAsStream("/rules/" + rule.ruleKey() + ".ex")) {
            assertThat(stream).as("sample of " + rule.ruleKey()).isNotNull();
            source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> lines = source.lines().toList();
        List<Integer> expected = IntStream.rangeClosed(1, lines.size())
                .filter(line -> lines.get(line - 1).contains("Noncompliant"))
                .boxed()
                .toList();
        InputFile file = new TestInputFileBuilder("project", "lib/sample.ex")
                .setContents(source)
                .build();
        SensorContextTester context = SensorContextTester.create(Path.of("."));

        assertThat(rule.appliesTo(file)).isTrue();
        rule.analyze(context, file, ElixirParser.parse(source).ast());

        assertThat(expected).isNotEmpty();
        assertThat(context.allIssues())
                .extracting(issue -> issue.primaryLocation().textRange().start().line())
                .containsExactlyInAnyOrderElementsOf(expected);
    }
}
