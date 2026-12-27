package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirMetrics;
import java.util.List;

/** Functions should not be too hard to follow. */
public class CognitiveComplexityRule extends DetectionRule {

  static final int MAX = 15;

  public CognitiveComplexityRule() {
    super("cognitive_complexity");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    for (ElixirAst function : functions(ast)) {
      int complexity = ElixirMetrics.cognitiveComplexity(function);
      if (complexity > MAX) {
        findings.add(
          new Finding(
            function.line(),
            "Reduce the cognitive complexity of \"" +
              signature(function).type() +
              "\" from " +
              complexity +
              " to the " +
              MAX +
              " allowed"
          )
        );
      }
    }
  }
}
