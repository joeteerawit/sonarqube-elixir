package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;

/**
 * S005: Modules should have a @moduledoc attribute.
 *
 * Walks the AST looking for defmodule nodes and checks whether the module body
 * contains a @moduledoc. Modules that set @moduledoc false are considered
 * compliant (intentional suppression). Scripts, exceptions and the modules that
 * Phoenix generates without documentation are left out, as in Credo.
 */
public class MissingModuledocRule implements ElixirRule {

  private static final String KEY = "missing_moduledoc";

  private static final Pattern UNDOCUMENTED = Pattern.compile(
    ".*(Test|Controller|Endpoint|Live(\\.\\w+)?|Repo|Router|Socket|View|HTML|JSON|Telemetry|Layouts|Mailer)$"
  );

  @Override
  public String ruleKey() {
    return KEY;
  }

  @Override
  public boolean appliesTo(InputFile file) {
    // Files from the protobuf generator
    return (
      ElixirRule.isCompiledCode(file) && !file.filename().endsWith(".pb.ex")
    );
  }

  @Override
  public void analyze(SensorContext context, InputFile file, ElixirAst ast) {
    for (Finding finding : detect(ast)) {
      report(context, file, finding.line(), "Add @moduledoc to " + finding.moduleName());
    }
  }

  /** Detect modules missing @moduledoc, returning findings with location info. */
  List<Finding> detect(ElixirAst ast) {
    List<Finding> findings = new ArrayList<>();
    for (ElixirAst defmodule : ast.findAll("defmodule")) {
      if (
        defmodule.children().isEmpty() ||
        !defmodule.children().get(0).is("__aliases__")
      ) {
        // "defmodule name do" builds modules at run time
        continue;
      }
      String moduleName = extractModuleName(defmodule);
      if (
        !UNDOCUMENTED.matcher(moduleName).matches() &&
        !hasModuledoc(defmodule) &&
        !isException(defmodule)
      ) {
        findings.add(new Finding(moduleName, defmodule.line()));
      }
    }
    return findings;
  }

  private boolean hasModuledoc(ElixirAst defmodule) {
    ElixirAst body = getModuleBody(defmodule);
    if (body == null) {
      return false;
    }

    for (ElixirAst expr : body.blockChildren()) {
      if ("@".equals(expr.type())) {
        for (ElixirAst attr : expr.children()) {
          if ("moduledoc".equals(attr.type())) {
            return true;
          }
        }
      }
    }
    return false;
  }

  private boolean isException(ElixirAst defmodule) {
    ElixirAst body = getModuleBody(defmodule);
    return (
      body != null &&
      body.blockChildren().stream().anyMatch(e -> e.is("defexception"))
    );
  }

  /**
   * Navigate defmodule -> children[1] (keyword list) -> "do" keyword -> body.
   */
  private ElixirAst getModuleBody(ElixirAst defmodule) {
    List<ElixirAst> children = defmodule.children();
    if (children.size() < 2) {
      return null;
    }

    ElixirAst kwList = children.get(1);
    return kwList.keyword("do").orElse(null);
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

  record Finding(String moduleName, int line) {
    // Empty
  }
}
