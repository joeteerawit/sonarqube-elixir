package dev.hpopp.sonar.elixir.sensors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ElixirParserTest {

    /** Both sides are the same code, so this checks precedence. */
    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', value = {
        "a + b * c; a + (b * c)",
        "a - b - c; (a - b) - c",
        "a * b ** c; a * (b ** c)",
        "a ** b ** c; (a ** b) ** c",
        "a == b and c or d; ((a == b) and c) or d",
        "a | b :: c; (a | b) :: c",
        "a..b == c; (a..b) == c",
        "a ++ b ++ c; a ++ (b ++ c)",
        "not a in b; not(a in b)",
        "a not in b; not(a in b)",
        "a |> b |> c; (a |> b) |> c",
        "a = b = c; a = (b = c)",
        "f a, b; f(a, b)",
        "f g a, b; f(g(a, b))",
        "f a: 1, b: 2; f([a: 1, b: 2])",
        "-a.b; -(a.b)",
        "&f/1; &(f/1)",
        "a -1; a(-1)",
        "a - 1; (a) - (1)",
        "x when a or b; x when (a or b)",
        "if a do b else c end; if(a, do: b, else: c)"
    })
    void parsesTheSameTree(String first, String second) {
        assertThat(tree(first)).isEqualTo(tree(second));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        // The pin in a size is required since 1.20
        "<<size::8, rest::binary-size(^size)>> = data",
        "%{map | key: value, other: 1}",
        "%Struct{} = value",
        "%name{} = value",
        "a..b//2",
        "..",
        "...",
        "def f(...), do: ...",
        "~r/a\\/b/iu",
        "~w[a b]a",
        "~SQL|select 1|",
        "~H\"\"\"\n<p>{@a}</p>\n\"\"\"",
        "~s(a #{\"b#{c}\"} d)",
        "'charlist'",
        "0x1F + 0b10 + 0o7",
        "!if a do b end || c",
        "?a + ?\\n + ?\\s",
        ":\"quoted #{atom}\"",
        "[\"quoted key\": 1, if: 2, do: 3]",
        "&(&1 + &2)",
        "& &1.name",
        "fn -> :ok end",
        "fn x when x > 0 -> x; _ -> 0 end",
        "f.(x)",
        "Mod.{A, B}",
        ":erlang.\"=:=\"(a, b)",
        "a.\"quoted call\"(1)",
        "a\n|> b()\n# comment\n|> c()",
        "with {:ok, a} <- b,\n     c = d do\n  e\nelse\n  _ -> f\nend",
        "try do\n  a\nrescue\n  e in [A, B] -> e\ncatch\n  :exit, r -> r\nafter\n  b\nend",
        "été = 1",
        "a &&& b ||| c",
        "a <~> b",
        "a ** b",
        "a +++ b --- c",
        "@spec f(integer) :: {:ok, term} | :error when a: var",
        "1_000.5e-10",
        "x = if a, do: b",
        "(a; b)",
        "",
        "# only a comment"
    })
    void parsesSyntax(String source) {
        assertThat(ElixirParser.parse(source).ast()).isNotNull();
    }

    @Test
    void keepsPositions() {
        ElixirAst ast = ElixirParser.parse("a = 1\n\ndef foo(x) do\n  x\nend\n").ast();
        ElixirAst def = ast.findAll("def").get(0);
        assertThat(def.line()).isEqualTo(3);
        assertThat(def.endLine()).isEqualTo(5);
        assertThat(def.children().get(0).column()).isEqualTo(5);
    }

    @Test
    void tellsStringsFromAtoms() {
        ElixirAst list = ElixirParser.parse("[\"a\", :a, a: \"x\", a: 'y']").ast();
        assertThat(list.children())
                .extracting(ElixirAst::type)
                .containsExactly(
                        ElixirAst.STRING,
                        ElixirAst.ATOM,
                        ElixirAst.KEYWORD_PAIR,
                        ElixirAst.KEYWORD_PAIR);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', value = {
        "f(; 1", "a b c); 1", "`a = 1\nend`; 2", "`\"open`; 1", "`do\n  a`; 1"
    })
    void rejectsBrokenCode(String source, int line) {
        assertThatThrownBy(() -> ElixirParser.parse(source))
                .isInstanceOfSatisfying(ElixirSyntaxException.class,
                        e -> assertThat(e.line()).isEqualTo(line));
    }

    /** The tree without positions. */
    private static String tree(String source) {
        return tree(ElixirParser.parse(source).ast());
    }

    private static String tree(ElixirAst node) {
        String value = node.isVariable() ? "" : String.valueOf(node.value());
        return node.type() + ":" + value + node.children().stream().map(ElixirParserTest::tree).toList();
    }
}
