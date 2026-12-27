package dev.hpopp.sonar.elixir.sensors;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ElixirAstTest {

    private static final String NO_MODULEDOC = """
        defmodule Foo do
          def bar, do: :ok
        end
        """;

    private static final String WITH_MODULEDOC = """
        defmodule Foo do
          @moduledoc "Hello"
          def bar, do: :ok
        end
        """;

    @Test
    void parsesDefmoduleType() {
        ElixirAst ast = ElixirParser.parse(NO_MODULEDOC).ast();
        assertThat(ast.type()).isEqualTo("defmodule");
    }

    @Test
    void parsesLineAndColumn() {
        ElixirAst ast = ElixirParser.parse(NO_MODULEDOC).ast();
        assertThat(ast.line()).isEqualTo(1);
        assertThat(ast.column()).isEqualTo(1);
    }

    @Test
    void parsesModuleAlias() {
        ElixirAst ast = ElixirParser.parse(NO_MODULEDOC).ast();
        ElixirAst aliases = ast.children().get(0);
        assertThat(aliases.type()).isEqualTo("__aliases__");
        assertThat(aliases.children()).hasSize(1);
        assertThat(aliases.children().get(0).value()).isEqualTo("Foo");
    }

    @Test
    void parsesDoBlockAsKeywordList() {
        ElixirAst ast = ElixirParser.parse(NO_MODULEDOC).ast();
        ElixirAst kwList = ast.children().get(1);
        assertThat(kwList.type()).isEqualTo(ElixirAst.KEYWORD_LIST);

        var doBody = kwList.keyword("do");
        assertThat(doBody).isPresent();
        assertThat(doBody.get().type()).isEqualTo("def");
    }

    @Test
    void findsDefmoduleNodes() {
        ElixirAst ast = ElixirParser.parse(WITH_MODULEDOC).ast();
        var modules = ast.findAll("defmodule");
        assertThat(modules).hasSize(1);
    }

    @Test
    void findsModuledocInBlock() {
        ElixirAst ast = ElixirParser.parse(WITH_MODULEDOC).ast();
        var atNodes = ast.findAll("@");
        assertThat(atNodes).hasSize(1);

        ElixirAst attr = atNodes.get(0).children().get(0);
        assertThat(attr.type()).isEqualTo("moduledoc");
    }

    @Test
    void blockChildrenReturnsListForBlock() {
        ElixirAst ast = ElixirParser.parse(WITH_MODULEDOC).ast();
        ElixirAst doBody = ast.children().get(1).keyword("do").orElseThrow();
        assertThat(doBody.type()).isEqualTo("__block__");
        assertThat(doBody.blockChildren()).hasSize(2);
    }

    @Test
    void blockChildrenReturnsSingletonForNonBlock() {
        ElixirAst ast = ElixirParser.parse(NO_MODULEDOC).ast();
        ElixirAst doBody = ast.children().get(1).keyword("do").orElseThrow();
        assertThat(doBody.type()).isEqualTo("def");
        assertThat(doBody.blockChildren()).hasSize(1);
        assertThat(doBody.blockChildren().get(0)).isSameAs(doBody);
    }

    @Test
    void parsesLiteralValues() {
        ElixirAst ast = ElixirParser.parse("42").ast();
        assertThat(ast.type()).isEqualTo(ElixirAst.NUMBER);
        assertThat(ast.value()).isEqualTo("42");
    }

    @Test
    void parsesNilAsAtom() {
        ElixirAst ast = ElixirParser.parse("nil").ast();
        assertThat(ast.isAtom("nil")).isTrue();
    }

    @Test
    void rewritesPipesToCalls() {
        ElixirAst piped = ElixirParser.parse("a |> f(b) |> M.g()").ast();
        ElixirAst plain = ElixirParser.parse("M.g(f(a, b))").ast();
        assertThat(piped.withoutPipes().sameCode(plain)).isTrue();
        assertThat(piped.sameCode(plain)).isFalse();
    }
}
