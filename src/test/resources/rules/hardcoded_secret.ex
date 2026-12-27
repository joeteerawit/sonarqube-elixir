config :sample, password: "hunter2" # Noncompliant
config :sample, api_key: "9f86d081884c7d65" # Noncompliant

schema "users" do
  field :password, :string, redact: true
  field :token, :binary
end

@types [password: :string, token: :binary]
config :sample, password: System.fetch_env!("PASSWORD")
config :sample, password: ""
config :sample, password: "password"
labels = [password: "Enter your password", token: "/tokens/new"]
"sk_live_"
