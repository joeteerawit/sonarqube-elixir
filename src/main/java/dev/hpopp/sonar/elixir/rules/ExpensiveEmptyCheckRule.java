package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;

/** Counting a whole list to know if it is empty is slow. */
public class ExpensiveEmptyCheckRule extends DetectionRule {

  private static final Set<String> COMPARISONS = Set.of(
    "==",
    "===",
    "!=",
    "!==",
    ">"
  );

  public ExpensiveEmptyCheckRule() {
    super("expensive_empty_check");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast.withoutPipes().walk(node -> {
      if (!COMPARISONS.contains(node.type()) || node.children().size() != 2) {
        return;
      }
      ElixirAst zero = node.children().get(1);
      ElixirAst count = node.children().get(0);
      if (!zero.is(ElixirAst.NUMBER) || !zero.value().equals("0")) {
        return;
      }
      if (count.is("length") && count.children().size() == 1) {
        findings.add(
          new Finding(node.line(), "Compare the list with [] instead")
        );
      } else if (count.isCall("Enum", "count")) {
        String better = count.arguments().size() > 1 ? "any?/2" : "empty?/1";
        findings.add(new Finding(node.line(), "Use Enum." + better + " instead"));
      }
    });
  }
}
