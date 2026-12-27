package dev.hpopp.sonar.elixir.sensors;

import dev.hpopp.sonar.elixir.language.Elixir;
import dev.hpopp.sonar.elixir.rules.ElixirRule;
import dev.hpopp.sonar.elixir.rules.ElixirRulesDefinition;
import dev.hpopp.sonar.elixir.sensors.Token.Kind;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sonar.api.batch.fs.FilePredicates;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.fs.TextRange;
import org.sonar.api.batch.measure.Metric;
import org.sonar.api.batch.sensor.Sensor;
import org.sonar.api.batch.sensor.SensorContext;
import org.sonar.api.batch.sensor.SensorDescriptor;
import org.sonar.api.batch.sensor.cpd.NewCpdTokens;
import org.sonar.api.batch.sensor.highlighting.NewHighlighting;
import org.sonar.api.batch.sensor.highlighting.TypeOfText;
import org.sonar.api.issue.NoSonarFilter;
import org.sonar.api.measures.CoreMetrics;
import org.sonar.api.rule.RuleKey;

public class ElixirSensor implements Sensor {

  private static final Logger LOG = LoggerFactory.getLogger(ElixirSensor.class);

  private static final Set<String> KEYWORDS = Set.of(
    "defmodule", "defprotocol", "defimpl", "defstruct", "defexception",
    "defdelegate", "defguard", "defguardp", "defmacro", "defmacrop",
    "defoverridable", "def", "defp", "if", "unless", "case", "cond", "with",
    "for", "raise", "reraise", "try", "throw", "import", "alias", "require",
    "use", "quote", "unquote", "unquote_splicing", "receive", "send", "super"
  );
  /** Repeated by design at the top of every module, so not a duplication. */
  private static final Set<String> DIRECTIVES = Set.of(
    "alias", "import", "require", "use"
  );
  private static final Set<String> DOC_ATTRIBUTES = Set.of(
    "doc", "moduledoc", "typedoc"
  );

  private final NoSonarFilter noSonarFilter;

  public ElixirSensor(NoSonarFilter noSonarFilter) {
    this.noSonarFilter = noSonarFilter;
  }

  @Override
  public void describe(SensorDescriptor descriptor) {
    descriptor.name("Elixir Analyzer").onlyOnLanguage(Elixir.KEY);
  }

  @Override
  public void execute(SensorContext context) {
    FilePredicates predicates = context.fileSystem().predicates();
    List<InputFile> files = new ArrayList<>();
    context
      .fileSystem()
      .inputFiles(predicates.hasLanguage(Elixir.KEY))
      .forEach(files::add);

    List<ElixirRule> rules = ElixirRule.allRules()
      .stream()
      .filter(rule ->
        context
          .activeRules()
          .find(
            RuleKey.of(ElixirRulesDefinition.REPOSITORY_KEY, rule.ruleKey())
          ) !=
        null
      )
      .toList();

    int failures = 0;
    for (InputFile file : files) {
      if (context.isCancelled()) {
        return;
      }
      LOG.debug("Analyzing: {}", file);
      try {
        analyze(context, file, rules);
      } catch (ElixirSyntaxException e) {
        failures++;
        reportFailure(context, file, e.line(), e.getMessage());
      } catch (IOException | RuntimeException | StackOverflowError e) {
        failures++;
        reportFailure(context, file, 1, e.toString());
      }
    }
    LOG.info(
      "Analyzed {} Elixir files, {} could not be parsed",
      files.size(),
      failures
    );
  }

  private void analyze(
    SensorContext context,
    InputFile file,
    List<ElixirRule> rules
  ) throws IOException {
    ParseResult result = ElixirParser.parse(file.contents());

    applyHighlighting(context, file, result);
    noSonarFilter.noSonarInFile(file, noSonarLines(result));
    if (file.type() == InputFile.Type.MAIN) {
      saveMetrics(context, file, result);
      saveCpdTokens(context, file, result);
    }

    for (ElixirRule rule : rules) {
      if (rule.appliesTo(file)) {
        rule.analyze(context, file, result.ast());
      }
    }
  }

  private void reportFailure(
    SensorContext context,
    InputFile file,
    int line,
    String message
  ) {
    LOG.warn("Cannot parse {}, line {}: {}", file, line, message);
    context
      .newAnalysisError()
      .onFile(file)
      .at(file.newPointer(Math.max(1, line), 0))
      .message(message)
      .save();
  }

  private static Set<Integer> noSonarLines(ParseResult result) {
    return result
      .comments()
      .stream()
      .filter(comment -> comment.text().contains("NOSONAR"))
      .map(Token::line)
      .collect(Collectors.toSet());
  }

  private void saveMetrics(
    SensorContext context,
    InputFile file,
    ParseResult result
  ) {
    ElixirAst ast = result.ast();
    save(
      context, file, CoreMetrics.NCLOC, ElixirMetrics.codeLines(result).size()
    );
    save(
      context,
      file,
      CoreMetrics.COMMENT_LINES,
      ElixirMetrics.commentLines(result).size()
    );
    save(context, file, CoreMetrics.FUNCTIONS, ElixirMetrics.functions(ast));
    save(context, file, CoreMetrics.CLASSES, ElixirMetrics.modules(ast));
    save(context, file, CoreMetrics.COMPLEXITY, ElixirMetrics.complexity(ast));
    save(
      context,
      file,
      CoreMetrics.COGNITIVE_COMPLEXITY,
      ElixirMetrics.cognitiveComplexity(ast)
    );
  }

  private void save(
    SensorContext context,
    InputFile file,
    Metric<Integer> metric,
    int value
  ) {
    context
      .<Integer>newMeasure()
      .forMetric(metric)
      .on(file)
      .withValue(value)
      .save();
  }

  private void saveCpdTokens(
    SensorContext context,
    InputFile file,
    ParseResult result
  ) {
    NewCpdTokens cpdTokens = context.newCpdTokens().onFile(file);
    List<Token> tokens = result.tokens();
    boolean directive = false;
    for (int i = 0; i < tokens.size(); i++) {
      Token token = tokens.get(i);
      if (token.is(Kind.EOL)) {
        directive = false;
      } else if (
        DIRECTIVES.contains(token.text()) &&
        (i == 0 || tokens.get(i - 1).is(Kind.EOL) || tokens.get(i - 1).is(Kind.DO))
      ) {
        directive = true;
      }
      if (
        directive || token.is(Kind.EOL) || ElixirMetrics.isDocumentation(tokens, i)
      ) {
        continue;
      }
      cpdTokens.addToken(range(file, token), token.image());
    }
    cpdTokens.save();
  }

  private void applyHighlighting(
    SensorContext context,
    InputFile file,
    ParseResult result
  ) {
    NewHighlighting highlighting = context.newHighlighting().onFile(file);
    for (Token comment : result.comments()) {
      highlighting.highlight(range(file, comment), TypeOfText.COMMENT);
    }
    List<Token> tokens = result.tokens();
    for (int i = 0; i < tokens.size(); i++) {
      TypeOfText type = highlightType(tokens, i);
      if (type != null) {
        highlighting.highlight(range(file, tokens.get(i)), type);
      }
    }
    highlighting.save();
  }

  private static TypeOfText highlightType(List<Token> tokens, int i) {
    Token token = tokens.get(i);
    boolean afterAt = i > 0 && tokens.get(i - 1).is(Kind.AT);
    boolean beforeDoc =
      token.is(Kind.AT) &&
      i + 1 < tokens.size() &&
      DOC_ATTRIBUTES.contains(tokens.get(i + 1).text());
    if (
      beforeDoc ||
      (afterAt && DOC_ATTRIBUTES.contains(token.text())) ||
      ElixirMetrics.isDocumentation(tokens, i)
    ) {
      return TypeOfText.STRUCTURED_COMMENT;
    }
    if (afterAt) {
      return TypeOfText.ANNOTATION;
    }
    boolean afterDot = i > 0 && tokens.get(i - 1).is(Kind.DOT);
    return switch (token.kind()) {
      case FN, DO, END, BLOCK_KEYWORD -> TypeOfText.KEYWORD;
      case BINARY_OP, UNARY_OP -> Character.isLetter(token.text().charAt(0))
        ? TypeOfText.KEYWORD
        : null;
      case IDENTIFIER, OP_IDENTIFIER, PAREN_IDENTIFIER, BRACKET_IDENTIFIER ->
        !afterDot && KEYWORDS.contains(token.text())
          ? TypeOfText.KEYWORD
          : null;
      case STRING, CHARLIST, SIGIL -> TypeOfText.STRING;
      case ATOM, KEYWORD_KEY, ALIAS, NUMBER -> TypeOfText.CONSTANT;
      case AT -> TypeOfText.ANNOTATION;
      default -> null;
    };
  }

  private static TextRange range(InputFile file, Token token) {
    return file.newRange(
      token.line(),
      token.col() - 1,
      token.endLine(),
      token.endCol() - 1
    );
  }
}
