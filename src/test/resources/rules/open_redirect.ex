defmodule Sample do
  def a(conn, %{"to" => url}), do: redirect(conn, external: url) # Noncompliant

  def b(conn, params) do
    url = params["to"] || "/"
    conn |> put_status(302) |> redirect(external: url) # Noncompliant
  end

  def c(conn, %{"to" => path}), do: redirect(conn, to: path)
  def d(conn, _params), do: redirect(conn, external: "https://example.com")

  def e(conn, %{"to" => url}) do
    with {:ok, url} <- Sample.Hosts.check(url), do: redirect(conn, external: Sample.build(url))
  end
end
