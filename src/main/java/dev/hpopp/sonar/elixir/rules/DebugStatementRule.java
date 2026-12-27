package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import org.sonar.api.batch.fs.InputFile;

/** Breakpoints and dbg calls should not stay in the code. */
public class DebugStatementRule extends DetectionRule {

  public DebugStatementRule() {
    super("debug_statement");
  }

  /** A breakpoint also stops the test suite. */
  @Override
  public boolean appliesTo(InputFile file) {
    return true;
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast.withoutPipes().walk(node -> {
      if (node.isCall("IEx", "pry") || node.isCall("IEx", "break!")) {
        findings.add(
          new Finding(node.line(), "Remove this IEx." + node.function() + " call")
        );
      } else if (
        node.isCall("Kernel", "dbg") ||
        (node.is("dbg") && !node.isVariable() && node.children().size() < 3)
      ) {
        findings.add(new Finding(node.line(), "Remove this dbg call"));
      }
    });
  }
}
