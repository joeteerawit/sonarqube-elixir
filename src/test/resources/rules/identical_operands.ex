defmodule Sample do
  def same?(old, new), do: old.name == old.name # Noncompliant
  def both?(a, b), do: a && a # Noncompliant
  def zero(a), do: a - a # Noncompliant

  @spec integer - integer :: integer
  def a - a, do: 0
  def changed?(old, new), do: old.name != new.name
  def random?, do: roll() == roll()
  def double(a), do: a + a
end
