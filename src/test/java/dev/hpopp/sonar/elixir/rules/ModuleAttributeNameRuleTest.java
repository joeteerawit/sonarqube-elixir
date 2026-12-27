package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class ModuleAttributeNameRuleTest {

    private final ModuleAttributeNameRule rule = new ModuleAttributeNameRule();

    @Test
    void ruleKey() {
        assertThat(rule.ruleKey()).isEqualTo("module_attribute_names");
    }

    @Test
    void detectsCamelCaseAttribute() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule Foo do
              @inboxName "incoming"
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).name()).isEqualTo("inboxName");
        assertThat(findings.get(0).line()).isEqualTo(2);
    }

    @Test
    void allowsSnakeCaseAttribute() {
        ElixirAst ast = ElixirParser.parse("@inbox_name \"incoming\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsModuledoc() {
        ElixirAst ast = ElixirParser.parse("@moduledoc \"Hello\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsDoc() {
        ElixirAst ast = ElixirParser.parse("@doc \"Does things\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void detectsMultipleViolations() {
        ElixirAst ast = ElixirParser.parse("""
            @inboxName "a"
            @outboxName "b"
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(2);
    }

    @Test
    void allowsSingleWordAttribute() {
        ElixirAst ast = ElixirParser.parse("@timeout 5000").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void detectsMixedCaseAttribute() {
        ElixirAst ast = ElixirParser.parse("@max_Retries 3").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).name()).isEqualTo("max_Retries");
    }
}
