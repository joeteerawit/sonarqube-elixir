package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;

/** Secrets should not be written to the logs. */
public class SensitiveLogRule extends DetectionRule {

  private static final Set<String> LEVELS = Set.of(
    "debug",
    "info",
    "notice",
    "warning",
    "warn",
    "error",
    "critical",
    "alert",
    "emergency",
    "log"
  );

  public SensitiveLogRule() {
    super("sensitive_data_in_logs");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast
      .withoutPipes()
      .walk(node -> {
        if (
          !"Logger".equals(node.module()) || !LEVELS.contains(node.function())
        ) {
          return;
        }
        for (ElixirAst argument : node.arguments()) {
          Set<String> names = SensitiveNames.in(argument);
          if (!names.isEmpty()) {
            findings.add(
              new Finding(
                node.line(),
                "Do not log \"" + String.join("\", \"", names) + "\""
              )
            );
            return;
          }
        }
      });
  }
}
