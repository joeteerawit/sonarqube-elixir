pipeline :browser do # Noncompliant
  plug :accepts, ["html"]
  plug :fetch_session
end

pipeline :api do
  plug :accepts, ["json"]
end
