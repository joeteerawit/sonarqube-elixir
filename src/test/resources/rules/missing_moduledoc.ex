defmodule Sample.Orders do # Noncompliant
  def list, do: []
end

defmodule Sample.Documented do
  @moduledoc "Orders"
end

defmodule Sample.Error do
  defexception [:message]
end

defmodule SampleWeb.OrderController do
  def index(conn, _), do: conn
end

defmodule name do
  def generated, do: true
end
