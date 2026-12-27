package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import org.sonar.api.batch.fs.InputFile;

/** Erlang terms should be decoded with the :safe option. */
public class UnsafeDeserializationRule extends DetectionRule {

  public UnsafeDeserializationRule() {
    super("unsafe_deserialization");
  }

  @Override
  public boolean appliesTo(InputFile file) {
    return ElixirRule.isApplicationCode(file);
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast
      .withoutPipes()
      .walk(node -> {
        if (
          node.isCall(":erlang", "binary_to_term") &&
          !node.arguments().isEmpty() &&
          isDynamic(node.arguments().get(0)) &&
          !isRoundTrip(node.arguments().get(0)) &&
          !isSafe(node)
        ) {
          findings.add(
            new Finding(
              node.line(),
              "Pass the :safe option, or use Plug.Crypto.non_executable_binary_to_term/2"
            )
          );
        }
      });
  }

  /** Copies a term on purpose: ":erlang.binary_to_term(:erlang.term_to_binary(x))". */
  private boolean isRoundTrip(ElixirAst argument) {
    return argument.isCall(":erlang", "term_to_binary");
  }

  /** Options that are not a literal list get the benefit of the doubt. */
  private boolean isSafe(ElixirAst call) {
    if (call.arguments().size() < 2) {
      return false;
    }
    ElixirAst options = call.arguments().get(1);
    return (
      !options.is(ElixirAst.LIST) ||
      options.children().stream().anyMatch(option -> option.isAtom("safe"))
    );
  }
}
