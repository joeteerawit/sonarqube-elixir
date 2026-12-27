package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class IoInspectRuleTest {

    private final IoInspectRule rule = new IoInspectRule();

    @Test
    void ruleKey() {
        assertThat(rule.ruleKey()).isEqualTo("io_inspect");
    }

    @Test
    void detectsIoInspect() {
        ElixirAst ast = ElixirParser.parse("""




            IO.inspect(value)
            """).ast();
        var lines = rule.detect(ast);

        assertThat(lines).containsExactly(5);
    }

    @Test
    void allowsOtherIoCalls() {
        ElixirAst ast = ElixirParser.parse("IO.puts(\"hello\")").ast();
        var lines = rule.detect(ast);

        assertThat(lines).isEmpty();
    }

    @Test
    void allowsNonIoInspect() {
        ElixirAst ast = ElixirParser.parse("MyModule.inspect(value)").ast();
        var lines = rule.detect(ast);

        assertThat(lines).isEmpty();
    }

    @Test
    void detectsMultipleOccurrences() {
        ElixirAst ast = ElixirParser.parse("""
            IO.inspect(a)

            IO.inspect(b)
            """).ast();
        var lines = rule.detect(ast);

        assertThat(lines).hasSize(2);
    }

    @Test
    void detectsCaptureForm() {
        ElixirAst ast = ElixirParser.parse("&IO.inspect/1").ast();
        var lines = rule.detect(ast);

        assertThat(lines).containsExactly(1);
    }

    @Test
    void detectsInspectWithOptions() {
        ElixirAst ast = ElixirParser.parse("IO.inspect(data, label: \"debug\")").ast();
        var lines = rule.detect(ast);

        assertThat(lines).containsExactly(1);
    }
}
