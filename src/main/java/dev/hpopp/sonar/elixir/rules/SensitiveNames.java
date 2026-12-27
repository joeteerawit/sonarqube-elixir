package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.Set;
import java.util.TreeSet;

/** Recognizes variables and fields that hold secrets by their name. */
final class SensitiveNames {

  private static final Set<String> NAMES = Set.of(
    "password",
    "passwd",
    "plain_password",
    "current_password",
    "new_password",
    "secret",
    "client_secret",
    "secret_key",
    "secret_key_base",
    "api_key",
    "api_secret",
    "access_token",
    "refresh_token",
    "auth_token",
    "session_token",
    "private_key",
    "credentials"
  );
  /** Calls whose result does not show the secret. */
  private static final Set<String> HARMLESS_CALLS = Set.of(
    "is_nil",
    "is_binary",
    "byte_size",
    "length",
    "if",
    "=="
  );

  private SensitiveNames() {
    // Static helpers
  }

  /** Names of the secrets whose value is part of the given expression. */
  static Set<String> in(ElixirAst expression) {
    Set<String> found = new TreeSet<>();
    collect(expression, found);
    return found;
  }

  private static void collect(ElixirAst node, Set<String> found) {
    boolean readsField = ElixirAst.FIELD.equals(node.value());
    if (node.isVariable() && NAMES.contains(node.type())) {
      found.add(node.type());
    } else if (readsField && NAMES.contains(String.valueOf(node.function()))) {
      found.add(node.function());
    } else if (node.is(ElixirAst.ACCESS)) {
      ElixirAst key = node.children().get(1);
      if (key.value() != null && NAMES.contains(key.value())) {
        found.add(key.value());
      }
    } else if (!HARMLESS_CALLS.contains(node.type()) && !isOtherCall(node)) {
      node.children().forEach(child -> collect(child, found));
    }
  }

  /** An unknown function may mask its argument, except for plain conversions. */
  private static boolean isOtherCall(ElixirAst node) {
    return (
      node.is(ElixirAst.REMOTE_CALL) &&
      !"String".equals(node.module()) &&
      !"Kernel".equals(node.module())
    );
  }
}
