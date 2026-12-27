package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class FunctionNameRuleTest {

    private final FunctionNameRule rule = new FunctionNameRule();

    @Test
    void ruleKey() {
        assertThat(rule.ruleKey()).isEqualTo("function_names");
    }

    @Test
    void detectsCamelCaseFunctionName() {
        ElixirAst ast = ElixirParser.parse("def handleIncomingMessage(msg), do: :ok").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).name()).isEqualTo("handleIncomingMessage");
        assertThat(findings.get(0).line()).isEqualTo(1);
    }

    @Test
    void allowsSnakeCaseFunctionName() {
        ElixirAst ast = ElixirParser.parse("def handle_incoming_message(msg), do: :ok").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsPredicateFunction() {
        ElixirAst ast = ElixirParser.parse("def valid?(value), do: true").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsBangFunction() {
        ElixirAst ast = ElixirParser.parse("def save!(record), do: record").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsDunderName() {
        ElixirAst ast = ElixirParser.parse("def __using__(opts), do: opts").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void detectsCamelCaseInDefp() {
        ElixirAst ast = ElixirParser.parse("defp processData(data), do: data").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).name()).isEqualTo("processData");
    }

    @Test
    void detectsCamelCaseInDefmacro() {
        ElixirAst ast = ElixirParser.parse("defmacro myMacro(arg), do: arg").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).name()).isEqualTo("myMacro");
    }

    @Test
    void detectsCamelCaseInDefguard() {
        ElixirAst ast = ElixirParser.parse("defguard isPositive(x) when x > 0").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).name()).isEqualTo("isPositive");
    }

    @Test
    void detectsMultipleViolations() {
        ElixirAst ast = ElixirParser.parse("""
            def handleFoo(x), do: x
            def processBar(y), do: y
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(2);
    }

    @Test
    void allowsUnderscoreOnlyName() {
        ElixirAst ast = ElixirParser.parse("def _private_helper(x), do: x").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }
}
