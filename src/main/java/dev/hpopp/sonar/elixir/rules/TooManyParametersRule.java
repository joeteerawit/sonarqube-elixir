package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Functions should not have too many parameters. */
public class TooManyParametersRule extends DetectionRule {

  static final int MAX = 7;

  public TooManyParametersRule() {
    super("too_many_parameters");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    for (ElixirAst module : ast.findAll("defmodule")) {
      Set<String> reported = new HashSet<>();
      for (ElixirAst function : functions(module)) {
        ElixirAst signature = signature(function);
        int count = signature.children().size();
        // One issue per function, not one per clause
        if (count > MAX && reported.add(signature.type() + "/" + count)) {
          Finding finding = new Finding(
            function.line(),
            "\"" +
              signature.type() +
              "\" has " +
              count +
              " parameters, more than the " +
              MAX +
              " allowed"
          );
          if (!findings.contains(finding)) {
            findings.add(finding);
          }
        }
      }
    }
  }
}
