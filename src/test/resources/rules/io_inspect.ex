IO.inspect(value) # Noncompliant
value |> IO.inspect(label: "x") |> save() # Noncompliant
Enum.each(values, &IO.inspect/1) # Noncompliant

IO.inspect(device, value, [])
inspect(value)
value |> IO.inspect(opts)
