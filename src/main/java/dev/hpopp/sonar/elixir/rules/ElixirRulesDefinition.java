package dev.hpopp.sonar.elixir.rules;

import static org.sonar.api.rules.CleanCodeAttribute.CLEAR;
import static org.sonar.api.rules.CleanCodeAttribute.FOCUSED;
import static org.sonar.api.rules.CleanCodeAttribute.IDENTIFIABLE;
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
    rule("hardcoded_secret", "Credentials should not be hardcoded", VULNERABILITY, "BLOCKER", TRUSTWORTHY, 798),
    // Maintainability
    rule("function_names", "Function names should be written in snake_case", CODE_SMELL, "MINOR", IDENTIFIABLE),
    rule("io_inspect", "IO.inspect calls should be removed", CODE_SMELL, "MAJOR", CLEAR),
    rule("large_module", "Modules should not have too many lines", CODE_SMELL, "MINOR", FOCUSED).inactive(),
    rule("missing_moduledoc", "Modules should have a @moduledoc attribute", CODE_SMELL, "MINOR", CLEAR),
    rule("module_attribute_names", "Module attribute names should be written in snake_case", CODE_SMELL, "MINOR", IDENTIFIABLE),
    rule("module_names", "Module names should be written in PascalCase", CODE_SMELL, "MINOR", IDENTIFIABLE),
    rule("pipe_chain_start", "Pipe chains should start with a raw value", CODE_SMELL, "MINOR", CLEAR).inactive()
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
