if length(items) == 0, do: :empty # Noncompliant
if length(items) > 0, do: :some # Noncompliant
if items |> Enum.count() == 0, do: :empty # Noncompliant
if Enum.count(items, &valid?/1) > 0, do: :some # Noncompliant

if length(items) == 2, do: :pair
if items == [], do: :empty
if map_size(items) == 0, do: :empty
