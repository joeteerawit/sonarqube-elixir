package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class PipeChainStartRuleTest {

    private final PipeChainStartRule rule = new PipeChainStartRule();

    @Test
    void ruleKey() {
        assertThat(rule.ruleKey()).isEqualTo("pipe_chain_start");
    }

    @Test
    void detectsRemoteCallStart() {
        ElixirAst ast = ElixirParser.parse("String.trim(name) |> String.upcase()").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).line()).isEqualTo(1);
    }

    @Test
    void detectsLocalCallStart() {
        ElixirAst ast = ElixirParser.parse("foo(bar) |> baz()").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).line()).isEqualTo(1);
    }

    @Test
    void allowsVariableStart() {
        ElixirAst ast = ElixirParser.parse("name |> String.trim() |> String.upcase()").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsModuleAttributeStart() {
        ElixirAst ast = ElixirParser.parse("@name |> String.trim()").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsLiteralStart() {
        ElixirAst ast = ElixirParser.parse("\"hello\" |> String.upcase()").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsListStart() {
        ElixirAst ast = ElixirParser.parse("[a, b, c] |> Enum.map(&to_string/1)").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void nestedPipeReportsOnce() {
        ElixirAst ast = ElixirParser.parse("String.trim(name) |> String.downcase() |> String.upcase()").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
    }
}
