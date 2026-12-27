package dev.hpopp.sonar.elixir.rules;

import static org.assertj.core.api.Assertions.assertThat;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import org.junit.jupiter.api.Test;

class HardcodedSecretRuleTest {

    private final HardcodedSecretRule rule = new HardcodedSecretRule();

    @Test
    void ruleKey() {
        assertThat(rule.ruleKey()).isEqualTo("hardcoded_secret");
    }

    @Test
    void detectsHardcodedSecretInConfig() {
        ElixirAst ast = ElixirParser.parse("config :my_app, secret_key_base: \"abc123\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).message()).contains("secret_key_base");
    }

    @Test
    void detectsHardcodedPasswordInRepoConfig() {
        ElixirAst ast = ElixirParser.parse("config :my_app, MyApp.Repo, password: \"hunter2\", username: \"admin\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).message()).contains("password");
    }

    @Test
    void allowsSystemGetEnv() {
        ElixirAst ast = ElixirParser.parse("config :my_app, secret_key_base: System.get_env(\"SECRET\")").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void detectsModuleAttributeSecret() {
        ElixirAst ast = ElixirParser.parse("""
            defmodule MyApp do
              @api_key "sk_live_abc123def456"
            end
            """).ast();
        var findings = rule.detect(ast);

        assertThat(findings)
                .anyMatch(f -> f.message().contains("api_key"))
                .anyMatch(f -> f.message().contains("Stripe secret key"));
    }

    @Test
    void allowsNonSensitiveKeys() {
        ElixirAst ast = ElixirParser.parse("config :my_app, username: \"admin\", port: \"5432\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void allowsNonSensitiveModuleAttributes() {
        ElixirAst ast = ElixirParser.parse("@timeout 5000").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }

    @Test
    void detectsMultipleSecrets() {
        ElixirAst ast = ElixirParser.parse("config :my_app, secret_key_base: \"abc\", password: \"hunter2\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void detectsStripePrefix() {
        ElixirAst ast = ElixirParser.parse("@stripe_key \"sk_live_abc123def456\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).message()).contains("Stripe secret key");
    }

    @Test
    void detectsAwsPrefix() {
        ElixirAst ast = ElixirParser.parse("@aws_key \"AKIAABCDEFGHIJKLMNOP\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).message()).contains("AWS access key");
    }

    @Test
    void detectsGithubPrefix() {
        ElixirAst ast = ElixirParser.parse("@gh_token \"ghp_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).message()).contains("GitHub personal access token");
    }

    @Test
    void detectsSlackPrefix() {
        ElixirAst ast = ElixirParser.parse("@slack \"xoxb-1234-5678-abcdef\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).message()).contains("Slack bot token");
    }

    @Test
    void detectsGitlabPrefix() {
        ElixirAst ast = ElixirParser.parse("@gitlab \"glpat-xxxxxxxxxxxxxxxxxxxx\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).hasSize(1);
        assertThat(findings.get(0).message()).contains("GitLab personal/project/group access token");
    }

    @Test
    void allowsNormalStrings() {
        ElixirAst ast = ElixirParser.parse("\"hello world\"").ast();
        var findings = rule.detect(ast);

        assertThat(findings).isEmpty();
    }
}
