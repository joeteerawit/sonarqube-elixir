package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.api.server.rule.RulesDefinition;

class ElixirRulesDefinitionTest {

    @Test
    void definesEveryRuleWithADescription() {
        RulesDefinition.Context context = new RulesDefinition.Context();
        new ElixirRulesDefinition().define(context);
        var rules = context.repository(ElixirRulesDefinition.REPOSITORY_KEY).rules();

        assertThat(rules)
                .extracting(RulesDefinition.Rule::key)
                .containsExactlyInAnyOrderElementsOf(
                        ElixirRule.allRules().stream().map(ElixirRule::ruleKey).toList());
        assertThat(rules).allSatisfy(rule ->
                assertThat(rule.htmlDescription()).contains("Noncompliant Code Example"));
    }

    @Test
    void leavesOutCodeThatDoesNotRunInProduction() {
        ElixirRule secrets = new HardcodedSecretRule();
        assertThat(secrets.appliesTo(file("config/config.exs", InputFile.Type.MAIN))).isTrue();
        assertThat(secrets.appliesTo(file("config/test.exs", InputFile.Type.MAIN))).isFalse();
        assertThat(secrets.appliesTo(file("test/user_test.exs", InputFile.Type.MAIN))).isFalse();
        assertThat(secrets.appliesTo(file("test/support/factory.ex", InputFile.Type.TEST))).isFalse();

        ElixirRule evaluation = new CodeEvaluationRule();
        assertThat(evaluation.appliesTo(file("lib/sample.ex", InputFile.Type.MAIN))).isTrue();
        assertThat(evaluation.appliesTo(file("lib/mix/tasks/run.ex", InputFile.Type.MAIN))).isFalse();
        assertThat(evaluation.appliesTo(file("priv/repo/seeds.exs", InputFile.Type.MAIN))).isFalse();
    }

    private static InputFile file(String path, InputFile.Type type) {
        return new TestInputFileBuilder("project", path).setType(type).build();
    }
}
