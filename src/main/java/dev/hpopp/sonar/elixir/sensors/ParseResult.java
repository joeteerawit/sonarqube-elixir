package dev.hpopp.sonar.elixir.sensors;

import java.util.List;

/**
 * Result of parsing an Elixir source file: AST for rules, tokens and comments
 * for metrics, highlighting and duplication detection.
 */
public record ParseResult(
  ElixirAst ast,
  List<Token> tokens,
  List<Token> comments
) {
  // Empty
}
