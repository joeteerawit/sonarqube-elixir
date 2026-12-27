defmodule Sample do
  def a do
    run()
  rescue
    error ->
      log(error)
      raise error # Noncompliant
  end

  def b do
    run()
  rescue
    error in [RuntimeError] -> raise error # Noncompliant
  end

  def c do
    run()
  rescue
    error -> reraise error, __STACKTRACE__
  end

  def d do
    run()
  rescue
    _error in [ArgumentError] -> raise Sample.Error, "bad input"
  end
end
