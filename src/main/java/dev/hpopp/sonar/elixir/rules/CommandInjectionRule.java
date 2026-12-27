package dev.hpopp.sonar.elixir.rules;

import dev.hpopp.sonar.elixir.sensors.ElixirAst;
import java.util.List;
import java.util.Set;
import org.sonar.api.batch.fs.InputFile;

/** Shell commands should not be built from values. */
public class CommandInjectionRule extends DetectionRule {

  private static final Set<String> SHELLS = Set.of(
    "sh",
    "bash",
    "zsh",
    "/bin/sh",
    "/bin/bash",
    "cmd",
    "powershell"
  );

  public CommandInjectionRule() {
    super("command_injection");
  }

  @Override
  public boolean appliesTo(InputFile file) {
    return ElixirRule.isApplicationCode(file);
  }

  @Override
  void detect(ElixirAst ast, List<Finding> findings) {
    for (ElixirAst function : functions(ast.withoutPipes())) {
      function.walk(node -> {
        ElixirAst command = shellCommand(node);
        if (command != null && isBuiltText(command, function)) {
          findings.add(
            new Finding(
              node.line(),
              "Use System.cmd/3 with a list of arguments, a shell can run injected commands"
            )
          );
        }
      });
    }
  }

  private ElixirAst shellCommand(ElixirAst node) {
    List<ElixirAst> arguments = node.function() == null
      ? List.of()
      : node.arguments();
    if (arguments.isEmpty()) {
      return null;
    }
    ElixirAst first = arguments.get(0);
    if (node.isCall(":os", "cmd") || node.isCall("System", "shell")) {
      return first;
    }
    boolean port =
      node.isCall("Port", "open") || node.isCall(":erlang", "open_port");
    if (
      port &&
      first.is(ElixirAst.TUPLE) &&
      first.children().size() == 2 &&
      first.children().get(0).isAtom("spawn")
    ) {
      return first.children().get(1);
    }
    boolean shell =
      node.isCall("System", "cmd") &&
      first.is(ElixirAst.STRING) &&
      SHELLS.contains(first.value()) &&
      arguments.size() > 1 &&
      arguments.get(1).is(ElixirAst.LIST) &&
      !arguments.get(1).children().isEmpty();
    if (shell) {
      List<ElixirAst> words = arguments.get(1).children();
      return words.get(words.size() - 1);
    }
    return null;
  }
}
