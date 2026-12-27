package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;

/** TLS certificates should be verified. */
public class TlsVerificationRule extends DetectionRule {

  public TlsVerificationRule() {
    super("tls_verification_disabled");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast.walk(node -> {
      boolean pair =
        node.is(ElixirAst.KEYWORD_PAIR) &&
        "verify".equals(node.value()) &&
        node.children().get(0).isAtom("verify_none");
      boolean tuple =
        node.is(ElixirAst.TUPLE) &&
        node.children().size() == 2 &&
        node.children().get(0).isAtom("verify") &&
        node.children().get(1).isAtom("verify_none");
      if (pair || tuple) {
        findings.add(
          new Finding(
            node.line(),
            "Use verify: :verify_peer, anyone can impersonate the server now"
          )
        );
      }
    });
  }
}
