package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;

/**
 * S201: Credentials should not be hardcoded.
 *
 * Two detection strategies:
 * 1. Key-name matching — flags sensitive keys (password, secret, token, etc.)
 * assigned to string literals in config keyword lists and module attributes.
 * 2. Prefix matching — flags any string literal whose value starts with a known
 * credential prefix (Stripe, AWS, GitHub, Slack, SendGrid).
 */
public class HardcodedSecretRule implements ElixirRule {

  private static final String KEY = "hardcoded_secret";

  static final Set<String> SENSITIVE_KEYS = Set.of(
    "password",
    "passwd",
    "pass",
    "secret",
    "secret_key",
    "secret_key_base",
    "token",
    "auth_token",
    "access_token",
    "api_key",
    "api_secret",
    "apikey",
    "private_key",
    "signing_key",
    "encryption_key",
    "credentials",
    "credential"
  );

  static final Map<String, String> SECRET_PREFIXES = Map.ofEntries(
    Map.entry("sk_live_", "Stripe secret key"),
    Map.entry("sk_test_", "Stripe test secret key"),
    Map.entry("rk_live_", "Stripe restricted key"),
    Map.entry("rk_test_", "Stripe test restricted key"),
    Map.entry("AKIA", "AWS access key"),
    Map.entry("ASIA", "AWS temporary access key"),
    Map.entry("ghp_", "GitHub personal access token"),
    Map.entry("gho_", "GitHub OAuth access token"),
    Map.entry("ghs_", "GitHub server-to-server token"),
    Map.entry("ghr_", "GitHub refresh token"),
    Map.entry("github_pat_", "GitHub fine-grained PAT"),
    Map.entry("glpat-", "GitLab personal/project/group access token"),
    Map.entry("gloas-", "GitLab OAuth application secret"),
    Map.entry("gldt-", "GitLab deploy token"),
    Map.entry("glrt-", "GitLab runner authentication token"),
    Map.entry("glcbt-", "GitLab CI/CD job token"),
    Map.entry("glptt-", "GitLab trigger token"),
    Map.entry("glagent-", "GitLab agent token"),
    Map.entry("xoxb-", "Slack bot token"),
    Map.entry("xoxp-", "Slack user token"),
    Map.entry("xoxs-", "Slack session token"),
    Map.entry("SG.", "SendGrid API key")
  );

  /** What follows a known prefix in a real credential. */
  private static final Pattern CREDENTIAL_BODY = Pattern.compile(
    "[A-Za-z0-9_\\-.]{10,}"
  );
  /** Text with spaces, paths, URLs and templates are not credentials. */
  private static final Pattern NOT_A_CREDENTIAL = Pattern.compile(
    ".*[\\s/<>{}].*|\\*+|[xX.]+|postgres|.*EXAMPLE.*",
    Pattern.DOTALL
  );

  @Override
  public String ruleKey() {
    return KEY;
  }

  /** Dev and test config and seeds of Phoenix projects have local passwords. */
  @Override
  public boolean appliesTo(InputFile file) {
    return (
      ElixirRule.isMainCode(file) &&
      !file.filename().equals("dev.exs") &&
      !file.filename().equals("test.exs") &&
      !file.filename().equals("seeds.exs")
    );
  }

  @Override
  public void analyze(SensorContext context, InputFile file, ElixirAst ast) {
    for (Finding finding : detect(ast)) {
      report(context, file, finding.line, finding.message());
    }
  }

  List<Finding> detect(ElixirAst ast) {
    List<Finding> findings = new ArrayList<>();
    ast.walk(node -> {
      if (node.is(ElixirAst.KEYWORD_PAIR)) {
        checkKeywordPair(node, findings);
      } else if ("@".equals(node.type())) {
        checkModuleAttribute(node, findings);
      } else if (node.is(ElixirAst.STRING)) {
        checkSecretPrefix(node, findings);
      }
    });
    return findings;
  }

  private void checkKeywordPair(ElixirAst node, List<Finding> findings) {
    String keyName = node.value();
    if (keyName == null || !SENSITIVE_KEYS.contains(keyName)) {
      return;
    }
    if (node.children().isEmpty()) {
      return;
    }
    ElixirAst value = node.children().get(0);
    if (isCredential(keyName, value)) {
      findings.add(
        new Finding(
          "\"" + keyName + "\" contains a hardcoded credential",
          value.line()
        )
      );
    }
  }

  private void checkModuleAttribute(ElixirAst node, List<Finding> findings) {
    if (node.children().isEmpty()) {
      return;
    }
    ElixirAst attr = node.children().get(0);
    String attrName = attr.type();
    if (!SENSITIVE_KEYS.contains(attrName)) {
      return;
    }
    if (attr.children().isEmpty()) {
      return;
    }
    ElixirAst value = attr.children().get(0);
    if (isCredential(attrName, value)) {
      findings.add(
        new Finding(
          "\"" + attrName + "\" contains a hardcoded credential",
          node.line()
        )
      );
    }
  }

  private void checkSecretPrefix(ElixirAst node, List<Finding> findings) {
    String val = node.value();
    if (val == null || val.isEmpty()) {
      return;
    }
    for (var entry : SECRET_PREFIXES.entrySet()) {
      if (
        val.startsWith(entry.getKey()) &&
        !NOT_A_CREDENTIAL.matcher(val).matches() &&
        CREDENTIAL_BODY.matcher(val.substring(entry.getKey().length())).matches()
      ) {
        findings.add(
          new Finding(
            "String looks like a " +
              entry.getValue() +
              " (prefix: " +
              entry.getKey() +
              ")",
            node.line()
          )
        );
        return;
      }
    }
  }

  private boolean isCredential(String name, ElixirAst value) {
    return (
      value.is(ElixirAst.STRING) &&
      !value.value().isEmpty() &&
      !value.value().equalsIgnoreCase(name) &&
      !NOT_A_CREDENTIAL.matcher(value.value()).matches()
    );
  }

  record Finding(String message, int line) {
    // Empty
  }
}
