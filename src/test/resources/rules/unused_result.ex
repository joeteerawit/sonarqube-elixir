defmodule Sample do
  def a(state) do
    Map.put(state, :count, 1) # Noncompliant
    state
  end

  def b(name) do
    name |> String.trim() # Noncompliant
    name
  end

  def c(state) do
    state = Map.put(state, :count, 1)
    Enum.into(state, File.stream!("out"), &save/1)
    Map.put(state, :done, true)
  end
end
