package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The result of a function without side effects should be used.
 *
 * Data is immutable, so "Map.put(map, :a, 1)" on its own does nothing.
 */
public class UnusedResultRule extends DetectionRule {

  /** Only functions that take no callback, as a callback can have effects. */
  private static final Map<String, Set<String>> PURE = Map.of(
    "Enum",
    Set.of(
      "concat", "count", "drop", "join", "reverse", "sort", "sum",
      "take", "uniq", "zip", "with_index", "member?", "empty?"
    ),
    "Map",
    Set.of(
      "delete", "drop", "from_struct", "get", "has_key?", "keys", "merge",
      "new", "put", "put_new", "take", "to_list", "values"
    ),
    "Keyword",
    Set.of(
      "delete", "drop", "get", "has_key?", "keys", "merge", "put",
      "put_new", "take", "values"
    ),
    "List",
    Set.of(
      "delete", "delete_at", "first", "flatten", "insert_at", "last",
      "replace_at", "wrap"
    ),
    "MapSet",
    Set.of("delete", "difference", "member?", "new", "put", "union"),
    "String",
    Set.of(
      "capitalize", "contains?", "downcase", "ends_with?", "length",
      "replace", "slice", "split", "starts_with?", "trim", "upcase"
    ),
    "Tuple",
    Set.of("delete_at", "insert_at", "to_list")
  );

  public UnusedResultRule() {
    super("unused_result");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast
      .withoutPipes()
      .walk(block -> {
        if (!block.is("__block__")) {
          return;
        }
        List<ElixirAst> statements = block.children();
        for (int i = 0; i < statements.size() - 1; i++) {
          ElixirAst call = statements.get(i);
          Set<String> pure = PURE.getOrDefault(
            String.valueOf(call.module()),
            Set.of()
          );
          if (
            pure.contains(String.valueOf(call.function())) && !hasCallback(call)
          ) {
            findings.add(
              new Finding(
                call.line(),
                "Use the result of " +
                  call.module() +
                  "." +
                  call.function() +
                  ", it does not change its argument"
              )
            );
          }
        }
      });
  }

  private boolean hasCallback(ElixirAst call) {
    return call
      .arguments()
      .stream()
      .anyMatch(argument -> argument.is("fn") || argument.is("&"));
  }
}
