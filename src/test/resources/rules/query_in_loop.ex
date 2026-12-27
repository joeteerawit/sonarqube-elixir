Enum.map(orders, fn order -> Repo.get(User, order.user_id) end) # Noncompliant
orders |> Enum.each(&Sample.Repo.preload(&1, :user)) # Noncompliant

for order <- orders do
  Repo.one(query(order)) # Noncompliant
end

for user <- Repo.all(User), do: user.name
Enum.map(Repo.all(User), & &1.name)
Enum.each(orders, &Repo.insert!/1)
Enum.flat_map([User, Bot], &Repo.all/1)
