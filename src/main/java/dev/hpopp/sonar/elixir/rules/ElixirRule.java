package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;
import org.sonar.api.batch.sensor.issue.NewIssue;
import org.sonar.api.batch.sensor.issue.NewIssueLocation;
import org.sonar.api.rule.RuleKey;

/**
 * Base interface for all Elixir analysis rules.
 *
 * Each rule receives the parsed AST and reports issues via the sensor context.
 */
public interface ElixirRule {
  String ruleKey();

  void analyze(SensorContext context, InputFile file, ElixirAst ast);

  /** Rules look at production code only, unless they say otherwise. */
  default boolean appliesTo(InputFile file) {
    return isMainCode(file);
  }

  /** ExUnit files are left out even when "sonar.tests" is not configured. */
  static boolean isMainCode(InputFile file) {
    return (
      file.type() == InputFile.Type.MAIN &&
      !file.filename().endsWith("_test.exs")
    );
  }

  /** Main code that is compiled into the application, not scripts or config. */
  static boolean isCompiledCode(InputFile file) {
    return isMainCode(file) && !file.filename().endsWith(".exs");
  }

  /** Compiled code that runs in production, so not the Mix tasks. */
  static boolean isApplicationCode(InputFile file) {
    return isCompiledCode(file) && !("/" + file).contains("/mix/");
  }

  default void report(
    SensorContext context,
    InputFile file,
    int line,
    String message
  ) {
    RuleKey key = RuleKey.of(
      ElixirRulesDefinition.REPOSITORY_KEY,
      ruleKey()
    );
    NewIssue issue = context.newIssue().forRule(key);
    NewIssueLocation location = issue
      .newLocation()
      .on(file)
      .message(message);
    if (line > 0) {
      location.at(file.selectLine(line));
    }
    issue.at(location).save();
  }

  static List<ElixirRule> allRules() {
    return List.of(
      new AppendInLoopRule(),
      new CodeEvaluationRule(),
      new CognitiveComplexityRule(),
      new CommandInjectionRule(),
      new CompileTimeEnvRule(),
      new DebugStatementRule(),
      new DynamicAtomRule(),
      new ExpensiveEmptyCheckRule(),
      new FunctionNameRule(),
      new HardcodedSecretRule(),
      new IdenticalBranchesRule(),
      new IdenticalOperandsRule(),
      new IoInspectRule(),
      new LargeModuleRule(),
      new MissingCsrfProtectionRule(),
      new MissingModuledocRule(),
      new ModuleAttributeNameRule(),
      new ModuleNameRule(),
      new OpenRedirectRule(),
      new PathTraversalRule(),
      new PipeChainStartRule(),
      new QueryInLoopRule(),
      new RaiseInRescueRule(),
      new SensitiveLogRule(),
      new SqlInjectionRule(),
      new TlsVerificationRule(),
      new TooManyParametersRule(),
      new UnescapedHtmlRule(),
      new UnsafeDeserializationRule(),
      new UnusedResultRule(),
      new WeakHashRule()
    );
  }
}
