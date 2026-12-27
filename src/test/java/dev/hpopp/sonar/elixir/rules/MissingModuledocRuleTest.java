package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class MissingModuledocRuleTest {

    private final MissingModuledocRule rule = new MissingModuledocRule();

    @Test
    void ruleKey() {
        assertThat(rule.ruleKey()).isEqualTo("missing_moduledoc");
    }

    @Test
    void detectsMissingModuledoc() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule Foo do
              def bar, do: :ok
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).moduleName()).isEqualTo("Foo");
        assertThat(findings.get(0).line()).isEqualTo(1);
    }

    @Test
    void noFindingWhenModuledocPresent() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule Foo do
              @moduledoc "Hello"
              def bar, do: :ok
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void noFindingWhenModuledocFalse() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule Foo do
              @moduledoc false
              def bar, do: :ok
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void detectsNestedModuleMissingDoc() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule Foo do
              @moduledoc "Outer"
              defmodule Foo.Bar do
                def baz, do: :ok
              end
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).moduleName()).isEqualTo("Foo.Bar");
    }

    @Test
    void skipsTestModules() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule MyApp.FooTest do
              use ExUnit.Case
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void extractsDottedModuleName() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule MyApp.Accounts.User do
              def foo, do: :ok
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).moduleName()).isEqualTo("MyApp.Accounts.User");
    }
}
