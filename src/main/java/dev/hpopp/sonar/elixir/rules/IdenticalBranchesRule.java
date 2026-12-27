package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.List;

/** The branches of a conditional should not all do the same. */
public class IdenticalBranchesRule extends DetectionRule {

  public IdenticalBranchesRule() {
    super("identical_branches");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast.walk(node -> {
      List<ElixirAst> branches = new ArrayList<>();
      if (node.is("if") || node.is("unless")) {
        node.section("do").ifPresent(branches::add);
        node.section("else").ifPresent(branches::add);
      } else if (node.is("cond")) {
        node
          .clauses("do")
          .forEach(clause -> branches.add(clause.children().get(1)));
      }
      if (
        branches.size() > 1 &&
        branches.stream().allMatch(b -> b.sameCode(branches.get(0)))
      ) {
        findings.add(
          new Finding(
            node.line(),
            "Remove this \"" + node.type() + "\" or edit its identical branches"
          )
        );
      }
    });
  }
}
