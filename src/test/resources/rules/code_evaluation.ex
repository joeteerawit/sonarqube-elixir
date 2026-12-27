defmodule Sample do
  def run(code), do: Code.eval_string(code) # Noncompliant

  def compile(code) do
    code |> String.trim() |> Code.compile_string() # Noncompliant
  end

  def constant, do: Code.eval_string("1 + 1")

  defmacro build(code), do: Code.eval_string(code)
end
