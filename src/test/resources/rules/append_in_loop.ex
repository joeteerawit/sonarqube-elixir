Enum.reduce(users, [], fn user, acc -> acc ++ [user.name] end) # Noncompliant

users
|> Enum.reduce([], fn user, acc ->
  name = String.trim(user.name)
  acc ++ [name] # Noncompliant
end)

Enum.reduce(users, [], fn user, acc -> [user.name | acc] end)
Enum.reduce(lists, [], fn list, acc -> list ++ acc end)
Enum.reduce(lists, [], fn list, acc -> acc ++ list end)
all = first ++ [last]
