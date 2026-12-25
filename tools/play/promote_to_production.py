"""Put a bundle that is ALREADY on Google Play (e.g. uploaded to the closed test by a main merge)
on the production track, with release notes. Play refuses to upload the same version code twice
("App Bundle with version code N is added previously"), so this assigns the existing one instead.

Writes done=true to $GITHUB_OUTPUT when it released, done=false when the bundle is not on Play
yet (then the normal upload steps run).

Usage: PLAY_JSON=<service account json> python promote_to_production.py <package> <build> <rollout> <notes_dir>
"""
import json, os, sys
from pathlib import Path

import google.auth.transport.requests
from google.oauth2 import service_account

API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications"


def output(key, value):
    path = os.environ.get("GITHUB_OUTPUT")
    if path:
        with open(path, "a") as f:
            f.write(f"{key}={value}\n")
    print(f"{key}={value}")


def main():
    package, build, rollout, notes_dir = sys.argv[1], int(sys.argv[2]), float(sys.argv[3]), Path(sys.argv[4])
    creds = service_account.Credentials.from_service_account_info(
        json.loads(os.environ["PLAY_JSON"]),
        scopes=["https://www.googleapis.com/auth/androidpublisher"],
    )
    session = google.auth.transport.requests.AuthorizedSession(creds)

    def call(method, path, **kw):
        r = session.request(method, f"{API}/{package}{path}", **kw)
        if r.status_code >= 300:
            sys.exit(f"Play API {method} {path} failed ({r.status_code}): {r.text}")
        return r.json() if r.text else {}

    edit = call("POST", "/edits")["id"]
    codes = {b["versionCode"] for b in call("GET", f"/edits/{edit}/bundles").get("bundles", [])}
    if build not in codes:
        call("DELETE", f"/edits/{edit}")
        output("done", "false")
        return

    notes = []
    for f in sorted(notes_dir.glob("whatsnew-*")):
        notes.append({"language": f.name.removeprefix("whatsnew-"), "text": f.read_text(encoding="utf-8").strip()})
    release = {"versionCodes": [str(build)], "releaseNotes": notes}
    if rollout >= 1.0:
        release["status"] = "completed"
    else:
        release.update(status="inProgress", userFraction=rollout)
    call("PUT", f"/edits/{edit}/tracks/production", json={"track": "production", "releases": [release]})
    print(f"production track: build {build}, {release['status']}, notes {[n['language'] for n in notes]}")

    r = session.post(f"{API}/{package}/edits/{edit}:commit")
    if r.status_code >= 300 and "changesNotSentForReview" in r.text:
        r = session.post(f"{API}/{package}/edits/{edit}:commit", params={"changesNotSentForReview": "true"})
        if r.status_code < 300:
            print("::warning::Saved in Play Console but not sent for review: press 'Send for review' in Publishing overview.")
    if r.status_code >= 300:
        sys.exit(f"Commit failed ({r.status_code}): {r.text}")
    output("done", "true")


if __name__ == "__main__":
    main()
