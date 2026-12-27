defmodule Sample do
  def a(name), do: Repo.query("SELECT * FROM users WHERE name = '#{name}'") # Noncompliant
  def b(id), do: Sample.Repo.query!("DELETE FROM users WHERE id = " <> id) # Noncompliant

  def c(ids) do
    sql = """
    SELECT * FROM users
    WHERE id IN (#{ids})
    """

    Ecto.Adapters.SQL.query!(Repo, sql, []) # Noncompliant
  end

  def d(name), do: Repo.query("SELECT * FROM users WHERE name = $1", [name])
  def e(table), do: Repo.query!("DELETE FROM #{table} WHERE id = $1", [1])
  def f(wait), do: Repo.query!("SET LOCAL lock_timeout = #{wait}")
  def g, do: Repo.query("SELECT * FROM users LIMIT #{@limit}")
end
