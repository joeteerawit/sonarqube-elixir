package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;
import org.sonar.api.batch.fs.InputFile;

/** A loop should not send one database query per element. */
public class QueryInLoopRule extends DetectionRule {

  private static final Set<String> LOOPS = Set.of(
    "each",
    "map",
    "flat_map",
    "filter",
    "reject",
    "reduce",
    "map_join",
    "find",
    "any?",
    "all?"
  );
  /** Not "all": real code loops over a few different queries with it. */
  private static final Set<String> READS = Set.of(
    "get",
    "get!",
    "get_by",
    "get_by!",
    "one",
    "one!",
    "preload"
  );

  public QueryInLoopRule() {
    super("query_in_loop");
  }

  @Override
  public boolean appliesTo(InputFile file) {
    return ElixirRule.isApplicationCode(file);
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    ast.withoutPipes().walk(node -> {
      if (
        "Enum".equals(node.module()) && LOOPS.contains(node.function())
      ) {
        node
          .arguments()
          .stream()
          .skip(1)
          .filter(argument -> argument.is("fn") || argument.is("&"))
          .forEach(body -> findQueries(body, findings));
      } else if (node.is("for")) {
        node.section("do").ifPresent(body -> findQueries(body, findings));
      }
    });
  }

  private void findQueries(ElixirAst body, List<Finding> findings) {
    body.walk(node -> {
      String module = node.module();
      if (
        module != null &&
        (module.equals("Repo") || module.endsWith(".Repo")) &&
        READS.contains(node.function())
      ) {
        Finding finding = new Finding(
          node.line(),
          "Load all the rows with one query before the loop"
        );
        if (!findings.contains(finding)) {
          findings.add(finding);
        }
      }
    });
  }
}
