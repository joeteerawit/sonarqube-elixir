String.trim(name) |> String.upcase() # Noncompliant
list(user) |> Enum.count() # Noncompliant

name |> String.trim() |> String.upcase()
user.name |> String.upcase()
Config.load() |> Map.get(:name)
from(u in User) |> Repo.all()
[1, 2] |> Enum.sum()
