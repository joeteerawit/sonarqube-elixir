package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;

/**
 * MD5 and SHA-1 should not protect passwords, tokens or signatures.
 *
 * Both are fine for cache keys and checksums, so the rule only reports code
 * whose names show that the value is a secret.
 */
public class WeakHashRule extends DetectionRule {

  private static final Set<String> WEAK = Set.of(
    "md4",
    "md5",
    "sha",
    "ripemd160"
  );

  public WeakHashRule() {
    super("weak_hash");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast
      .withoutPipes()
      .walk(node -> {
        if (isWeakHash(node) && node.arguments().stream().anyMatch(this::isSecret)) {
          findings.add(
            new Finding(
              node.line(),
              "Use SHA-256 or stronger, or a password hash such as Argon2 for passwords"
            )
          );
        }
      });
  }

  private boolean isWeakHash(ElixirAst node) {
    if (node.isCall(":erlang", "md5")) {
      return true;
    }
    return (
      node.isCall(":crypto", "hash") &&
      !node.arguments().isEmpty() &&
      node.arguments().get(0).is(ElixirAst.ATOM) &&
      WEAK.contains(node.arguments().get(0).value())
    );
  }

  private boolean isSecret(ElixirAst argument) {
    return !SensitiveNames.in(argument).isEmpty();
  }
}
