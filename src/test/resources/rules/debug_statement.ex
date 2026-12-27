defmodule Sample do
  def total(items) do
    require IEx
    IEx.pry() # Noncompliant
    items |> Enum.sum() |> dbg() # Noncompliant
    dbg(items) # Noncompliant
  end

  def dbg_enabled?(dbg), do: dbg
end
