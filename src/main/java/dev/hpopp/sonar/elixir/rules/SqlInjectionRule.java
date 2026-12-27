package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.sonar.api.batch.fs.InputFile;

/**
 * SQL queries should use parameters, not interpolated values.
 *
 * Only text in the place of a value is reported. Table and column names cannot
 * be parameters, and real code takes them from a fixed list.
 */
public class SqlInjectionRule extends DetectionRule {

  private static final Pattern BEFORE_VALUE = Pattern.compile(
    ".*([=<>'%]|\\b(like|limit|offset|between|and|or|(in|values|any)\\s*\\())\\s*",
    Pattern.CASE_INSENSITIVE | Pattern.DOTALL
  );
  private static final Pattern DATA_STATEMENT = Pattern.compile(
    "^\\s*(select|insert|update|delete|with)\\b",
    Pattern.CASE_INSENSITIVE
  );
  private static final Set<String> REPO_FUNCTIONS = Set.of(
    "query",
    "query!",
    "query_many",
    "query_many!"
  );
  private static final Set<String> ADAPTERS = Set.of(
    "Ecto.Adapters.SQL",
    "SQL",
    "Postgrex",
    "MyXQL",
    "Tds",
    "Exqlite"
  );
  private static final Set<String> ADAPTER_FUNCTIONS = Set.of(
    "query",
    "query!",
    "query_many",
    "query_many!",
    "stream"
  );

  public SqlInjectionRule() {
    super("sql_injection");
  }

  /** Migrations are scripts, so they are not checked. */
  @Override
  public boolean appliesTo(InputFile file) {
    return ElixirRule.isApplicationCode(file);
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    for (ElixirAst function : functions(ast.withoutPipes())) {
      function.walk(node -> {
        int position = queryPosition(node);
        if (
          position >= 0 &&
          node.arguments().size() > position &&
          hasValue(node.arguments().get(position), function)
        ) {
          findings.add(
            new Finding(
              node.line(),
              "Pass these values as query parameters instead of building the SQL text"
            )
          );
        }
      });
    }
  }

  private boolean hasValue(ElixirAst query, ElixirAst function) {
    if (query.isVariable()) {
      return function
        .findAll("=")
        .stream()
        .anyMatch(assignment ->
          assignment.children().get(0).sameCode(query) &&
          acceptsParameters(assignment.children().get(1)) &&
          hasValue(assignment.children().get(1))
        );
    }
    return acceptsParameters(query) && hasValue(query);
  }

  /** "SET" and "CREATE ROLE" for example only take literal values. */
  private boolean acceptsParameters(ElixirAst query) {
    return query
      .findAll(ElixirAst.STRING)
      .stream()
      .anyMatch(text -> DATA_STATEMENT.matcher(text.value()).find());
  }

  private boolean hasValue(ElixirAst text) {
    boolean joins = text.is("<>") || text.is(ElixirAst.INTERPOLATION);
    List<ElixirAst> parts = text.children();
    for (int i = 1; joins && i < parts.size(); i++) {
      ElixirAst before = parts.get(i - 1);
      ElixirAst part = parts.get(i).is("<>")
        ? parts.get(i).children().get(0)
        : parts.get(i);
      if (
        before.is(ElixirAst.STRING) &&
        BEFORE_VALUE.matcher(before.value()).matches() &&
        isDynamic(part)
      ) {
        return true;
      }
    }
    return (
      (joins || text.type().startsWith("sigil_")) &&
      parts.stream().anyMatch(this::hasValue)
    );
  }

  private int queryPosition(ElixirAst node) {
    String module = node.module();
    if (module == null) {
      return -1;
    }
    if (ADAPTERS.contains(module) && ADAPTER_FUNCTIONS.contains(node.function())) {
      return 1;
    }
    boolean repo = module.equals("Repo") || module.endsWith("Repo");
    return repo && REPO_FUNCTIONS.contains(node.function()) ? 0 : -1;
  }
}
