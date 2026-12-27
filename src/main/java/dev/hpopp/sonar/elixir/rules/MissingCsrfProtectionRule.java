package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;

/** Routers that use sessions should check CSRF tokens. */
public class MissingCsrfProtectionRule extends DetectionRule {

  public MissingCsrfProtectionRule() {
    super("missing_csrf_protection");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    // Pipelines are often split, so protection anywhere in the router counts
    if (hasPlug(ast, "protect_from_forgery")) {
      return;
    }
    for (ElixirAst pipeline : ast.findAll("pipeline")) {
      if (hasPlug(pipeline, "fetch_session")) {
        findings.add(
          new Finding(
            pipeline.line(),
            "Add \"plug :protect_from_forgery\" to this pipeline"
          )
        );
      }
    }
  }

  private boolean hasPlug(ElixirAst ast, String name) {
    return ast
      .findAll("plug")
      .stream()
      .anyMatch(plug ->
        !plug.children().isEmpty() && plug.children().get(0).isAtom(name)
      );
  }
}
