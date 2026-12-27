package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.List;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;

/**
 * S006: Modules should not have too many lines.
 *
 * Finds defmodule nodes in the AST and reports when they span more lines than
 * the threshold.
 */
public class LargeModuleRule implements ElixirRule {

  private static final String KEY = "large_module";
  static final int DEFAULT_MAX_LINES = 500;

  private final int maxLines;

  public LargeModuleRule() {
    this(DEFAULT_MAX_LINES);
  }

  public LargeModuleRule(int maxLines) {
    this.maxLines = maxLines;
  }

  @Override
  public String ruleKey() {
    return KEY;
  }

  @Override
  public boolean appliesTo(InputFile file) {
    return true;
  }

  @Override
  public void analyze(SensorContext context, InputFile file, ElixirAst ast) {
    for (Finding finding : detect(ast)) {
      report(context, file, finding.line(), finding.moduleName() +
            " has " +
            finding.lineCount() +
            " lines (max " +
            maxLines +
            ")");
    }
  }

  List<Finding> detect(ElixirAst ast) {
    List<Finding> findings = new ArrayList<>();
    for (ElixirAst defmodule : ast.findAll("defmodule")) {
      int startLine = defmodule.line();
      int lineCount = defmodule.endLine() - startLine + 1;
      if (lineCount > maxLines) {
        String name = extractModuleName(defmodule);
        findings.add(new Finding(name, startLine, lineCount));
      }
    }
    return findings;
  }

  private String extractModuleName(ElixirAst defmodule) {
    List<ElixirAst> children = defmodule.children();
    if (children.isEmpty()) {
      return "Module";
    }

    ElixirAst aliases = children.get(0);
    if ("__aliases__".equals(aliases.type())) {
      List<String> parts = aliases
        .children()
        .stream()
        .filter(c -> c.value() != null)
        .map(ElixirAst::value)
        .toList();
      if (!parts.isEmpty()) {
        return String.join(".", parts);
      }
    }
    return "Module";
  }

  record Finding(String moduleName, int line, int lineCount) {
    // Empty
  }
}
