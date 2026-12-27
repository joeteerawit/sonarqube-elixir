package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;

/** Both sides of an operator should not be the same. */
public class IdenticalOperandsRule extends DetectionRule {

  private static final Set<String> OPERATORS = Set.of(
    "==",
    "!=",
    "===",
    "!==",
    "<",
    ">",
    "<=",
    ">=",
    "-",
    "/",
    "and",
    "or",
    "&&",
    "||"
  );
  private static final Set<String> TYPES = Set.of(
    "spec",
    "type",
    "typep",
    "opaque",
    "callback",
    "macrocallback"
  );
  private static final Set<String> DEFINITIONS = Set.of(
    "def",
    "defp",
    "defmacro",
    "defmacrop",
    "quote"
  );

  public IdenticalOperandsRule() {
    super("identical_operands");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    if (DEFINITIONS.contains(ast.type())) {
      // The head of "def a == a" is a pattern, not a comparison
      ast.section("do").ifPresent(body -> detect(body, findings));
      return;
    }
    if (ast.is("@") && TYPES.contains(ast.children().get(0).type())) {
      return;
    }
    if (OPERATORS.contains(ast.type()) && ast.children().size() == 2) {
      ElixirAst left = ast.children().get(0);
      if (isPlainValue(left) && left.sameCode(ast.children().get(1))) {
        findings.add(
          new Finding(
            ast.line(),
            "Correct one of the identical sides of \"" + ast.type() + "\""
          )
        );
      }
    }
    ast.children().forEach(child -> detect(child, findings));
  }

  /** Calls can return something else each time, variables and fields cannot. */
  private boolean isPlainValue(ElixirAst node) {
    return (
      node.isVariable() ||
      node.is("@") ||
      (ElixirAst.FIELD.equals(node.value()) &&
        node.module() == null &&
        isPlainValue(node.children().get(0).children().get(0)))
    );
  }
}
