package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.List;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;

/**
 * S009: Calls to IO.inspect/1 should be removed before committing.
 *
 * IO.inspect is a debugging tool that should not remain in production code.
 * Walks the AST looking for remote calls to IO.inspect.
 */
public class IoInspectRule implements ElixirRule {

  private static final String KEY = "io_inspect";

  @Override
  public String ruleKey() {
    return KEY;
  }

  @Override
  public boolean appliesTo(InputFile file) {
    return true;
  }

  @Override
  public void analyze(SensorContext context, InputFile file, ElixirAst ast) {
    for (int line : detect(ast)) {
      report(context, file, line, "Remove this IO.inspect call");
    }
  }

  List<Integer> detect(ElixirAst ast) {
    List<Integer> lines = new ArrayList<>();
    ast.withoutPipes().walk(node -> {
      if (node.isCall("IO", "inspect") && isDebugPrint(node.arguments())) {
        lines.add(node.line());
      }
    });
    return lines;
  }

  /**
   * With three arguments the first is a device, and options in a variable
   * belong to a function that prints for its caller.
   */
  private boolean isDebugPrint(List<ElixirAst> arguments) {
    return arguments.size() < 2 ||
      (arguments.size() == 2 && !arguments.get(1).isVariable());
  }
}
