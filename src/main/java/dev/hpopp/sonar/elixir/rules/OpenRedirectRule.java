package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;

/** Redirects should not go to a URL that comes from the request. */
public class OpenRedirectRule extends RequestDataRule {

  public OpenRedirectRule() {
    super("open_redirect");
  }

  @Override
  void check(ElixirAst node, RequestData data, List<Finding> findings) {
    boolean redirect =
      node.is("redirect") || node.isCall("Phoenix.Controller", "redirect");
    if (!redirect || node.arguments().isEmpty()) {
      return;
    }
    // "to:" only accepts local paths, Phoenix raises for anything else
    node
      .arguments()
      .get(node.arguments().size() - 1)
      .keyword("external")
      .filter(data::contains)
      .ifPresent(url ->
        findings.add(
          new Finding(
            node.line(),
            "Check this URL against a list of allowed hosts before redirecting"
          )
        )
      );
  }
}
