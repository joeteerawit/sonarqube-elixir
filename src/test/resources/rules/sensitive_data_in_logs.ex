Logger.info("Login with #{user.password}") # Noncompliant
Logger.debug(api_key) # Noncompliant
Logger.warning("Bad token", token: params["access_token"]) # Noncompliant

Logger.info("Login of #{user.id}")
Logger.info("Key present: #{is_nil(api_key)}")
Logger.info("Token #{Sample.mask(access_token)}")
Logger.info("The password was changed")
