package dev.hpopp.sonar.elixir.rules;

import static org.sonar.api.rules.CleanCodeAttribute.CLEAR;
import static org.sonar.api.rules.CleanCodeAttribute.COMPLETE;
import static org.sonar.api.rules.CleanCodeAttribute.EFFICIENT;
import static org.sonar.api.rules.CleanCodeAttribute.FOCUSED;
import static org.sonar.api.rules.CleanCodeAttribute.IDENTIFIABLE;
import static org.sonar.api.rules.CleanCodeAttribute.LOGICAL;
import static org.sonar.api.rules.CleanCodeAttribute.TRUSTWORTHY;
import static org.sonar.api.rules.RuleType.BUG;
import static org.sonar.api.rules.RuleType.CODE_SMELL;
import static org.sonar.api.rules.RuleType.VULNERABILITY;

import dev.hpopp.sonar.elixir.language.Elixir;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.sonar.api.issue.impact.Severity;
import org.sonar.api.issue.impact.SoftwareQuality;
import org.sonar.api.rules.CleanCodeAttribute;
import org.sonar.api.rules.RuleType;
import org.sonar.api.server.rule.RulesDefinition;

public class ElixirRulesDefinition implements RulesDefinition {

  public static final String REPOSITORY_KEY = "elixir";
  public static final String REPOSITORY_NAME = "Elixir Analyzer";

  private static final List<RuleDefinition> RULES = List.of(
    // Security
    rule("code_evaluation", "Code should not be built and evaluated at run time", VULNERABILITY, "MAJOR", TRUSTWORTHY, 95),
    rule("command_injection", "Shell commands should not be built from values", VULNERABILITY, "CRITICAL", COMPLETE, 78),
    rule("dynamic_atom", "Atoms should not be created from request data", VULNERABILITY, "CRITICAL", COMPLETE, 400),
    rule("hardcoded_secret", "Credentials should not be hardcoded", VULNERABILITY, "BLOCKER", TRUSTWORTHY, 798),
    rule("missing_csrf_protection", "Routers with sessions should check CSRF tokens", VULNERABILITY, "CRITICAL", COMPLETE, 352),
    rule("open_redirect", "Redirects should not follow URLs from the request", VULNERABILITY, "MAJOR", COMPLETE, 601),
    rule("path_traversal", "File paths should not be built from request data", VULNERABILITY, "CRITICAL", COMPLETE, 22),
    rule("sensitive_data_in_logs", "Secrets should not be written to the logs", VULNERABILITY, "MAJOR", TRUSTWORTHY, 532),
    rule("sql_injection", "SQL queries should use parameters, not interpolated values", VULNERABILITY, "MAJOR", COMPLETE, 89),
    rule("tls_verification_disabled", "TLS certificates should be verified", VULNERABILITY, "CRITICAL", TRUSTWORTHY, 295),
    rule("unescaped_html", "Values should not skip HTML escaping", VULNERABILITY, "MAJOR", COMPLETE, 79),
    rule("unsafe_deserialization", "Erlang terms should be decoded with the :safe option", VULNERABILITY, "MAJOR", COMPLETE, 502),
    rule("weak_hash", "MD5 and SHA-1 should not protect secrets", VULNERABILITY, "CRITICAL", TRUSTWORTHY, 327),
    // Reliability
    rule("compile_time_env", "Environment variables should not be read into module attributes", BUG, "MAJOR", LOGICAL),
    rule("identical_branches", "Branches of a conditional should not all be identical", BUG, "MAJOR", CLEAR),
    rule("identical_operands", "Both sides of an operator should not be identical", BUG, "MAJOR", LOGICAL),
    rule("raise_in_rescue", "Rescued exceptions should be raised again with reraise", BUG, "MINOR", COMPLETE),
    rule("unused_result", "Results of functions without side effects should be used", BUG, "MAJOR", LOGICAL),
    // Maintainability
    rule("append_in_loop", "Lists should not be built by appending in a loop", CODE_SMELL, "MAJOR", EFFICIENT),
    rule("cognitive_complexity", "Cognitive complexity of functions should not be too high", CODE_SMELL, "CRITICAL", FOCUSED),
    rule("debug_statement", "Breakpoints and dbg calls should be removed", CODE_SMELL, "MAJOR", CLEAR),
    rule("expensive_empty_check", "Lists should not be counted to check if they are empty", CODE_SMELL, "MINOR", EFFICIENT),
    rule("function_names", "Function names should be written in snake_case", CODE_SMELL, "MINOR", IDENTIFIABLE),
    rule("io_inspect", "IO.inspect calls should be removed", CODE_SMELL, "MAJOR", CLEAR),
    rule("large_module", "Modules should not have too many lines", CODE_SMELL, "MINOR", FOCUSED).inactive(),
    rule("missing_moduledoc", "Modules should have a @moduledoc attribute", CODE_SMELL, "MINOR", CLEAR),
    rule("module_attribute_names", "Module attribute names should be written in snake_case", CODE_SMELL, "MINOR", IDENTIFIABLE),
    rule("module_names", "Module names should be written in PascalCase", CODE_SMELL, "MINOR", IDENTIFIABLE),
    rule("pipe_chain_start", "Pipe chains should start with a raw value", CODE_SMELL, "MINOR", CLEAR).inactive(),
    rule("query_in_loop", "Database queries should not run once per element", CODE_SMELL, "MAJOR", EFFICIENT),
    rule("too_many_parameters", "Functions should not have too many parameters", CODE_SMELL, "MAJOR", FOCUSED)
  );

  @Override
  public void define(Context context) {
    NewRepository repository = context
      .createRepository(REPOSITORY_KEY, Elixir.KEY)
      .setName(REPOSITORY_NAME);

    for (RuleDefinition rule : RULES) {
      NewRule newRule = repository
        .createRule(rule.key())
        .setName(rule.name())
        .setHtmlDescription(loadRuleDescription(rule.key()))
        .setType(rule.type())
        .setSeverity(rule.severity())
        .setCleanCodeAttribute(rule.attribute())
        .addDefaultImpact(quality(rule.type()), impact(rule.severity()));

      if (rule.cwe() > 0) {
        newRule.addCwe(rule.cwe()).addTags("cwe");
      }
      newRule.setDebtRemediationFunction(
        newRule.debtRemediationFunctions().constantPerIssue("5min")
      );
    }

    repository.done();
  }

  public static List<String> ruleKeys() {
    return RULES.stream().map(RuleDefinition::key).toList();
  }

  public static List<String> defaultProfileKeys() {
    return RULES.stream()
      .filter(RuleDefinition::defaultProfile)
      .map(RuleDefinition::key)
      .toList();
  }

  private static SoftwareQuality quality(RuleType type) {
    return switch (type) {
      case BUG -> SoftwareQuality.RELIABILITY;
      case CODE_SMELL -> SoftwareQuality.MAINTAINABILITY;
      default -> SoftwareQuality.SECURITY;
    };
  }

  private static Severity impact(String severity) {
    return switch (severity) {
      case "BLOCKER" -> Severity.BLOCKER;
      case "CRITICAL" -> Severity.HIGH;
      case "MAJOR" -> Severity.MEDIUM;
      default -> Severity.LOW;
    };
  }

  private String loadRuleDescription(String ruleKey) {
    // Descriptions loaded from
    // src/main/resources/org/sonar/l10n/elixir/rules/<key>.html
    var stream = getClass().getResourceAsStream(
      "/org/sonar/l10n/elixir/rules/" + ruleKey + ".html"
    );
    if (stream == null) {
      return "<p>No description available.</p>";
    }
    try (stream) {
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (Exception e) {
      return "<p>No description available.</p>";
    }
  }

  private static RuleDefinition rule(
    String key,
    String name,
    RuleType type,
    String severity,
    CleanCodeAttribute attribute
  ) {
    return rule(key, name, type, severity, attribute, 0);
  }

  private static RuleDefinition rule(
    String key,
    String name,
    RuleType type,
    String severity,
    CleanCodeAttribute attribute,
    int cwe
  ) {
    return new RuleDefinition(key, name, type, severity, attribute, cwe, true);
  }

  private record RuleDefinition(
    String key,
    String name,
    RuleType type,
    String severity,
    CleanCodeAttribute attribute,
    int cwe,
    boolean defaultProfile
  ) {
    RuleDefinition inactive() {
      return new RuleDefinition(
        key,
        name,
        type,
        severity,
        attribute,
        cwe,
        false
      );
    }
  }
}
