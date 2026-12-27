options = [verify: :verify_none] # Noncompliant
options = [{:verify, :verify_none}] # Noncompliant

options = [verify: :verify_peer, cacerts: :public_key.cacerts_get()]
:verify_none
