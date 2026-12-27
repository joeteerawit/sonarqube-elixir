package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Base for rules about request data that reaches a dangerous call.
 *
 * Follows values inside one function. Request data is a variable called
 * "params", a value matched from a map with string keys in the function head
 * ("%{"id" => id}"), and the request fields of "conn". It keeps being request
 * data through assignments, string functions and decoding, but not through
 * other calls: those are trusted, to keep false positives low.
 */
abstract class RequestDataRule extends DetectionRule {

  private static final Set<String> CONN_FIELDS = Set.of(
    "params",
    "query_params",
    "body_params",
    "path_params",
    "cookies",
    "req_cookies",
    "req_headers",
    "query_string",
    "request_path"
  );
  /** Background jobs get string keys too, but from the application itself. */
  private static final Set<String> JOB_FUNCTIONS = Set.of(
    "perform",
    "process",
    "backoff",
    "timeout"
  );
  private static final Set<String> TRANSPARENT_MODULES = Set.of(
    "Map",
    "Keyword",
    "Access",
    "List",
    "Base",
    "URI",
    "JSON",
    "Jason",
    "Poison"
  );
  private static final Set<String> TRANSPARENT_LOCALS = Set.of(
    "to_string",
    "to_charlist",
    "hd",
    "elem",
    "get_in"
  );
  private static final Set<String> TRANSPARENT_STRING_FUNCTIONS = Set.of(
    "trim",
    "trim_leading",
    "trim_trailing",
    "downcase",
    "upcase",
    "capitalize",
    "replace",
    "replace_prefix",
    "replace_suffix",
    "split",
    "slice",
    "to_charlist"
  );

  RequestDataRule(String key) {
    super(key);
  }

  /** Checks one call. Pipes are already rewritten to plain arguments. */
  abstract void check(ElixirAst call, RequestData data, List<Finding> findings);

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    for (ElixirAst function : functions(ast.withoutPipes())) {
      boolean macro = function.type().startsWith("defmacro");
      if (!macro && !JOB_FUNCTIONS.contains(signature(function).type())) {
        RequestData data = new RequestData(function);
        visit(function.section("do").orElseThrow(), data, findings);
      }
    }
  }

  private void visit(ElixirAst node, RequestData data, List<Finding> findings) {
    if (node.is("case") && node.children().size() == 2) {
      ElixirAst subject = node.children().get(0);
      visit(subject, data, findings);
      for (ElixirAst clause : node.clauses("do")) {
        if (data.contains(subject)) {
          data.bind(clause.children().get(0));
        }
        visit(clause.children().get(1), data, findings);
      }
      return;
    }
    for (ElixirAst child : node.children()) {
      visit(child, data, findings);
    }
    if (node.is("=") || node.is("<-")) {
      data.assign(node.children().get(0), node.children().get(1));
    }
    check(node, data, findings);
  }

  /** The variables that hold request data at one point of a function. */
  static final class RequestData {

    private final Set<String> names = new HashSet<>();
    private final Set<String> validated = new HashSet<>();

    RequestData(ElixirAst function) {
      // "x in @allowed" anywhere means that the author checks x
      function.walk(node -> {
        if (node.is("in")) {
          validated.addAll(variables(node.children().get(0)));
        }
      });
      for (ElixirAst parameter : signature(function).children()) {
        parameter.walk(node -> {
          if (node.isVariable() && node.is("params")) {
            names.add("params");
          } else if (
            node.is("=>") && node.children().get(0).is(ElixirAst.STRING)
          ) {
            bind(node.children().get(1));
          }
        });
      }
    }

    void assign(ElixirAst pattern, ElixirAst value) {
      if (contains(value)) {
        bind(pattern);
      } else if (pattern.isVariable()) {
        names.remove(pattern.type());
      }
    }

    void bind(ElixirAst pattern) {
      if (pattern.is("%")) {
        // Plug builds the fields of structs such as %Plug.Upload{path: path}
        return;
      }
      if (pattern.isVariable() && !pattern.type().startsWith("_")) {
        names.add(pattern.type());
      }
      pattern.children().forEach(this::bind);
    }

    /** True when the value of this expression comes from the request. */
    boolean contains(ElixirAst node) {
      if (node.isVariable()) {
        return names.contains(node.type()) && !validated.contains(node.type());
      }
      if (node.is(ElixirAst.ACCESS)) {
        return contains(node.children().get(0));
      }
      if (
        node.is(ElixirAst.INTERPOLATION) ||
        node.is("<>") ||
        node.is("++") ||
        node.is("||") ||
        node.is(ElixirAst.TUPLE) ||
        node.is(ElixirAst.LIST)
      ) {
        return anyOf(node.children());
      }
      if (TRANSPARENT_LOCALS.contains(node.type())) {
        return firstOf(node.children());
      }
      if ("get_req_header".equals(node.type())) {
        return true;
      }
      if (node.isCall("Plug.Conn", "get_req_header")) {
        return true;
      }
      if (ElixirAst.FIELD.equals(node.value())) {
        ElixirAst receiver = node.children().get(0).children().get(0);
        return receiver.is("conn")
          ? CONN_FIELDS.contains(node.function())
          : contains(receiver);
      }
      if (node.module() == null) {
        return false;
      }
      boolean transparent =
        TRANSPARENT_MODULES.contains(node.module()) ||
        ("String".equals(node.module()) &&
          TRANSPARENT_STRING_FUNCTIONS.contains(node.function()));
      // Only the first argument: "Map.get(@allowed, key)" is a safe lookup
      return (
        (transparent && firstOf(node.arguments())) ||
        ((node.isCall("Path", "join") || node.isCall("Path", "expand")) &&
          anyOf(node.arguments()))
      );
    }

    private boolean firstOf(List<ElixirAst> nodes) {
      return !nodes.isEmpty() && contains(nodes.get(0));
    }

    private boolean anyOf(List<ElixirAst> nodes) {
      return nodes.stream().anyMatch(this::contains);
    }
  }
}
