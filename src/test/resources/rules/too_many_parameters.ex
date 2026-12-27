defmodule Sample do
  def ship(a, b, c, d, e, f, g, h), do: [a, b, c, d, e, f, g, h] # Noncompliant
  def ship(a, _, _, _, _, _, _, nil), do: a

  def seven(a, b, c, d, e, f, g) when is_list(a), do: [a, b, c, d, e, f, g]
end
