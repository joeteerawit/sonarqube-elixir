package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;

/** Appending to a list in a loop copies the whole list each time. */
public class AppendInLoopRule extends DetectionRule {

  public AppendInLoopRule() {
    super("append_in_loop");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast.withoutPipes().walk(node -> {
      if (!node.isCall("Enum", "reduce") || node.arguments().size() != 3) {
        return;
      }
      ElixirAst callback = node.arguments().get(2);
      if (!callback.is("fn")) {
        return;
      }
      for (ElixirAst clause : callback.children()) {
        List<ElixirAst> parameters = clause.children().get(0).children();
        List<ElixirAst> body = clause.children().get(1).blockChildren();
        if (parameters.size() == 2 && !body.isEmpty()) {
          checkResult(body.get(body.size() - 1), parameters.get(1), findings);
        }
      }
    });
  }

  private void checkResult(
    ElixirAst result,
    ElixirAst accumulator,
    List<Finding> findings
  ) {
    if (
      result.is("++") &&
      accumulator.isVariable() &&
      result.children().get(0).sameCode(accumulator) &&
      result.children().get(1).is(ElixirAst.LIST)
    ) {
      findings.add(
        new Finding(
          result.line(),
          "Prepend with [item | " +
            accumulator.type() +
            "] and call Enum.reverse/1 after the loop"
        )
      );
    }
  }
}
