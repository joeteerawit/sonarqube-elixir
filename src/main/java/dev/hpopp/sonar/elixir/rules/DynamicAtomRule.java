package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;

/**
 * Atoms should not be created from request data.
 *
 * Atoms are never garbage collected, so a client that sends new values can
 * fill the atom table and stop the virtual machine.
 */
public class DynamicAtomRule extends RequestDataRule {

  private static final Set<String> ATOM_FUNCTIONS = Set.of(
    "String.to_atom",
    "String.to_unsafe_atom",
    "List.to_atom",
    "List.to_unsafe_atom",
    ":erlang.binary_to_atom",
    ":erlang.list_to_atom",
    "Module.concat"
  );

  public DynamicAtomRule() {
    super("dynamic_atom");
  }

  @Override
  void check(ElixirAst node, RequestData data, List<Finding> findings) {
    boolean fromCall =
      ATOM_FUNCTIONS.contains(node.module() + "." + node.function()) &&
      node.arguments().stream().anyMatch(data::contains);
    boolean fromInterpolation =
      node.is(ElixirAst.INTERPOLATION) &&
      ElixirAst.ATOM.equals(node.value()) &&
      data.contains(node);
    if (fromCall || fromInterpolation) {
      findings.add(
        new Finding(
          node.line(),
          "Do not create atoms from request data, they are never freed"
        )
      );
    }
  }
}
