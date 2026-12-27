:crypto.hash(:md5, password) # Noncompliant
:erlang.md5(user.password <> salt) # Noncompliant
:crypto.hash(:sha, "#{secret}:#{time}") # Noncompliant

:crypto.hash(:sha256, password)
:crypto.hash(:md5, body)
etag = :erlang.md5(File.read!(path))
