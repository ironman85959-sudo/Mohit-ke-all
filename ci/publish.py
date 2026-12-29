import os, json
from google.oauth2 import service_account
from google.auth.transport.requests import AuthorizedSession
s = AuthorizedSession(service_account.Credentials.from_service_account_info(json.loads(os.environ["SA"]), scopes=["https://www.googleapis.com/auth/cloud-platform"]))
b, p = "https://firebaserules.googleapis.com/v1/", "projects/filtrom-dd311"
live = s.get(b+p+"/releases/cloud.firestore").json()["rulesetName"]
assert "\n".join(f["content"] for f in s.get(b+live).json()["source"]["files"]).strip() == open("ci/old.rules").read().strip(), "live changed"
r = s.post(b+p+"/rulesets", json={"source":{"files":[{"name":"firestore.rules","content":open("ci/new.rules").read()}]}}); print(r.status_code, r.text[:600]); r.raise_for_status()
n = p+"/releases/cloud.firestore"; u = s.patch(b+n, json={"release":{"name":n,"rulesetName":r.json()["name"]}}); u.raise_for_status(); print("PUBLISHED, previous", live)
