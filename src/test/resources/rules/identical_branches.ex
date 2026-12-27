if admin?, do: list(), else: list() # Noncompliant

cond do # Noncompliant
  a -> 1
  b -> 1
end

if admin?, do: list(), else: list(user)
if admin?, do: list()

cond do
  a -> 1
  b -> 2
end
