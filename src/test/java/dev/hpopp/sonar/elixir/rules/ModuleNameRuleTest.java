package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class ModuleNameRuleTest {

  private final ModuleNameRule rule = new ModuleNameRule();

  @Test
  void ruleKey() {
    assertThat(rule.ruleKey()).isEqualTo("module_names");
  }

  @Test
  void detectsUnderscoreInModuleName() {
    ElixirAst ast = ElixirParser.parse("""
      defmodule MyApp.Web_searchController do
        def foo, do: :ok
      end
      """).ast();
    var findings = rule.detect(ast);

    assertThat(findings).hasSize(1);
    assertThat(findings.get(0).moduleName()).isEqualTo(
      "MyApp.Web_searchController"
    );
    assertThat(findings.get(0).line()).isEqualTo(1);
  }

  @Test
  void allowsPascalCaseModule() {
    ElixirAst ast = ElixirParser.parse("""
      defmodule MyApp.WebSearchController do
        def foo, do: :ok
      end
      """).ast();
    var findings = rule.detect(ast);

    assertThat(findings).isEmpty();
  }

  @Test
  void allowsSingleWordModule() {
    ElixirAst ast = ElixirParser.parse("""
      defmodule Foo do
        def bar, do: :ok
      end
      """).ast();
    var findings = rule.detect(ast);

    assertThat(findings).isEmpty();
  }

  @Test
  void detectsLowercaseSegment() {
    ElixirAst ast = ElixirParser.parse("""
      defmodule MyApp.Foo_bar do
        def bar, do: :ok
      end
      """).ast();
    var findings = rule.detect(ast);

    assertThat(findings).hasSize(1);
    assertThat(findings.get(0).moduleName()).isEqualTo("MyApp.Foo_bar");
  }

  @Test
  void allowsDottedPascalCase() {
    ElixirAst ast = ElixirParser.parse("""
      defmodule MyApp.Accounts.User do
        def foo, do: :ok
      end
      """).ast();
    var findings = rule.detect(ast);

    assertThat(findings).isEmpty();
  }

  @Test
  void reportsOncePerModule() {
    ElixirAst ast = ElixirParser.parse("""
      defmodule My_App.Web_search do
        def foo, do: :ok
      end
      """).ast();
    var findings = rule.detect(ast);

    assertThat(findings).hasSize(1);
    assertThat(findings.get(0).moduleName()).isEqualTo("My_App.Web_search");
  }

  @Test
  void allowsAcronymModule() {
    ElixirAst ast = ElixirParser.parse("""
      defmodule MyApp.HTTP do
        def foo, do: :ok
      end
      """).ast();
    var findings = rule.detect(ast);

    assertThat(findings).isEmpty();
  }
}
