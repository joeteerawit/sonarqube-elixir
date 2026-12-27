package dev.hpopp.sonar.elixir.sensors;

import dev.hpopp.sonar.elixir.sensors.Token.Kind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Splits Elixir source code into tokens.
 *
 * <p>Follows elixir_tokenizer.erl of Elixir 1.20, including its context rules: an operator joins the
 * previous line, "foo -1" is a call while "foo - 1" is not, and "&amp;+/2" names an operator.
 */
final class ElixirLexer {

  private static final Set<String> OPS_3 = Set.of(
    "~~~", "...", "===", "!==", "&&&", "|||", "^^^", "+++", "---",
    "<<<", ">>>", "~>>", "<<~", "<~>", "<|>"
  );
  private static final Set<String> OPS_2 = Set.of(
    "//", "**", "..", "++", "--", "<>", "|>", "~>", "<~", "==", "=~", "!=",
    "<=", ">=", "&&", "||", "<-", "\\\\", "::", "->"
  );
  private static final String OPS_1 = "&@!^<>+-*/=|";
  /** Names made of punctuation that are valid as ":name" and "name: value". */
  private static final List<String> CONTAINER_NAMES = List.of(
    "<<>>", "%{}", "..//", "{}", "%"
  );
  private static final Set<String> WORD_OPERATORS = Set.of(
    "and", "or", "in", "when", "not"
  );
  private static final Set<String> BLOCK_KEYWORDS = Set.of(
    "after", "else", "catch", "rescue"
  );
  private static final Set<String> LITERALS = Set.of("true", "false", "nil");

  private final String src;
  private final List<Token> comments = new ArrayList<>();
  private int pos;
  private int line = 1;
  private int lineStart;

  ElixirLexer(String source) {
    src = source;
    if (src.startsWith("\uFEFF")) {
      pos = 1;
    }
  }

  List<Token> comments() {
    return comments;
  }

  List<Token> tokenize() {
    return lex(false);
  }

  /** Reads tokens up to the end of the file, or up to the "}" that closes an interpolation. */
  private List<Token> lex(boolean interpolation) {
    List<Token> out = new ArrayList<>();
    Deque<Token> open = new ArrayDeque<>();

    while (pos < src.length()) {
      char c = src.charAt(pos);
      if (c == '}' && interpolation && open.isEmpty()) {
        return out;
      }
      if (skipSpace()) {
        markUnarySign(out);
      } else if (c == '\n' || (c == '\r' && peek(1) == '\n')) {
        lexNewline(out);
      } else if (c == '#') {
        lexComment();
      } else if (c == ';') {
        add(out, Kind.SEMICOLON, 1);
      } else if (c == ',') {
        add(out, Kind.COMMA, 1);
      } else if (isDigit(c)) {
        lexNumber(out);
      } else if (c == '?') {
        lexChar(out);
      } else if (c == '"' || c == '\'') {
        lexString(out);
      } else if (c == '~' && isAsciiLetter(peek(1))) {
        lexSigil(out);
      } else if (c == ':' && lexAtom(out)) {
        // consumed
      } else if (isIdentifierStart(src.codePointAt(pos))) {
        lexWord(out, open);
      } else if (!lexPunctuation(out, open)) {
        throw error("unexpected character \"" + c + "\"");
      }
    }

    if (interpolation) {
      throw error("missing \"}\" of an interpolation");
    }
    if (!open.isEmpty()) {
      Token token = open.peek();
      throw new ElixirSyntaxException(
        token.line(),
        "\"" + token.text() + "\" is never closed"
      );
    }
    return out;
  }

  // Spaces, newlines and comments

  private boolean skipSpace() {
    int start = pos;
    while (pos < src.length()) {
      char c = src.charAt(pos);
      if (c == ' ' || c == '\t') {
        pos++;
      } else if (c == '\\' && isNewline(pos + 1)) {
        pos++;
        newline();
      } else {
        break;
      }
    }
    return pos > start;
  }

  /** In "foo -1" the sign belongs to the argument, so foo is a call. */
  private void markUnarySign(List<Token> out) {
    char sign = peek(0);
    char next = peek(1);
    if (
      (sign == '+' || sign == '-') &&
      !out.isEmpty() &&
      last(out).is(Kind.IDENTIFIER) &&
      !isSpace(next) &&
      next != sign &&
      next != '/' &&
      next != '>' &&
      next != '\\' &&
      !(next == ':' && isSpace(peek(2)))
    ) {
      out.set(out.size() - 1, last(out).withKind(Kind.OP_IDENTIFIER));
      add(out, Kind.DUAL_OP, 1);
    }
  }

  private void lexNewline(List<Token> out) {
    if (!out.isEmpty() && !continuesOnNextLine(last(out))) {
      out.add(token(Kind.EOL, "\n", line, column(), pos + 1));
    }
    newline();
  }

  private static boolean continuesOnNextLine(Token token) {
    return switch (token.kind()) {
      case
        EOL,
        SEMICOLON,
        COMMA,
        KEYWORD_KEY,
        DUAL_OP,
        UNARY_OP,
        ASSOC,
        AT,
        CAPTURE -> true;
      // ".." is also a complete expression
      case BINARY_OP -> !token.text().equals("..");
      default -> false;
    };
  }

  /** Moves past "\n" or "\r\n" at the current position. */
  private void newline() {
    pos += src.charAt(pos) == '\r' ? 2 : 1;
    line++;
    lineStart = pos;
  }

  private void lexComment() {
    int start = pos;
    int startCol = column();
    while (pos < src.length() && !isNewline(pos)) {
      pos++;
    }
    comments.add(
      token(Kind.COMMENT, src.substring(start, pos), line, startCol, pos)
    );
  }

  // Literals

  private void lexNumber(List<Token> out) {
    int start = pos;
    char marker = peek(1);
    if (src.charAt(pos) == '0' && "xbo".indexOf(marker) >= 0) {
      pos += 2;
      while (Character.digit(peek(0), 16) >= 0 || peek(0) == '_') {
        pos++;
      }
    } else {
      skipDigits();
      if (peek(0) == '.' && isDigit(peek(1))) {
        pos++;
        skipDigits();
        if (peek(0) == 'e' || peek(0) == 'E') {
          int exponent = peek(1) == '-' || peek(1) == '+' ? 2 : 1;
          if (isDigit(peek(exponent))) {
            pos += exponent;
            skipDigits();
          }
        }
      }
    }
    if (isAsciiLetter(peek(0)) || peek(0) == '_') {
      throw error("invalid character \"" + peek(0) + "\" after a number");
    }
    addFrom(out, Kind.NUMBER, start);
  }

  private void skipDigits() {
    while (isDigit(peek(0)) || (peek(0) == '_' && isDigit(peek(1)))) {
      pos++;
    }
  }

  private void lexChar(List<Token> out) {
    int start = pos;
    int startLine = line;
    int startCol = column();
    pos++;
    if (peek(0) == '\\') {
      pos++;
    }
    if (pos >= src.length()) {
      throw error("unexpected end of file after \"?\"");
    }
    if (isNewline(pos)) {
      newline();
    } else {
      pos += Character.charCount(src.codePointAt(pos));
    }
    out.add(
      token(Kind.NUMBER, src.substring(start, pos), startLine, startCol, pos)
    );
  }

  private void lexString(List<Token> out) {
    int startLine = line;
    int startCol = column();
    String quote = src.substring(pos, pos + 1);
    boolean heredoc = src.startsWith(quote.repeat(3), pos);
    pos += heredoc ? 3 : 1;
    List<Object> parts = readParts(quote, heredoc, true);
    Kind kind = quote.equals("\"") ? Kind.STRING : Kind.CHARLIST;
    if (!heredoc && peek(0) == ':' && isSpace(peek(1))) {
      pos++;
      kind = Kind.KEYWORD_KEY;
    }
    out.add(quoted(kind, quote, startLine, startCol, parts));
  }

  private void lexSigil(List<Token> out) {
    int startLine = line;
    int startCol = column();
    int nameStart = ++pos;
    boolean interpolates = Character.isLowerCase(peek(0));
    pos++;
    while (!interpolates && (isAsciiUpper(peek(0)) || isDigit(peek(0)))) {
      pos++;
    }
    String name = "sigil_" + src.substring(nameStart, pos);
    int delimiter = "/|\"'([{<".indexOf(peek(0));
    if (pos >= src.length() || delimiter < 0) {
      throw error("invalid sigil delimiter");
    }
    String close = "/|\"')]}>".substring(delimiter, delimiter + 1);
    boolean heredoc =
      (close.equals("\"") || close.equals("'")) &&
      src.startsWith(close.repeat(3), pos);
    pos += heredoc ? 3 : 1;
    List<Object> parts = readParts(close, heredoc, interpolates);
    while (isAsciiLetter(peek(0)) || isDigit(peek(0))) {
      pos++;
    }
    out.add(quoted(Kind.SIGIL, name, startLine, startCol, parts));
  }

  /** Reads quoted content, after its opening delimiter and including the closing one. */
  private List<Object> readParts(
    String close,
    boolean heredoc,
    boolean interpolates
  ) {
    int startLine = line;
    String end = heredoc ? close.repeat(3) : close;
    List<Object> parts = new ArrayList<>();
    StringBuilder text = new StringBuilder();
    boolean closed = false;

    if (heredoc) {
      if (!isNewline(pos)) {
        throw error("a heredoc must start on a new line");
      }
      newline();
      closed = closesHeredoc(end);
    }
    while (!closed) {
      if (pos >= src.length()) {
        throw new ElixirSyntaxException(startLine, "missing terminator " + end);
      }
      char c = src.charAt(pos);
      if (!heredoc && src.startsWith(end, pos)) {
        pos += end.length();
        closed = true;
      } else if (isNewline(pos)) {
        text.append('\n');
        newline();
        closed = heredoc && closesHeredoc(end);
      } else if (c == '\\' && pos + 1 < src.length() && !isNewline(pos + 1)) {
        text.append(src, pos, pos + 2);
        pos += 2;
      } else if (interpolates && c == '#' && peek(1) == '{') {
        if (text.length() > 0) {
          parts.add(text.toString());
          text.setLength(0);
        }
        pos += 2;
        parts.add(lex(true));
        pos++;
      } else {
        text.append(c);
        pos++;
      }
    }
    if (text.length() > 0 || parts.isEmpty()) {
      parts.add(text.toString());
    }
    return parts;
  }

  private boolean closesHeredoc(String end) {
    int i = pos;
    while (i < src.length() && (src.charAt(i) == ' ' || src.charAt(i) == '\t')) {
      i++;
    }
    if (src.startsWith(end, i)) {
      pos = i + end.length();
      return true;
    }
    return false;
  }

  /** Reads ":name", ":+" or ":\"quoted\"". Returns false when the colon starts the "::" operator. */
  private boolean lexAtom(List<Token> out) {
    int startLine = line;
    int startCol = column();
    char next = peek(1);
    if (next == '"' || next == '\'') {
      pos += 2;
      List<Object> parts = readParts(String.valueOf(next), false, true);
      out.add(quoted(Kind.ATOM, ":", startLine, startCol, parts));
      return true;
    }
    int length = operatorAtomLength(pos + 1);
    if (length == 0) {
      if (next == ':' || !isIdentifierStart(codePoint(pos + 1))) {
        if (next == ':') {
          return false;
        }
        throw error("unexpected character \":\"");
      }
      length = nameLength(pos + 1, true);
    }
    String name = src.substring(pos + 1, pos + 1 + length);
    pos += 1 + length;
    out.add(quoted(Kind.ATOM, ":", startLine, startCol, List.of(name)));
    return true;
  }

  private int operatorAtomLength(int from) {
    for (String name : CONTAINER_NAMES) {
      if (src.startsWith(name, from)) {
        return name.length();
      }
    }
    if (src.startsWith("::", from)) {
      return 2;
    }
    String op = operatorAt(from);
    if (op != null) {
      return op.equals("//") ? 1 : op.length();
    }
    return codePoint(from) == '.' ? 1 : 0;
  }

  // Words

  private void lexWord(List<Token> out, Deque<Token> open) {
    int start = pos;
    int length = nameLength(pos, false);
    int next = pos + length;
    boolean isKey = charAt(next) == ':' && charAt(next + 1) != ':';
    String word = src.substring(pos, next);

    if (isKey) {
      length = nameLength(pos, true);
      addKey(out, length);
      return;
    }
    if (charAt(next) == '@') {
      length = nameLength(pos, true);
      if (charAt(pos + length) == ':' && isSpace(charAt(pos + length + 1))) {
        addKey(out, length);
        return;
      }
    }
    boolean afterDot = !out.isEmpty() && last(out).is(Kind.DOT);
    if (afterDot || !lexReserved(out, open, word)) {
      pos = next;
      if (isAsciiUpper(word.charAt(0))) {
        addFrom(out, Kind.ALIAS, start);
      } else {
        addFrom(out, identifierKind(), start);
      }
    }
  }

  private void addKey(List<Token> out, int length) {
    int startCol = column();
    String name = src.substring(pos, pos + length);
    pos += length + 1;
    out.add(quoted(Kind.KEYWORD_KEY, ":", line, startCol, List.of(name)));
  }

  private Kind identifierKind() {
    return switch (peek(0)) {
      case '(' -> Kind.PAREN_IDENTIFIER;
      case '[' -> Kind.BRACKET_IDENTIFIER;
      default -> Kind.IDENTIFIER;
    };
  }

  private boolean lexReserved(List<Token> out, Deque<Token> open, String word) {
    int start = pos;
    if (word.equals("fn") || word.equals("do")) {
      if (word.equals("do")) {
        dropEol(out);
      }
      add(out, word.equals("fn") ? Kind.FN : Kind.DO, 2);
      open.push(last(out));
    } else if (word.equals("end")) {
      add(out, Kind.END, 3);
      close(open, last(out));
    } else if (BLOCK_KEYWORDS.contains(word)) {
      add(out, Kind.BLOCK_KEYWORD, word.length());
    } else if (LITERALS.contains(word)) {
      pos += word.length();
      out.add(
        quoted(Kind.ATOM, word, line, column() - word.length(), List.of(word))
      );
    } else if (WORD_OPERATORS.contains(word)) {
      pos += word.length();
      if (slashFollows()) {
        addFrom(out, Kind.IDENTIFIER, start);
      } else if (word.equals("not")) {
        addFrom(out, Kind.UNARY_OP, start);
      } else if (
        word.equals("in") && !out.isEmpty() && last(out).is(Kind.UNARY_OP, "not")
      ) {
        Token not = out.remove(out.size() - 1);
        dropEol(out);
        out.add(
          token(Kind.BINARY_OP, "not in", not.line(), not.col(), pos)
        );
      } else {
        dropEol(out);
        addFrom(out, Kind.BINARY_OP, start);
      }
    } else {
      return false;
    }
    return true;
  }

  // Operators and brackets

  private boolean lexPunctuation(List<Token> out, Deque<Token> open) {
    for (String name : CONTAINER_NAMES) {
      if (isKeyAt(name)) {
        addKey(out, name.length());
        return true;
      }
    }
    if (isKeyAt(".")) {
      addKey(out, 1);
      return true;
    }
    if (src.startsWith("=>", pos)) {
      dropEol(out);
      add(out, Kind.ASSOC, 2);
      return true;
    }
    if (src.startsWith("..//", pos)) {
      add(out, Kind.IDENTIFIER, 4);
      return true;
    }
    if (OPS_3.contains(slice(3))) {
      addOperator(out, slice(3));
      return true;
    }
    if (src.startsWith("<<", pos) || src.startsWith("%{", pos)) {
      add(out, Kind.OPEN, 2);
      open.push(last(out));
      return true;
    }
    if (src.startsWith(">>", pos)) {
      add(out, Kind.CLOSE, 2);
      close(open, last(out));
      return true;
    }
    char c = src.charAt(pos);
    if (c == '(' || c == '[' || c == '{') {
      add(out, Kind.OPEN, 1);
      open.push(last(out));
    } else if (c == ')' || c == ']' || c == '}') {
      add(out, Kind.CLOSE, 1);
      close(open, last(out));
    } else if (c == '%') {
      add(out, Kind.PERCENT, 1);
    } else {
      String op = operatorAt(pos);
      if (op != null) {
        addOperator(out, op);
      } else if (c == '.') {
        lexDot(out);
      } else {
        return false;
      }
    }
    return true;
  }

  /** The longest operator that starts at the given position, or null. */
  private String operatorAt(int from) {
    for (int length = 3; length > 0; length--) {
      if (from + length > src.length()) {
        continue;
      }
      String op = src.substring(from, from + length);
      boolean known = switch (length) {
        case 3 -> OPS_3.contains(op);
        case 2 -> OPS_2.contains(op);
        default -> OPS_1.contains(op);
      };
      if (known) {
        return op;
      }
    }
    return null;
  }

  private void addOperator(List<Token> out, String op) {
    if (isKeyAt(op)) {
      addKey(out, op.length());
      return;
    }
    int start = pos;
    int startCol = column();
    pos += op.length();
    if (op.equals("&")) {
      addCapture(out, startCol);
      return;
    }
    if (!op.equals("//") && slashFollows()) {
      addFrom(out, Kind.IDENTIFIER, start);
      return;
    }
    Kind kind = switch (op) {
      case "@" -> Kind.AT;
      case "!", "^", "~~~" -> Kind.UNARY_OP;
      case "+", "-" -> Kind.DUAL_OP;
      case "..." -> Kind.ELLIPSIS;
      case "->" -> Kind.STAB;
      default -> Kind.BINARY_OP;
    };
    if (kind == Kind.BINARY_OP || kind == Kind.STAB) {
      dropEol(out);
    }
    addFrom(out, kind, start);
  }

  private void addCapture(List<Token> out, int startCol) {
    int i = pos;
    while (charAt(i) == ' ' || charAt(i) == '\t') {
      i++;
    }
    Kind kind = Kind.CAPTURE;
    if (i == pos && isDigit(charAt(i))) {
      kind = Kind.CAPTURE_INT;
    } else if (charAt(i) == '/' && charAt(i + 1) != '/') {
      kind = Kind.IDENTIFIER;
    }
    out.add(token(kind, "&", line, startCol, pos));
  }

  /** After a dot, operators, keywords and quoted names are all function names. */
  private void lexDot(List<Token> out) {
    dropEol(out);
    add(out, Kind.DOT, 1);
    while (true) {
      if (skipSpace()) {
        continue;
      }
      if (peek(0) == '#') {
        lexComment();
      } else if (isNewline(pos)) {
        newline();
      } else {
        break;
      }
    }
    int start = pos;
    char c = peek(0);
    if (c == '(') {
      out.set(out.size() - 1, last(out).withKind(Kind.DOT_CALL));
    } else if (c == '"' || c == '\'') {
      int startLine = line;
      int startCol = column();
      pos++;
      List<Object> parts = readParts(String.valueOf(c), false, false);
      out.add(
        token(
          identifierKind(),
          (String) parts.get(0),
          startLine,
          startCol,
          pos
        )
      );
    } else {
      String op = operatorAt(pos);
      if (op != null && !op.equals("..") && !op.equals("...")) {
        pos += op.length();
        addFrom(out, identifierKind(), start);
      }
    }
  }

  private void close(Deque<Token> open, Token closing) {
    Token opening = open.poll();
    if (opening == null) {
      throw new ElixirSyntaxException(
        closing.line(),
        "unexpected \"" + closing.text() + "\""
      );
    }
    String expected = switch (opening.text()) {
      case "(" -> ")";
      case "[" -> "]";
      case "{", "%{" -> "}";
      case "<<" -> ">>";
      default -> "end";
    };
    if (!expected.equals(closing.text())) {
      throw new ElixirSyntaxException(
        closing.line(),
        "unexpected \"" +
          closing.text() +
          "\", expected \"" +
          expected +
          "\" to close line " +
          opening.line()
      );
    }
  }

  // Helpers

  private static void dropEol(List<Token> out) {
    if (!out.isEmpty() && last(out).is(Kind.EOL)) {
      out.remove(out.size() - 1);
    }
  }

  private boolean slashFollows() {
    int i = pos;
    while (charAt(i) == ' ' || charAt(i) == '\t') {
      i++;
    }
    return charAt(i) == '/';
  }

  private boolean isKeyAt(String name) {
    return (
      src.startsWith(name, pos) &&
      charAt(pos + name.length()) == ':' &&
      isSpace(charAt(pos + name.length() + 1))
    );
  }

  private int nameLength(int from, boolean allowAt) {
    int i = from;
    while (i < src.length()) {
      int cp = src.codePointAt(i);
      if (!Character.isUnicodeIdentifierPart(cp) && !(allowAt && cp == '@')) {
        break;
      }
      i += Character.charCount(cp);
    }
    if (charAt(i) == '?' || charAt(i) == '!') {
      i++;
    }
    return i - from;
  }

  private static boolean isIdentifierStart(int cp) {
    return cp == '_' || Character.isUnicodeIdentifierStart(cp);
  }

  private static boolean isAsciiUpper(char c) {
    return c >= 'A' && c <= 'Z';
  }

  private static boolean isAsciiLetter(char c) {
    return isAsciiUpper(c) || (c >= 'a' && c <= 'z');
  }

  private static boolean isDigit(char c) {
    return c >= '0' && c <= '9';
  }

  private static boolean isSpace(char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\r';
  }

  private boolean isNewline(int at) {
    return charAt(at) == '\n' || (charAt(at) == '\r' && charAt(at + 1) == '\n');
  }

  private int codePoint(int at) {
    return at < src.length() ? src.codePointAt(at) : 0;
  }

  private char charAt(int at) {
    return at < src.length() ? src.charAt(at) : '\0';
  }

  private char peek(int offset) {
    return charAt(pos + offset);
  }

  private String slice(int length) {
    return src.substring(pos, Math.min(src.length(), pos + length));
  }

  private int column() {
    return pos - lineStart + 1;
  }

  private static Token last(List<Token> out) {
    return out.get(out.size() - 1);
  }

  private void add(List<Token> out, Kind kind, int length) {
    int start = pos;
    pos += length;
    addFrom(out, kind, start);
  }

  private void addFrom(List<Token> out, Kind kind, int start) {
    out.add(
      token(kind, src.substring(start, pos), line, start - lineStart + 1, pos)
    );
  }

  private Token token(Kind kind, String text, int startLine, int col, int end) {
    return new Token(
      kind,
      text,
      startLine,
      col,
      line,
      end - lineStart + 1,
      List.of()
    );
  }

  private Token quoted(
    Kind kind,
    String text,
    int startLine,
    int col,
    List<Object> parts
  ) {
    return new Token(kind, text, startLine, col, line, column(), parts);
  }

  private ElixirSyntaxException error(String message) {
    return new ElixirSyntaxException(line, message);
  }
}
