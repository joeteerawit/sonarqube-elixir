defmodule Sample do
  def index(conn, %{"sort" => sort}), do: list(String.to_atom(sort)) # Noncompliant
  def show(conn, params), do: params["type"] |> String.trim() |> String.to_atom() # Noncompliant
  def edit(conn, _params), do: String.to_unsafe_atom(conn.params["a"]) # Noncompliant
  def new(conn, %{"kind" => kind}), do: :"kind_#{kind}" # Noncompliant
  def module(conn, %{"name" => name}), do: Module.concat(Sample, name) # Noncompliant

  def handle_event("sort", params, socket) do
    case params do
      %{"by" => by} -> assign(socket, by: String.to_atom(by)) # Noncompliant
    end
  end

  def existing(conn, %{"sort" => sort}), do: String.to_existing_atom(sort)
  def lookup(conn, %{"sort" => sort}), do: String.to_atom(Map.get(@columns, sort))
  def internal(column), do: String.to_atom(column)

  def allowed(conn, %{"sort" => sort}) when sort in ["name", "email"] do
    String.to_atom(sort)
  end

  def reassigned(conn, %{"sort" => sort}) do
    sort = known_column(sort)
    String.to_atom(sort)
  end

  def perform(%{"queue" => queue}), do: String.to_atom(queue)
end
