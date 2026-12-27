package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;

/**
 * S005: Function, macro, and guard names should be written in snake_case.
 *
 * Walks the AST looking for def, defp, defmacro, defmacrop, defguard, and
 * defguardp nodes and checks whether the declared name follows snake_case
 * conventions.
 */
public class FunctionNameRule implements ElixirRule {

  private static final String KEY = "function_names";

  private static final Set<String> DEFINITION_TYPES = Set.of(
    "def",
    "defp",
    "defmacro",
    "defmacrop",
    "defguard",
    "defguardp"
  );

  private static final Pattern SNAKE_CASE = Pattern.compile(
    "^[\\p{Ll}\\p{Lo}_][\\p{Ll}\\p{Lo}\\p{M}\\p{N}_]*[?!]?$"
  );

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
    for (Finding finding : detect(ast)) {
      report(context, file, finding.line(), "Rename \"" + finding.name() + "\" to use snake_case");
    }
  }

  List<Finding> detect(ElixirAst ast) {
    List<Finding> findings = new ArrayList<>();
    Set<String> reported = new HashSet<>();
    ast.walk(node -> {
      if (!DEFINITION_TYPES.contains(node.type())) {
        return;
      }
      List<ElixirAst> children = node.children();
      if (children.isEmpty()) {
        return;
      }

      ElixirAst head = children.get(0);
      if ("when".equals(head.type()) && !head.children().isEmpty()) {
        head = head.children().get(0);
      }
      String name = head.type();
      if (!isPlainName(name) || isDunderName(name)) {
        return;
      }
      // One issue per function, not one per clause
      if (!SNAKE_CASE.matcher(name).matches() && reported.add(name)) {
        findings.add(new Finding(name, node.line()));
      }
    });
    return findings;
  }

  /** Operators and sigils ("sigil_H") have names that Elixir prescribes. */
  private boolean isPlainName(String name) {
    return (
      Character.isLetter(name.charAt(0)) && !name.startsWith("sigil_")
    ) || name.startsWith("_");
  }

  /** Names surrounded by double underscores are Elixir internals (e.g. __using__). */
  private boolean isDunderName(String name) {
    return name.startsWith("__") && name.endsWith("__");
  }

  record Finding(String name, int line) {}
}
