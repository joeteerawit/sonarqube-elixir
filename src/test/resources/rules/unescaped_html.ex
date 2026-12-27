defmodule Sample do
  def a(comment), do: raw(comment.body) # Noncompliant
  def b(user), do: Phoenix.HTML.raw("<b>#{user.name}</b>") # Noncompliant

  def c(assigns) do
    ~H"""
    <p>{raw(@comment.body)}</p> <%!-- Noncompliant --%>
    <p><%= raw @params["q"] %></p> <%!-- Noncompliant --%>
    <p>{@comment.body}</p>
    <p>{raw(@post.body_html)}</p>
    """
  end

  def d, do: raw("<br>")
  def e(text), do: text |> Sample.Markdown.render() |> raw()
  def f(message), do: raw(message)
end
