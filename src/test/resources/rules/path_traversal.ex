defmodule Sample do
  def a(conn, %{"file" => file}), do: File.read(Path.join("uploads", file)) # Noncompliant
  def b(conn, params), do: send_file(conn, 200, "uploads/#{params["file"]}") # Noncompliant

  def c(conn, %{"file" => file}) do
    {:ok, path} = Path.safe_relative(file, "uploads")
    send_file(conn, 200, path)
  end

  def d(path), do: File.read(path)
  def e(conn, %{"file" => %Plug.Upload{path: path}}), do: File.read(path)
end
