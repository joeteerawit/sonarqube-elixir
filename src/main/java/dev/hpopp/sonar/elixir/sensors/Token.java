package dev.hpopp.sonar.elixir.sensors;

import java.util.List;

/**
 * A lexical token. Lines and columns are 1-based, columns count UTF-16 units and the end column is
 * exclusive, which is what SonarQube text ranges need (minus one).
 *
 * <p>Strings, sigils and quoted atoms carry their content in {@code parts}: a {@code String} for
 * text, or a {@code List<Token>} for the code of one interpolation.
 */
public record Token(
  Kind kind,
  String text,
  int line,
  int col,
  int endLine,
  int endCol,
  List<Object> parts
) {
  public enum Kind {
    IDENTIFIER,
    /** Identifier immediately followed by "(". */
    PAREN_IDENTIFIER,
    /** Identifier immediately followed by "[". */
    BRACKET_IDENTIFIER,
    /** Identifier followed by a unary sign, as in "foo -1". */
    OP_IDENTIFIER,
    KEYWORD_KEY,
    ALIAS,
    ATOM,
    STRING,
    CHARLIST,
    SIGIL,
    NUMBER,
    BINARY_OP,
    UNARY_OP,
    DUAL_OP,
    AT,
    CAPTURE,
    CAPTURE_INT,
    ELLIPSIS,
    STAB,
    ASSOC,
    DOT,
    DOT_CALL,
    COMMA,
    SEMICOLON,
    EOL,
    OPEN,
    CLOSE,
    PERCENT,
    FN,
    DO,
    END,
    BLOCK_KEYWORD,
    COMMENT,
  }

  boolean is(Kind other) {
    return kind == other;
  }

  boolean is(Kind other, String otherText) {
    return kind == other && text.equals(otherText);
  }

  /** The code of this token without its position, to compare duplicated code. */
  String image() {
    StringBuilder image = new StringBuilder(text);
    for (Object part : parts) {
      if (part instanceof List<?> code) {
        code.forEach(token -> image.append(((Token) token).image()));
      } else {
        image.append(part);
      }
    }
    return image.toString();
  }

  Token withKind(Kind other) {
    return new Token(other, text, line, col, endLine, endCol, parts);
  }
}
