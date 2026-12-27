package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;

/** File paths should not be built from request data. */
public class PathTraversalRule extends RequestDataRule {

  private static final Set<String> FILE_FUNCTIONS = Set.of(
    "read",
    "read!",
    "stream!",
    "open",
    "open!",
    "write",
    "write!",
    "rm",
    "rm!",
    "rm_rf",
    "rm_rf!",
    "cp",
    "cp!",
    "ls",
    "ls!"
  );

  public PathTraversalRule() {
    super("path_traversal");
  }

  @Override
  void check(ElixirAst node, RequestData data, List<Finding> findings) {
    boolean opensFile =
      "File".equals(node.module()) &&
      FILE_FUNCTIONS.contains(node.function()) &&
      !node.arguments().isEmpty() &&
      data.contains(node.arguments().get(0));
    boolean sendsFile =
      (node.is("send_file") || node.isCall("Plug.Conn", "send_file")) &&
      node.arguments().size() > 2 &&
      data.contains(node.arguments().get(2));
    if (opensFile || sendsFile) {
      findings.add(
        new Finding(
          node.line(),
          "Validate this path with Path.safe_relative/2, it comes from the request"
        )
      );
    }
  }
}
