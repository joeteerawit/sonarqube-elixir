package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import dev.hpopp.sonar.elixir.sensors.ElixirParser;
import dev.hpopp.sonar.elixir.sensors.ElixirSyntaxException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Values should not skip HTML escaping.
 *
 * Reports "raw(comment.body)", but not "raw(message)": that text often is
 * markup that the application made itself.
 */
public class UnescapedHtmlRule extends DetectionRule {

  private static final Pattern RAW = Pattern.compile(
    "(?<![\\w.:@])raw(?=\\()|(?<=<%= )raw(?= )"
  );
  /** Fields with these words in their name hold markup on purpose. */
  private static final Pattern MARKUP = Pattern.compile(
    "saniti[sz]e|escape|html|svg|icon|json|css|safe"
  );

  public UnescapedHtmlRule() {
    super("unescaped_html");
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ElixirAst code = ast.withoutPipes();
    code.walk(node -> {
      if (node.is("raw") || node.isCall("Phoenix.HTML", "raw")) {
        check(node, node.line(), findings);
      } else if (node.is("sigil_H") || node.is("sigil_E")) {
        checkTemplate(node, findings);
      }
    });
  }

  private void check(ElixirAst raw, int line, List<Finding> findings) {
    if (raw.arguments().size() == 1 && isUnsafe(raw.arguments().get(0))) {
      findings.add(
        new Finding(
          line,
          "Remove this raw/1 call or sanitize its value, it can contain a script"
        )
      );
    }
  }

  private void checkTemplate(ElixirAst sigil, List<Finding> findings) {
    String template = sigil.children().get(0).value();
    boolean heredoc = sigil.endLine() > sigil.line();
    Matcher matcher = RAW.matcher(template == null ? "" : template);
    while (matcher.find()) {
      int before = (int) template
        .substring(0, matcher.start())
        .chars()
        .filter(c -> c == '\n')
        .count();
      int line = sigil.line() + before + (heredoc ? 1 : 0);
      ElixirAst call = parseCall(template, matcher.start());
      if (call != null && call.is("raw")) {
        check(call.withoutPipes(), line, findings);
      }
    }
  }

  /** Parses the shortest valid expression that starts at the given position. */
  private ElixirAst parseCall(String template, int start) {
    for (int end = start; end < template.length(); end++) {
      char c = template.charAt(end);
      if (c == ')' || c == '%') {
        try {
          int stop = c == ')' ? end + 1 : end;
          return ElixirParser.parse(template.substring(start, stop)).ast();
        } catch (ElixirSyntaxException e) {
          // Not the closing one yet
        }
      }
    }
    return null;
  }

  /** Text that was read from a record or a map, not text made by a function. */
  private boolean isUnsafe(ElixirAst value) {
    if (ElixirAst.FIELD.equals(value.value())) {
      return !MARKUP.matcher(String.valueOf(value.function())).find();
    }
    if (value.is(ElixirAst.ACCESS)) {
      ElixirAst key = value.children().get(1);
      return key.value() != null && !MARKUP.matcher(key.value()).find();
    }
    boolean joins =
      value.is(ElixirAst.INTERPOLATION) || value.is("<>") || value.is("||");
    return joins && value.children().stream().anyMatch(this::isUnsafe);
  }
}
