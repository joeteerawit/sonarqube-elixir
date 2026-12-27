defmodule Sample do
  @maxRetries 3 # Noncompliant
  @max_retries 3

  def retries, do: @maxRetries
end
