defmodule Sample do
  @url System.get_env("API_URL") # Noncompliant
  @options [
    salt: System.fetch_env!("SALT") # Noncompliant
  ]
  @timeout Application.compile_env(:sample, :timeout)

  @doc "Reads the variable"
  def url, do: System.get_env("API_URL")
end
