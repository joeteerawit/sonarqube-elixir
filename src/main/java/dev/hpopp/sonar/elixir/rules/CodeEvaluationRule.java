package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;
import org.sonar.api.batch.fs.InputFile;

/** Code should not be built and evaluated at run time. */
public class CodeEvaluationRule extends DetectionRule {

  private static final Set<String> EVAL_FUNCTIONS = Set.of(
    "Code.eval_string",
    "Code.compile_string"
  );

  public CodeEvaluationRule() {
    super("code_evaluation");
  }

  @Override
  public boolean appliesTo(InputFile file) {
    return ElixirRule.isApplicationCode(file);
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    for (ElixirAst function : functions(ast.withoutPipes())) {
      if (function.type().startsWith("defmacro")) {
        continue;
      }
      function.walk(node -> {
        if (
          EVAL_FUNCTIONS.contains(node.module() + "." + node.function()) &&
          !node.arguments().isEmpty() &&
          isDynamic(node.arguments().get(0))
        ) {
          findings.add(
            new Finding(
              node.line(),
              "Make sure that evaluating this code is safe, it has full access to the system"
            )
          );
        }
      });
    }
  }
}
