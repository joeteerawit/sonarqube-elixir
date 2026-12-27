package dev.hpopp.sonar.elixir.sensors;

import dev.hpopp.sonar.elixir.sensors.Token.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parses Elixir source code into an {@link ElixirAst}, without needing an Elixir installation.
 *
 * <p>An operator precedence parser that follows elixir_parser.yrl of Elixir 1.20. It accepts some
 * code the compiler rejects, as its input is code that already compiles.
 */
public class ElixirParser {

  /** Binding power of binary operators. Higher binds tighter. */
  private static final Map<String, Integer> PRECEDENCE = Map.ofEntries(
    Map.entry("<-", 40),
    Map.entry("\\\\", 40),
    Map.entry("when", 50),
    Map.entry("::", 60),
    Map.entry("|", 70),
    Map.entry("=", 100),
    Map.entry("||", 120),
    Map.entry("|||", 120),
    Map.entry("or", 120),
    Map.entry("&&", 130),
    Map.entry("&&&", 130),
    Map.entry("and", 130),
    Map.entry("==", 140),
    Map.entry("!=", 140),
    Map.entry("=~", 140),
    Map.entry("===", 140),
    Map.entry("!==", 140),
    Map.entry("<", 150),
    Map.entry(">", 150),
    Map.entry("<=", 150),
    Map.entry(">=", 150),
    Map.entry("in", 170),
    Map.entry("not in", 170),
    Map.entry("^^^", 180),
    Map.entry("//", 190),
    Map.entry("++", 200),
    Map.entry("--", 200),
    Map.entry("+++", 200),
    Map.entry("---", 200),
    Map.entry("<>", 200),
    Map.entry("..", 200),
    Map.entry("+", 210),
    Map.entry("-", 210),
    Map.entry("*", 220),
    Map.entry("/", 220),
    Map.entry("**", 230)
  );

  /** Precedence of "|>" and the other arrow operators. */
  private static final int ARROW = 160;
  private static final int PIPE = 70;
  private static final int CAPTURE = 90;
  private static final Set<Integer> RIGHT_ASSOCIATIVE = Set.of(
    50, 60, 70, 100, 190, 200
  );

  private static final Token EOF = new Token(
    Kind.EOL, "end of file", 0, 0, 0, 0, List.of()
  );

  private final List<Token> tokens;
  private int index;
  /** Inside "foo a, b" a "do" belongs to foo, not to the arguments. */
  private boolean doBelongsToOuterCall;

  private ElixirParser(List<Token> tokens) {
    this.tokens = tokens;
  }

  /** Throws {@link ElixirSyntaxException} when the source is not valid Elixir. */
  public static ParseResult parse(String source) {
    ElixirLexer lexer = new ElixirLexer(source);
    List<Token> tokens = lexer.tokenize();
    ElixirAst ast = new ElixirParser(tokens).parseProgram();
    return new ParseResult(ast, tokens, lexer.comments());
  }

  private ElixirAst parseProgram() {
    ElixirAst body = parseBody(null);
    if (!atEnd()) {
      throw unexpected();
    }
    return body;
  }

  // Blocks and clauses

  /**
   * Parses expressions, or "pattern -> body" clauses, up to a closing token. Clauses give a list
   * of "->" nodes, more than one expression gives a "__block__".
   */
  private ElixirAst parseBody(Token opening) {
    boolean saved = doBelongsToOuterCall;
    doBelongsToOuterCall = false;
    List<ElixirAst> clauses = new ArrayList<>();
    List<ElixirAst> body = new ArrayList<>();
    Token arrow = null;
    ElixirAst patterns = null;
    Token first = peek();

    skipSeparators();
    while (!atBodyEnd()) {
      if (atClause()) {
        if (arrow != null) {
          clauses.add(clause(arrow, patterns, body));
          body = new ArrayList<>();
        }
        patterns = parseClausePatterns();
        arrow = expect(Kind.STAB);
        skipSeparators();
        continue;
      }
      body.add(parseExpression(0));
      if (!atBodyEnd() && !skipSeparators()) {
        throw unexpected();
      }
    }

    doBelongsToOuterCall = saved;
    if (arrow != null) {
      clauses.add(clause(arrow, patterns, body));
      return node(ElixirAst.LIST, opening == null ? first : opening, clauses);
    }
    return block(opening == null ? first : opening, body);
  }

  private ElixirAst clause(
    Token arrow,
    ElixirAst patterns,
    List<ElixirAst> body
  ) {
    return node("->", arrow, List.of(patterns, block(arrow, body)));
  }

  private ElixirAst block(Token at, List<ElixirAst> body) {
    return body.size() == 1 ? body.get(0) : node("__block__", at, body);
  }

  /** Looks ahead for a "->" that belongs to the current expression. */
  private boolean atClause() {
    return hasArrow(index);
  }

  private boolean hasArrow(int from) {
    int depth = 0;
    for (int i = from; i < tokens.size(); i++) {
      switch (tokens.get(i).kind()) {
        case OPEN, FN, DO -> depth++;
        case CLOSE, END -> {
          if (depth-- == 0) {
            return false;
          }
        }
        case STAB -> {
          if (depth == 0) {
            return true;
          }
        }
        case EOL, SEMICOLON, BLOCK_KEYWORD -> {
          if (depth == 0) {
            return false;
          }
        }
        default -> {
          // keep looking
        }
      }
    }
    return false;
  }

  private ElixirAst parseClausePatterns() {
    Token start = peek();
    List<ElixirAst> patterns = new ArrayList<>();
    if (!start.is(Kind.STAB)) {
      if (atParenthesizedPatterns()) {
        next();
        patterns.addAll(parseArguments(")"));
      } else {
        patterns.addAll(parseOpenArguments());
      }
    }
    if (peek().is(Kind.BINARY_OP, "when")) {
      Token when = next();
      skipEol();
      patterns.add(parseExpression(0));
      patterns = List.of(node("when", when, patterns));
    } else if (patterns.size() > 1) {
      // "a, b when c" guards all the patterns, not only the last one
      ElixirAst last = patterns.get(patterns.size() - 1);
      if (last.type().equals("when")) {
        patterns.remove(patterns.size() - 1);
        patterns.addAll(last.children());
        patterns = List.of(last.withChildren(patterns));
      }
    }
    return node(ElixirAst.LIST, start, patterns);
  }

  /** True for "(a, b) ->" and "(a, b) when c ->", false for "(a + b) * c ->". */
  private boolean atParenthesizedPatterns() {
    if (!peek().is(Kind.OPEN, "(") || hasArrow(index + 1)) {
      return false;
    }
    int depth = 0;
    int i = index;
    do {
      switch (tokens.get(i).kind()) {
        case OPEN, FN, DO -> depth++;
        case CLOSE, END -> depth--;
        default -> {
          // keep looking
        }
      }
      i++;
    } while (depth > 0);
    Token after = i < tokens.size() ? tokens.get(i) : EOF;
    return after.is(Kind.STAB) || after.is(Kind.BINARY_OP, "when");
  }

  private ElixirAst parseDoBlock() {
    Token start = expect(Kind.DO);
    List<ElixirAst> sections = new ArrayList<>();
    sections.add(pair(start, "do", parseBody(start)));
    while (peek().is(Kind.BLOCK_KEYWORD)) {
      Token section = next();
      sections.add(pair(section, section.text(), parseBody(section)));
    }
    expect(Kind.END);
    return node(ElixirAst.KEYWORD_LIST, start, sections);
  }

  // Operators

  private ElixirAst parseExpression(int minPrecedence) {
    return parseOperators(parseOperand(), minPrecedence);
  }

  private ElixirAst parseOperators(ElixirAst operand, int minPrecedence) {
    ElixirAst left = operand;
    while (peek().is(Kind.BINARY_OP) || peek().is(Kind.DUAL_OP)) {
      Token op = peek();
      int precedence = PRECEDENCE.getOrDefault(op.text(), ARROW);
      if (precedence < minPrecedence) {
        break;
      }
      next();
      skipEol();
      ElixirAst right;
      if (op.text().equals("when") && peek().is(Kind.KEYWORD_KEY)) {
        right = parseKeywords();
      } else {
        boolean rightAssociative = RIGHT_ASSOCIATIVE.contains(precedence);
        right = parseExpression(rightAssociative ? precedence : precedence + 1);
      }
      left = binary(left, op, right);
    }
    return left;
  }

  private ElixirAst binary(ElixirAst left, Token op, ElixirAst right) {
    boolean negated =
      left.children().size() == 1 &&
      (left.type().equals("not") || left.type().equals("!"));
    if (op.text().equals("in") && negated) {
      // "not a in b" means "not (a in b)"
      ElixirAst in = node("in", op, List.of(left.children().get(0), right));
      return left.withChildren(List.of(in));
    }
    if (op.text().equals("not in")) {
      return node("not", op, List.of(node("in", op, List.of(left, right))));
    }
    if (op.text().equals("//") && left.type().equals("..")) {
      List<ElixirAst> bounds = new ArrayList<>(left.children());
      bounds.add(right);
      return new ElixirAst(
        "..//", left.line(), left.column(), right.endLine(), bounds, null
      );
    }
    return node(op.text(), op, List.of(left, right));
  }

  private ElixirAst parseOperand() {
    Token token = peek();
    switch (token.kind()) {
      case UNARY_OP, DUAL_OP:
        next();
        skipEol();
        return node(token.text(), token, List.of(parseOperand()));
      case CAPTURE:
        next();
        skipEol();
        return node("&", token, List.of(parseExpression(CAPTURE + 1)));
      case ELLIPSIS:
        next();
        return startsArgument(peek())
          ? node("...", token, List.of(parseExpression(CAPTURE + 1)))
          : node("...", token, List.of());
      case BINARY_OP:
        if (token.text().equals("..")) {
          next();
          return node("..", token, List.of());
        }
        if (token.text().equals("//")) {
          // "&//2" captures the division operator
          next();
          ElixirAst slash = variable("/", token);
          return node("/", token, List.of(slash, parseOperand()));
        }
        throw unexpected();
      case AT:
        next();
        skipEol();
        return parsePostfix(node("@", token, List.of(parseAttribute())));
      case IDENTIFIER, OP_IDENTIFIER, PAREN_IDENTIFIER, BRACKET_IDENTIFIER:
        next();
        return parseCall(token, null);
      default:
        return parsePostfix(parseLiteral());
    }
  }

  /** What follows "@": binds tighter than the dot, so "@foo.bar" is "(@foo).bar". */
  private ElixirAst parseAttribute() {
    Token token = peek();
    return switch (token.kind()) {
      case BRACKET_IDENTIFIER -> variable(next().text(), token);
      case PAREN_IDENTIFIER -> {
        next();
        yield call(token, null, parseParenthesized());
      }
      case IDENTIFIER, OP_IDENTIFIER -> {
        next();
        yield startsArgument(token, peek())
          ? parseCall(token, null)
          : variable(token.text(), token);
      }
      default -> parseLiteral();
    };
  }

  // Calls

  /** Parses the rest of "name" or "receiver.name", after the name. */
  private ElixirAst parseCall(Token name, ElixirAst dot) {
    if (name.is(Kind.PAREN_IDENTIFIER)) {
      return parseAfterParentheses(call(name, dot, parseParenthesized()), name);
    }
    if (name.is(Kind.BRACKET_IDENTIFIER)) {
      return parsePostfix(callWithoutArguments(name, dot));
    }
    List<ElixirAst> arguments = List.of();
    boolean hasArguments = startsArgument(name, peek());
    if (hasArguments) {
      boolean saved = doBelongsToOuterCall;
      doBelongsToOuterCall = true;
      arguments = parseOpenArguments();
      doBelongsToOuterCall = saved;
    }
    if (atOwnDoBlock()) {
      arguments = new ArrayList<>(arguments);
      arguments.add(parseDoBlock());
      return call(name, dot, arguments);
    }
    return hasArguments
      ? call(name, dot, arguments)
      : parsePostfix(callWithoutArguments(name, dot));
  }

  /** Handles "foo(a)(b)" and a do block after a call with parentheses. */
  private ElixirAst parseAfterParentheses(ElixirAst first, Token name) {
    ElixirAst result = first;
    while (peek().is(Kind.OPEN, "(")) {
      List<ElixirAst> children = new ArrayList<>(List.of(result));
      children.addAll(parseParenthesized());
      result = node(ElixirAst.REMOTE_CALL, name, children);
    }
    if (atOwnDoBlock()) {
      List<ElixirAst> children = new ArrayList<>(result.children());
      children.add(parseDoBlock());
      return new ElixirAst(
        result.type(),
        result.line(),
        result.column(),
        previous().endLine(),
        children,
        null
      );
    }
    return parsePostfix(result);
  }

  private boolean atOwnDoBlock() {
    return !doBelongsToOuterCall && peek().is(Kind.DO);
  }

  private ElixirAst call(Token name, ElixirAst dot, List<ElixirAst> arguments) {
    if (dot == null) {
      return node(name.text(), name, arguments);
    }
    List<ElixirAst> children = new ArrayList<>(List.of(dot));
    children.addAll(arguments);
    return node(ElixirAst.REMOTE_CALL, name, children);
  }

  private ElixirAst callWithoutArguments(Token name, ElixirAst dot) {
    return dot == null
      ? variable(name.text(), name)
      : leaf(ElixirAst.REMOTE_CALL, name, List.of(dot), ElixirAst.FIELD);
  }

  /** Parses ".name", ".(args)", ".{A, B}" and "[key]" after an expression. */
  private ElixirAst parsePostfix(ElixirAst operand) {
    ElixirAst left = operand;
    while (true) {
      Token token = peek();
      if (token.is(Kind.OPEN, "[")) {
        next();
        List<ElixirAst> children = new ArrayList<>(List.of(left));
        children.addAll(parseArguments("]"));
        left = node(ElixirAst.ACCESS, token, children);
      } else if (token.is(Kind.DOT_CALL)) {
        next();
        ElixirAst dot = node(".", token, List.of(left));
        return parseAfterParentheses(
          call(token, dot, parseParenthesized()),
          token
        );
      } else if (token.is(Kind.DOT)) {
        next();
        Token name = next();
        switch (name.kind()) {
          case ALIAS -> left = alias(left, token, name);
          case OPEN -> {
            ElixirAst container = atom("{}", name);
            ElixirAst dot = node(".", token, List.of(left, container));
            List<ElixirAst> children = new ArrayList<>(List.of(dot));
            children.addAll(parseArguments("}"));
            left = node(ElixirAst.REMOTE_CALL, token, children);
          }
          case IDENTIFIER, OP_IDENTIFIER, PAREN_IDENTIFIER, BRACKET_IDENTIFIER -> {
            ElixirAst function = atom(name.text(), name);
            return parseCall(name, node(".", token, List.of(left, function)));
          }
          default -> {
            index--;
            throw unexpected();
          }
        }
      } else {
        return left;
      }
    }
  }

  private ElixirAst alias(ElixirAst left, Token dot, Token name) {
    ElixirAst segment = atom(name.text(), name);
    if (!left.type().equals("__aliases__")) {
      return node("__aliases__", dot, List.of(left, segment));
    }
    List<ElixirAst> segments = new ArrayList<>(left.children());
    segments.add(segment);
    return left.withChildren(segments);
  }

  private boolean startsArgument(Token name, Token next) {
    return next.is(Kind.DUAL_OP)
      ? name.is(Kind.OP_IDENTIFIER)
      : startsArgument(next);
  }

  private static boolean startsArgument(Token token) {
    return switch (token.kind()) {
      case
        IDENTIFIER,
        OP_IDENTIFIER,
        PAREN_IDENTIFIER,
        BRACKET_IDENTIFIER,
        KEYWORD_KEY,
        ALIAS,
        ATOM,
        STRING,
        CHARLIST,
        SIGIL,
        NUMBER,
        UNARY_OP,
        AT,
        CAPTURE,
        CAPTURE_INT,
        ELLIPSIS,
        OPEN,
        PERCENT,
        FN -> true;
      default -> false;
    };
  }

  // Arguments and containers

  private List<ElixirAst> parseParenthesized() {
    expect(Kind.OPEN);
    return parseArguments(")");
  }

  /** Parses "a, b, c: d" as three arguments, up to and including the closing bracket. */
  private List<ElixirAst> parseArguments(String close) {
    return parseCommaSeparated(close, false);
  }

  /** Like parseArguments, but "c: d" is one more item, not a keyword list of its own. */
  private List<ElixirAst> parseItems(String close) {
    return parseCommaSeparated(close, true);
  }

  private List<ElixirAst> parseCommaSeparated(String close, boolean flat) {
    boolean saved = doBelongsToOuterCall;
    doBelongsToOuterCall = false;
    List<ElixirAst> arguments = new ArrayList<>();
    skipEol();
    while (!peek().is(Kind.CLOSE)) {
      if (!peek().is(Kind.KEYWORD_KEY)) {
        arguments.add(parseExpression(0));
      } else if (flat) {
        arguments.addAll(parseKeywords().children());
      } else {
        arguments.add(parseKeywords());
      }
      skipEol();
      if (!peek().is(Kind.CLOSE)) {
        expect(Kind.COMMA);
      }
    }
    if (!next().text().equals(close)) {
      index--;
      throw unexpected();
    }
    doBelongsToOuterCall = saved;
    return arguments;
  }

  /** Parses the arguments of a call without parentheses. */
  private List<ElixirAst> parseOpenArguments() {
    List<ElixirAst> arguments = new ArrayList<>();
    while (true) {
      arguments.add(
        peek().is(Kind.KEYWORD_KEY) ? parseKeywords() : parseExpression(0)
      );
      if (!peek().is(Kind.COMMA)) {
        return arguments;
      }
      next();
    }
  }

  private ElixirAst parseKeywords() {
    Token start = peek();
    List<ElixirAst> pairs = new ArrayList<>();
    while (true) {
      Token key = expect(Kind.KEYWORD_KEY);
      skipEol();
      ElixirAst value = parseExpression(0);
      pairs.add(pair(key, keyText(key), value));
      if (!peek().is(Kind.COMMA) || !peek(1).is(Kind.KEYWORD_KEY)) {
        return node(ElixirAst.KEYWORD_LIST, start, pairs);
      }
      next();
    }
  }

  private static String keyText(Token key) {
    boolean fixed =
      key.parts().size() == 1 && key.parts().get(0) instanceof String;
    return fixed ? (String) key.parts().get(0) : null;
  }

  private ElixirAst parseList(Token start) {
    List<ElixirAst> items = parseItems("]");
    boolean onlyKeywords =
      !items.isEmpty() && items.get(0).type().equals(ElixirAst.KEYWORD_PAIR);
    return node(
      onlyKeywords ? ElixirAst.KEYWORD_LIST : ElixirAst.LIST,
      start,
      items
    );
  }

  private ElixirAst parseMap(Token start) {
    boolean saved = doBelongsToOuterCall;
    doBelongsToOuterCall = false;
    List<ElixirAst> entries = new ArrayList<>();
    ElixirAst base = null;
    Token bar = null;
    skipEol();
    while (!peek().is(Kind.CLOSE)) {
      if (peek().is(Kind.KEYWORD_KEY)) {
        entries.addAll(parseKeywords().children());
      } else {
        ElixirAst key = parseExpression(PIPE + 1);
        if (entries.isEmpty() && bar == null && peek().is(Kind.BINARY_OP, "|")) {
          bar = next();
          base = key;
          skipEol();
          continue;
        }
        entries.add(parseMapEntry(parseOperators(key, 0)));
      }
      skipEol();
      if (!peek().is(Kind.CLOSE)) {
        expect(Kind.COMMA);
      }
    }
    expect(Kind.CLOSE);
    doBelongsToOuterCall = saved;
    if (base != null) {
      entries.add(0, base);
      entries = List.of(node("|", bar, entries));
    }
    return node(ElixirAst.MAP, start, entries);
  }

  private ElixirAst parseMapEntry(ElixirAst key) {
    if (!peek().is(Kind.ASSOC)) {
      return key;
    }
    Token arrow = next();
    skipEol();
    return node("=>", arrow, List.of(key, parseExpression(0)));
  }

  private ElixirAst parseStruct(Token start) {
    ElixirAst name = parseStructName();
    skipEol();
    Token open = expect(Kind.OPEN);
    return node("%", start, List.of(name, parseMap(open)));
  }

  private ElixirAst parseStructName() {
    Token token = peek();
    if (token.is(Kind.UNARY_OP) || token.is(Kind.AT)) {
      next();
      return node(token.text(), token, List.of(parseStructName()));
    }
    if (token.is(Kind.IDENTIFIER)) {
      next();
      return parsePostfix(variable(token.text(), token));
    }
    return token.is(Kind.PAREN_IDENTIFIER)
      ? parseCall(next(), null)
      : parsePostfix(parseLiteral());
  }

  // Literals

  private ElixirAst parseLiteral() {
    Token token = next();
    return switch (token.kind()) {
      case NUMBER -> leaf(ElixirAst.NUMBER, token, List.of(), token.text());
      case ATOM -> parseQuoted(token, ElixirAst.ATOM);
      case STRING -> parseQuoted(token, ElixirAst.STRING);
      case CHARLIST -> parseQuoted(token, ElixirAst.CHARLIST);
      case SIGIL -> node(
        token.text(),
        token,
        List.of(parseQuoted(token, ElixirAst.STRING))
      );
      case ALIAS -> node(
        "__aliases__",
        token,
        List.of(atom(token.text(), token))
      );
      case CAPTURE_INT -> node("&", token, List.of(parseLiteral()));
      case FN -> {
        ElixirAst clauses = parseBody(token);
        expect(Kind.END);
        yield node("fn", token, clauses.children());
      }
      case PERCENT -> parseStruct(token);
      case OPEN -> switch (token.text()) {
        case "(" -> parseGroup(token);
        case "[" -> parseList(token);
        case "%{" -> parseMap(token);
        case "{" -> node(ElixirAst.TUPLE, token, parseArguments("}"));
        default -> node(ElixirAst.BITSTRING, token, parseArguments(">>"));
      };
      default -> {
        index--;
        throw unexpected();
      }
    };
  }

  private ElixirAst parseGroup(Token open) {
    ElixirAst body = parseBody(open);
    expect(Kind.CLOSE);
    boolean negated =
      (body.type().equals("not") || body.type().equals("!")) &&
      body.children().size() == 1;
    // Keeps "(not a) in b" apart from "not a in b"
    return negated ? node("__block__", open, List.of(body)) : body;
  }

  @SuppressWarnings("unchecked")
  private ElixirAst parseQuoted(Token token, String type) {
    if (token.parts().size() == 1 && token.parts().get(0) instanceof String s) {
      return leaf(type, token, List.of(), s);
    }
    List<ElixirAst> parts = new ArrayList<>();
    for (Object part : token.parts()) {
      parts.add(
        part instanceof String s
          ? leaf(ElixirAst.STRING, token, List.of(), s)
          : new ElixirParser((List<Token>) part).parseProgram()
      );
    }
    return leaf(ElixirAst.INTERPOLATION, token, parts, type);
  }

  // Nodes and tokens

  private ElixirAst node(String type, Token at, List<ElixirAst> children) {
    return leaf(type, at, children, null);
  }

  private ElixirAst leaf(
    String type,
    Token at,
    List<ElixirAst> children,
    String value
  ) {
    int endLine = index > 0 ? previous().endLine() : at.endLine();
    return new ElixirAst(type, at.line(), at.col(), endLine, children, value);
  }

  private ElixirAst variable(String name, Token at) {
    return leaf(name, at, List.of(), name);
  }

  private ElixirAst atom(String name, Token at) {
    return leaf(ElixirAst.ATOM, at, List.of(), name);
  }

  private ElixirAst pair(Token key, String name, ElixirAst value) {
    return leaf(ElixirAst.KEYWORD_PAIR, key, List.of(value), name);
  }

  private Token peek() {
    return peek(0);
  }

  private Token peek(int offset) {
    int at = index + offset;
    return at < tokens.size() ? tokens.get(at) : EOF;
  }

  private boolean atEnd() {
    return index >= tokens.size();
  }

  private boolean atBodyEnd() {
    return (
      atEnd() ||
      peek().is(Kind.CLOSE) ||
      peek().is(Kind.END) ||
      peek().is(Kind.BLOCK_KEYWORD)
    );
  }

  private Token next() {
    if (atEnd()) {
      throw unexpected();
    }
    return tokens.get(index++);
  }

  private Token previous() {
    return tokens.get(index - 1);
  }

  private Token expect(Kind kind) {
    if (atEnd() || !peek().is(kind)) {
      throw unexpected();
    }
    return next();
  }

  private void skipEol() {
    if (!atEnd() && peek().is(Kind.EOL)) {
      index++;
    }
  }

  private boolean skipSeparators() {
    int start = index;
    while (!atEnd() && (peek().is(Kind.EOL) || peek().is(Kind.SEMICOLON))) {
      index++;
    }
    return index > start;
  }

  private ElixirSyntaxException unexpected() {
    if (atEnd()) {
      int line = tokens.isEmpty() ? 1 : tokens.get(tokens.size() - 1).endLine();
      return new ElixirSyntaxException(line, "unexpected end of file");
    }
    String text = peek().text().equals("\n") ? "end of line" : peek().text();
    return new ElixirSyntaxException(
      peek().line(),
      "unexpected \"" + text + "\""
    );
  }
}
