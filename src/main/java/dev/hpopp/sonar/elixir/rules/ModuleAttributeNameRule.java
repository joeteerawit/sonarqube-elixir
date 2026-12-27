package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;

/**
 * Module attribute names should be written in snake_case.
 *
 * Walks the AST looking for @ nodes and checks whether the declared attribute
 * name follows snake_case conventions.
 */
public class ModuleAttributeNameRule implements ElixirRule {

  private static final String KEY = "module_attribute_names";

  private static final Pattern SNAKE_CASE = Pattern.compile(
    "^[\\p{Ll}\\p{Lo}_][\\p{Ll}\\p{Lo}\\p{M}\\p{N}_]*[?!]?$"
  );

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
      report(context, file, finding.line(), "Rename \"@" + finding.name() + "\" to use snake_case");
    }
  }

  List<Finding> detect(ElixirAst ast) {
    List<Finding> findings = new ArrayList<>();
    ast.walk(node -> {
      if (!"@".equals(node.type())) {
        return;
      }
      List<ElixirAst> children = node.children();
      if (children.isEmpty()) {
        return;
      }

      ElixirAst attribute = children.get(0);
      if (attribute.children().isEmpty()) {
        // "@name" reads the attribute, only its definition is reported
        return;
      }

      String name = attribute.type();
      if (!SNAKE_CASE.matcher(name).matches()) {
        findings.add(new Finding(name, node.line()));
      }
    });
    return findings;
  }

  record Finding(String name, int line) {}
}
