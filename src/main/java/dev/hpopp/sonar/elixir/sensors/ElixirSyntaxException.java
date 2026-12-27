package dev.hpopp.sonar.elixir.sensors;

/** Raised when a source file is not valid Elixir, or uses syntax this plugin does not know. */
public class ElixirSyntaxException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final int line;

  public ElixirSyntaxException(int line, String message) {
    super(message);
    this.line = line;
  }

  public int line() {
    return line;
  }
}
