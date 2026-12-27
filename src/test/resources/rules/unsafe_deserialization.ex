:erlang.binary_to_term(payload) # Noncompliant
payload |> Base.decode64!() |> :erlang.binary_to_term() # Noncompliant
:erlang.binary_to_term(payload, [:used]) # Noncompliant

:erlang.binary_to_term(payload, [:safe])
:erlang.binary_to_term(payload, options)
Plug.Crypto.non_executable_binary_to_term(payload)
:erlang.binary_to_term(:erlang.term_to_binary(term))
