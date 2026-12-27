package dev.hpopp.sonar.elixir.sensors;

import dev.hpopp.sonar.elixir.sensors.Token.Kind;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Size and complexity of a parsed file, or of one function. */
public final class ElixirMetrics {

  public static final Set<String> FUNCTIONS = Set.of(
    "def",
    "defp",
    "defmacro",
    "defmacrop"
  );
  private static final Set<String> MODULES = Set.of(
    "defmodule",
    "defprotocol",
    "defimpl"
  );
  private static final Set<String> BOOLEAN_OPERATORS = Set.of(
    "and",
    "or",
    "&&",
    "||"
  );
  private static final Set<String> DOCS = Set.of("doc", "moduledoc", "typedoc");

  private ElixirMetrics() {
    // Static helpers
  }

  /** Lines with code. Documentation strings count as comments. */
  static Set<Integer> codeLines(ParseResult result) {
    Set<Integer> lines = new TreeSet<>();
    List<Token> tokens = result.tokens();
    for (int i = 0; i < tokens.size(); i++) {
      if (!tokens.get(i).is(Kind.EOL) && !isDocumentation(tokens, i)) {
        addLines(lines, tokens.get(i));
      }
    }
    return lines;
  }

  static Set<Integer> commentLines(ParseResult result) {
    Set<Integer> lines = new TreeSet<>();
    result.comments().forEach(comment -> addLines(lines, comment));
    for (int i = 0; i < result.tokens().size(); i++) {
      if (isDocumentation(result.tokens(), i)) {
        addLines(lines, result.tokens().get(i));
      }
    }
    lines.removeAll(codeLines(result));
    return lines;
  }

  /** True for the string of "@doc", "@moduledoc" and "@typedoc". */
  static boolean isDocumentation(List<Token> tokens, int i) {
    Token token = tokens.get(i);
    return (
      (token.is(Kind.STRING) || token.is(Kind.SIGIL)) &&
      i > 1 &&
      DOCS.contains(tokens.get(i - 1).text()) &&
      tokens.get(i - 2).is(Kind.AT)
    );
  }

  private static void addLines(Set<Integer> lines, Token token) {
    for (int line = token.line(); line <= token.endLine(); line++) {
      lines.add(line);
    }
  }

  static int functions(ElixirAst ast) {
    return count(ast, FUNCTIONS);
  }

  static int modules(ElixirAst ast) {
    return count(ast, MODULES);
  }

  private static int count(ElixirAst ast, Set<String> types) {
    int[] total = { 0 };
    ast.walk(node -> {
      if (types.contains(node.type()) && !node.isVariable()) {
        total[0]++;
      }
    });
    return total[0];
  }

  /** Cyclomatic complexity: one per function and one per extra path. */
  static int complexity(ElixirAst ast) {
    int[] total = { 0 };
    ast.walk(node -> {
      if (node.isVariable()) {
        return;
      }
      String type = node.type();
      if (FUNCTIONS.contains(type) || BOOLEAN_OPERATORS.contains(type)) {
        total[0]++;
      }
      total[0] += switch (type) {
        case "if", "unless", "for" -> 1;
        case "case", "cond", "receive" -> extraPaths(node.clauses("do"));
        case "with" -> node.clauses("else").size();
        case "fn" -> extraPaths(node.children());
        default -> 0;
      };
      total[0] += node.clauses("rescue").size() + node.clauses("catch").size();
    });
    return total[0];
  }

  private static int extraPaths(List<ElixirAst> clauses) {
    return Math.max(0, clauses.size() - 1);
  }

  /**
   * Cognitive complexity, after the SonarSource white paper: each break in the
   * linear flow costs one, plus one for each level it is nested in.
   */
  public static int cognitiveComplexity(ElixirAst ast) {
    return cognitive(ast, 0, null);
  }

  private static int cognitive(ElixirAst node, int nesting, String operator) {
    String type = node.type();
    int cost = 0;
    int inner = nesting;
    String chain = null;

    if (node.isVariable()) {
      return 0;
    }
    switch (type) {
      case "if", "unless", "case", "for", "receive" -> {
        cost = 1 + nesting;
        inner++;
      }
      case "cond" -> {
        cost = 1 + nesting + extraPaths(node.clauses("do"));
        inner++;
      }
      case "with" -> cost = node.clauses("else").isEmpty() ? 0 : 1 + nesting;
      case "fn" -> inner++;
      case "and", "or", "&&", "||" -> {
        chain = type;
        cost = type.equals(operator) ? 0 : 1;
      }
      default -> {
        // Linear code
      }
    }
    if (type.equals("if") || type.equals("unless")) {
      cost += node.section("else").isPresent() ? 1 : 0;
    }
    if (node.section("rescue").isPresent() || node.section("catch").isPresent()) {
      cost += 1 + nesting;
    }
    for (ElixirAst child : node.children()) {
      cost += cognitive(child, inner, chain);
    }
    return cost;
  }
}
