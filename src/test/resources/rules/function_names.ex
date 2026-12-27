defmodule Sample do
  def handleMessage(:a), do: :ok # Noncompliant
  def handleMessage(:b), do: :ok

  def left + right, do: left
  defmacro sigil_H(text, modifiers), do: text
  def größe(value), do: value
  def unquote(name)(), do: :ok
end
