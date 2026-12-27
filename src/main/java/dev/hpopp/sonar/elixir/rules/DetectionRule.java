package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.sensor.SensorContext;

/** A rule that only has to find lines and messages in the AST. */
abstract class DetectionRule implements ElixirRule {

  private final String key;

  DetectionRule(String key) {
    this.key = key;
  }

  record Finding(int line, String message) {
    // Empty
  }

  abstract void detect(ElixirAst ast, List<Finding> findings);

  List<Finding> detect(ElixirAst ast) {
    List<Finding> findings = new ArrayList<>();
    detect(ast, findings);
    return findings;
  }

  @Override
  public String ruleKey() {
    return key;
  }

  @Override
  public void analyze(SensorContext context, InputFile file, ElixirAst ast) {
    for (Finding finding : detect(ast)) {
      report(context, file, finding.line(), finding.message());
    }
  }

  // Questions that several rules ask

  /** Text built from values: "a #{b}" or "a" <> b, also as a charlist. */
  static boolean isBuiltText(ElixirAst node) {
    if (node.is(ElixirAst.INTERPOLATION)) {
      return node.children().stream().anyMatch(DetectionRule::isDynamic);
    }
    if (node.is("<>") || node.is("++")) {
      return isDynamic(node);
    }
    boolean conversion =
      node.is("to_charlist") ||
      node.isCall("String", "to_charlist") ||
      node.type().startsWith("sigil_");
    return (
      conversion && node.arguments().stream().anyMatch(DetectionRule::isBuiltText)
    );
  }

  /** Also follows a variable to where the function assigns it. */
  static boolean isBuiltText(ElixirAst node, ElixirAst function) {
    if (!node.isVariable()) {
      return isBuiltText(node);
    }
    return function
      .findAll("=")
      .stream()
      .anyMatch(assignment ->
        assignment.children().get(0).sameCode(node) &&
        isBuiltText(assignment.children().get(1))
      );
  }

  /** False for literals and module attributes, which a user cannot change. */
  static boolean isDynamic(ElixirAst node) {
    if (
      node.is("@") ||
      node.is("__MODULE__") ||
      node.is("__aliases__") ||
      node.is(ElixirAst.STRING) ||
      node.is(ElixirAst.CHARLIST) ||
      node.is(ElixirAst.NUMBER) ||
      node.is(ElixirAst.ATOM)
    ) {
      return false;
    }
    boolean container =
      node.is(ElixirAst.INTERPOLATION) ||
      node.is(ElixirAst.LIST) ||
      node.is("<>") ||
      node.is("++") ||
      node.type().startsWith("sigil_");
    return !container ||
      node.children().stream().anyMatch(DetectionRule::isDynamic);
  }

  /** Every function definition with a body. */
  static List<ElixirAst> functions(ElixirAst ast) {
    List<ElixirAst> functions = new ArrayList<>();
    ast.walk(node -> {
      boolean definition =
        node.is("def") || node.is("defp") || node.is("defmacro") || node.is("defmacrop");
      if (definition && node.section("do").isPresent()) {
        functions.add(node);
      }
    });
    return functions;
  }

  /** The "name(args)" node of a definition, without its guard. */
  static ElixirAst signature(ElixirAst definition) {
    ElixirAst head = definition.children().get(0);
    return head.is("when") ? head.children().get(0) : head;
  }

  /** Names of the variables used anywhere in the given code. */
  static Set<String> variables(ElixirAst ast) {
    Set<String> names = new TreeSet<>();
    ast.walk(node -> {
      if (node.isVariable()) {
        names.add(node.type());
      }
    });
    return names;
  }
}
