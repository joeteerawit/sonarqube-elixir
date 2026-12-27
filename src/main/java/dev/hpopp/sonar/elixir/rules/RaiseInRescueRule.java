package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;

/** A rescued exception should be raised again with its stack trace. */
public class RaiseInRescueRule extends DetectionRule {

  public RaiseInRescueRule() {
    super("raise_in_rescue");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast.walk(node -> {
      for (ElixirAst clause : node.clauses("rescue")) {
        List<ElixirAst> patterns = clause.children().get(0).children();
        ElixirAst pattern = patterns.isEmpty() ? clause : patterns.get(0);
        ElixirAst error = pattern.is("in") ? pattern.children().get(0) : pattern;
        if (!error.isVariable()) {
          continue;
        }
        clause
          .children()
          .get(1)
          .findAll("raise")
          .stream()
          .filter(raise ->
            raise.children().size() == 1 &&
            raise.children().get(0).sameCode(error)
          )
          .forEach(raise ->
            findings.add(
              new Finding(
                raise.line(),
                "Use \"reraise " +
                  error.type() +
                  ", __STACKTRACE__\" to keep the origin of the error"
              )
            )
          );
      }
    });
  }
}
