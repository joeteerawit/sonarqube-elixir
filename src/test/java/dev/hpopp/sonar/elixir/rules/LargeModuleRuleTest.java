package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class LargeModuleRuleTest {

    @Test
    void ruleKey() {
        assertThat(new LargeModuleRule().ruleKey()).isEqualTo("large_module");
    }

    @Test
    void allowsSmallModule() {
        // Module spanning lines 1-5 (5 lines), threshold 10
        ElixirAst ast = ElixirParser.parse(module("Small", 5)).ast();
        var findings = new LargeModuleRule(10).detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void detectsLargeModule() {
        ElixirAst ast = ElixirParser.parse(module("MyApp.KitchenSink", 251)).ast();
        var findings = new LargeModuleRule(200).detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).moduleName()).isEqualTo("MyApp.KitchenSink");
        assertThat(findings.get(0).line()).isEqualTo(1);
        assertThat(findings.get(0).lineCount()).isEqualTo(251);
    }

    @Test
    void detectsModuleAtExactThreshold() {
        ElixirAst ast = ElixirParser.parse(module("Borderline", 11)).ast();
        var findings = new LargeModuleRule(10).detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).lineCount()).isEqualTo(11);
    }

    @Test
    void allowsModuleUnderThreshold() {
        // lineCount = 11, threshold = 11
        ElixirAst ast = ElixirParser.parse(module("JustRight", 11)).ast();
        var findings = new LargeModuleRule(11).detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void usesDefaultThreshold() {
        assertThat(LargeModuleRule.DEFAULT_MAX_LINES).isEqualTo(500);
    }

    @Test
    void detectsMultipleLargeModules() {
        // Two modules in a file, both large
        String source = module("First", 100) + module("Second", 110);
        ElixirAst ast = ElixirParser.parse(source).ast();
        var findings = new LargeModuleRule(10).detect(ast);

        assertThat(findings).hasSize(2);
        assertThat(findings.get(0).moduleName()).isEqualTo("First");
        assertThat(findings.get(1).moduleName()).isEqualTo("Second");
    }

    private static String module(String name, int lines) {
        String body = "  def foo, do: :ok\n".repeat(lines - 2);
        return "defmodule " + name + " do\n" + body + "end\n";
    }
}
