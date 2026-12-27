package dev.hpopp.sonar.elixir.sensors;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Represents a parsed Elixir AST node.
 *
 * Follows the shape of Elixir's own quoted expressions:
 *   - a local call or operator has its name as type and its arguments as
 *     children: "foo(1, 2)", "a + b", "defmodule Foo do ... end"
 *   - a variable has its name as type and as value
 *   - a remote call is a "<remote_call>" with the "." node first, then the
 *     arguments
 *   - keyword lists and do blocks are a "<keyword_list>" of
 *     "<keyword_pair>" nodes, with the key as value
 *   - literals and containers use the types below. Those with "<" cannot clash
 *     with a function name such as string() or list().
 *
 * Unlike quoted expressions, literals also have a line and column.
 */
public record ElixirAst(
  String type,
  int line,
  int column,
  int endLine,
  List<ElixirAst> children,
  String value
) {
  public static final String ATOM = "<atom>";
  public static final String STRING = "<string>";
  public static final String CHARLIST = "<charlist>";
  public static final String NUMBER = "<number>";
  /** A string, charlist or atom with "#{}". The value is the type it builds. */
  public static final String INTERPOLATION = "<interpolation>";
  /** "container[key]" */
  public static final String ACCESS = "<access>";
  public static final String LIST = "[]";
  public static final String TUPLE = "{}";
  public static final String MAP = "%{}";
  public static final String BITSTRING = "<<>>";
  public static final String KEYWORD_LIST = "<keyword_list>";
  public static final String KEYWORD_PAIR = "<keyword_pair>";
  public static final String REMOTE_CALL = "<remote_call>";
  /** Value of a remote call without parentheses or arguments, as in "user.name". */
  public static final String FIELD = "field";

  ElixirAst withChildren(List<ElixirAst> newChildren) {
    return new ElixirAst(type, line, column, endLine, newChildren, value);
  }

  public boolean is(String otherType) {
    return type.equals(otherType);
  }

  public boolean isAtom(String name) {
    return is(ATOM) && value.equals(name);
  }

  public boolean isVariable() {
    return type.equals(value);
  }

  /**
   * True for a call of the given function with a literal module: "IO.inspect"
   * or, for Erlang modules, ":os.cmd". Captures such as "&IO.inspect/1" match.
   */
  public boolean isCall(String module, String function) {
    return function.equals(function()) && module.equals(module());
  }

  /** Name of the called function of a remote call, or null. */
  public String function() {
    if (!is(REMOTE_CALL) || !children.get(0).is(".")) {
      return null;
    }
    List<ElixirAst> dot = children.get(0).children();
    return dot.size() == 2 && dot.get(1).is(ATOM) ? dot.get(1).value() : null;
  }

  /** Literal module of a remote call, such as "Ecto.Query" or ":os", or null. */
  public String module() {
    if (function() == null) {
      return null;
    }
    ElixirAst receiver = children.get(0).children().get(0);
    if (receiver.is(ATOM)) {
      return ":" + receiver.value();
    }
    return receiver.is("__aliases__") ? receiver.aliasName() : null;
  }

  /** Full name of an "__aliases__" node, such as "MyApp.Repo". */
  public String aliasName() {
    return String.join(
      ".",
      children.stream().map(c -> c.is(ATOM) ? c.value() : c.type()).toList()
    );
  }

  /** Arguments of a call, without the "." node of a remote call. */
  public List<ElixirAst> arguments() {
    return is(REMOTE_CALL) ? children.subList(1, children.size()) : children;
  }

  /** Get the value of a keyword pair by key (e.g., "do" from a do-block). */
  public Optional<ElixirAst> keyword(String key) {
    if (!is(KEYWORD_LIST)) {
      return Optional.empty();
    }
    return children
      .stream()
      .filter(c -> c.is(KEYWORD_PAIR) && key.equals(c.value()))
      .map(c -> c.children().get(0))
      .findFirst();
  }

  /** Get all top-level expressions in a block body. */
  public List<ElixirAst> blockChildren() {
    if (is("__block__")) {
      return children;
    }
    return List.of(this);
  }

  /** Recursively find all nodes matching a given type. */
  public List<ElixirAst> findAll(String nodeType) {
    List<ElixirAst> results = new ArrayList<>();
    walk(node -> {
      if (node.is(nodeType)) {
        results.add(node);
      }
    });
    return results;
  }

  /**
   * Rewrites pipes to plain calls, "a |> f(b)" to "f(a, b)", so that rules see
   * all the arguments of a call in one place.
   */
  public ElixirAst withoutPipes() {
    List<ElixirAst> rewritten = children
      .stream()
      .map(ElixirAst::withoutPipes)
      .toList();
    ElixirAst call = is("|>") ? rewritten.get(1) : null;
    if (call == null || call.isVariable() || call.type().startsWith("<") && !call.is(REMOTE_CALL)) {
      return withChildren(rewritten);
    }
    List<ElixirAst> arguments = new ArrayList<>(call.children());
    arguments.add(call.is(REMOTE_CALL) ? 1 : 0, rewritten.get(0));
    return new ElixirAst(
      call.type(), call.line(), call.column(), endLine, arguments, null
    );
  }

  /** True when both nodes are the same code, wherever they are in the file. */
  public boolean sameCode(ElixirAst other) {
    if (
      !type.equals(other.type) ||
      !Objects.equals(value, other.value) ||
      children.size() != other.children.size()
    ) {
      return false;
    }
    for (int i = 0; i < children.size(); i++) {
      if (!children.get(i).sameCode(other.children.get(i))) {
        return false;
      }
    }
    return true;
  }

  /** The do block of a call such as "defmodule", "if" or "case". */
  public Optional<ElixirAst> section(String key) {
    return children.isEmpty()
      ? Optional.empty()
      : children.get(children.size() - 1).keyword(key);
  }

  /** Clauses ("->" nodes) of a section, or an empty list if it has none. */
  public List<ElixirAst> clauses(String key) {
    return section(key)
      .filter(body -> body.is(LIST))
      .map(body -> body.children().stream().filter(c -> c.is("->")).toList())
      .orElse(List.of());
  }

  /** Walk all nodes depth-first. */
  public void walk(AstVisitor visitor) {
    visitor.visit(this);
    for (ElixirAst child : children) {
      child.walk(visitor);
    }
  }

  @FunctionalInterface
  public interface AstVisitor {
    void visit(ElixirAst node);
  }
}
