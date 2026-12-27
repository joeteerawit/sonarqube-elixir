package dev.hpopp.sonar.elixir.sensors;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.rules.ElixirRulesDefinition;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.api.batch.rule.internal.ActiveRulesBuilder;
import org.sonar.api.batch.rule.internal.NewActiveRule;
import org.sonar.api.batch.sensor.highlighting.TypeOfText;
import org.sonar.api.batch.sensor.internal.SensorContextTester;
import org.sonar.api.issue.NoSonarFilter;
import org.sonar.api.rule.RuleKey;

class ElixirSensorTest {

    private static final String SOURCE = """
            # A comment
            defmodule Sample do
              @moduledoc \"""
              Two lines
              \"""

              def sign(x) when x > 0 and is_integer(x), do: IO.inspect(x)

              def sign(x) do
                if x == 0, do: "#{x}", else: :neg # NOSONAR
              end
            end
            """;

    private final SensorContextTester context = SensorContextTester.create(Path.of("."));
    private Set<Integer> noSonarLines = Set.of();

    @Test
    void savesMetrics() {
        InputFile file = analyze("lib/sample.ex", InputFile.Type.MAIN, SOURCE);

        assertThat(measure(file, "ncloc")).isEqualTo(7);
        assertThat(measure(file, "comment_lines")).isEqualTo(3);
        assertThat(measure(file, "functions")).isEqualTo(2);
        assertThat(measure(file, "classes")).isEqualTo(1);
        // Two functions, "and" and "if"
        assertThat(measure(file, "complexity")).isEqualTo(4);
        // "and", "if" and "else"
        assertThat(measure(file, "cognitive_complexity")).isEqualTo(3);
        assertThat(context.cpdTokens(file.key())).isNotEmpty();
    }

    @Test
    void highlightsCode() {
        InputFile file = analyze("lib/sample.ex", InputFile.Type.MAIN, SOURCE);

        assertThat(highlight(file, 1, 0)).containsExactly(TypeOfText.COMMENT);
        assertThat(highlight(file, 2, 0)).containsExactly(TypeOfText.KEYWORD);
        assertThat(highlight(file, 4, 3)).containsExactly(TypeOfText.STRUCTURED_COMMENT);
        assertThat(highlight(file, 10, 19)).containsExactly(TypeOfText.STRING);
    }

    @Test
    void reportsIssuesAndNoSonarLines() {
        analyze("lib/sample.ex", InputFile.Type.MAIN, SOURCE);

        assertThat(context.allIssues()).hasSize(1);
        assertThat(noSonarLines).containsExactly(10);
        assertThat(context.allAnalysisErrors()).isEmpty();
    }

    @Test
    void savesNoSizeMetricsForTests() {
        InputFile file = analyze("test/sample_test.exs", InputFile.Type.TEST, SOURCE);

        assertThat(context.measures(file.key())).isEmpty();
        assertThat(highlight(file, 1, 0)).isNotEmpty();
    }

    @Test
    void reportsFilesThatCannotBeParsed() {
        analyze("lib/broken.ex", InputFile.Type.MAIN, "defmodule Broken do\n  def (\nend\n");

        assertThat(context.allAnalysisErrors()).hasSize(1);
        assertThat(context.allIssues()).isEmpty();
    }

    private InputFile analyze(String path, InputFile.Type type, String source) {
        InputFile file = new TestInputFileBuilder("project", path)
                .setLanguage("elixir")
                .setType(type)
                .setContents(source)
                .build();
        RuleKey rule = RuleKey.of(ElixirRulesDefinition.REPOSITORY_KEY, "io_inspect");
        context.fileSystem().add(file);
        context.setActiveRules(new ActiveRulesBuilder()
                .addRule(new NewActiveRule.Builder().setRuleKey(rule).build())
                .build());
        new ElixirSensor(new NoSonarFilter() {
            @Override
            public NoSonarFilter noSonarInFile(InputFile input, Set<Integer> lines) {
                noSonarLines = lines;
                return this;
            }
        }).execute(context);
        return file;
    }

    private Object measure(InputFile file, String metric) {
        return context.measure(file.key(), metric).value();
    }

    private List<TypeOfText> highlight(InputFile file, int line, int offset) {
        return context.highlightingTypeAt(file.key(), line, offset);
    }
}
