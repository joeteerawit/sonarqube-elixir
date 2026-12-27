package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;
import org.sonar.api.batch.fs.InputFile;

/** Environment variables should be read at run time, not into an attribute. */
public class CompileTimeEnvRule extends DetectionRule {

  private static final Set<String> READERS = Set.of(
    "get_env",
    "fetch_env",
    "fetch_env!"
  );

  public CompileTimeEnvRule() {
    super("compile_time_env");
  }

  @Override
  public boolean appliesTo(InputFile file) {
    return ElixirRule.isCompiledCode(file);
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    for (ElixirAst attribute : ast.findAll("@")) {
      attribute.walk(node -> {
        if (
          "System".equals(node.module()) && READERS.contains(node.function())
        ) {
          findings.add(
            new Finding(
              node.line(),
              "Read this variable in a function or in runtime.exs, its value is fixed at build time here"
            )
          );
        }
      });
    }
  }
}
