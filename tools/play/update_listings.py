"""Send store-listing text from distribution/listings/<lang>/ to Google Play.

Uses the Play Developer API directly (edits.insert -> listings.update per language ->
edits.commit), so no build or version code is needed. Only the languages present as
folders are touched.

Screenshots: if <lang>/images/phoneScreenshots/ holds PNG/JPG files, that language's phone
screenshots are replaced by them (sorted by name, max 8). Same for
<lang>/images/featureGraphic.png. Languages without an images folder keep theirs.

Usage: PLAY_JSON=<service account json> python update_listings.py <listings_dir> <package>
"""
import json, os, sys
from pathlib import Path

import google.auth.transport.requests
from google.oauth2 import service_account

API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications"


def main():
    root, package = Path(sys.argv[1]), sys.argv[2]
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
    for lang_dir in sorted(p for p in root.iterdir() if p.is_dir()):
        read = lambda name: (lang_dir / name).read_text(encoding="utf-8").strip()
        body = {
            "language": lang_dir.name,
            "title": read("title.txt"),
            "shortDescription": read("short_description.txt"),
            "fullDescription": read("full_description.txt"),
        }
        call("PUT", f"/edits/{edit}/listings/{lang_dir.name}", json=body)
        print(f"listing {lang_dir.name}: {body['title']}")
        upload_images(call, session, package, edit, lang_dir)
    # With managed publishing on, the owner still presses "Publish changes" in Play Console.
    # Never cancel an app update that is already in Google review (the API default would cancel
    # it and resubmit everything, which restarts the review). If something is in review, stop.
    safe = {"changesInReviewBehavior": "ERROR_IF_IN_REVIEW"}
    r = session.post(f"{API}/{package}/edits/{edit}:commit", params=safe)
    if r.status_code >= 300 and "changesNotSentForReview" in r.text:
        r = session.post(f"{API}/{package}/edits/{edit}:commit", params={**safe, "changesNotSentForReview": "true"})
    if r.status_code >= 300 and "review" in r.text.lower():
        sys.exit(f"Not published: an update is in Google review right now. Re-run after it is approved. ({r.status_code}): {r.text}")
    if r.status_code >= 300:
        sys.exit(f"Commit failed ({r.status_code}): {r.text}")
    print("Committed. Check Play Console > Publishing overview.")


UPLOAD = "https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications"


def upload_images(call, session, package, edit, lang_dir):
    lang = lang_dir.name
    shots_dir = lang_dir / "images" / "phoneScreenshots"
    shots = sorted(p for p in shots_dir.glob("*") if p.suffix.lower() in (".png", ".jpg", ".jpeg")) if shots_dir.is_dir() else []
    if shots:
        if len(shots) > 8:
            sys.exit(f"{lang}: Play allows at most 8 phone screenshots, found {len(shots)}")
        call("DELETE", f"/edits/{edit}/listings/{lang}/phoneScreenshots")
        for p in shots:
            send(session, package, edit, lang, "phoneScreenshots", p)
        print(f"  {lang}: {len(shots)} phone screenshots")
    graphic = next((p for p in (lang_dir / "images").glob("featureGraphic.*")), None) if (lang_dir / "images").is_dir() else None
    if graphic:
        call("DELETE", f"/edits/{edit}/listings/{lang}/featureGraphic")
        send(session, package, edit, lang, "featureGraphic", graphic)
        print(f"  {lang}: feature graphic")


def send(session, package, edit, lang, kind, path):
    mime = "image/png" if path.suffix.lower() == ".png" else "image/jpeg"
    r = session.post(
        f"{UPLOAD}/{package}/edits/{edit}/listings/{lang}/{kind}",
        params={"uploadType": "media"}, data=path.read_bytes(), headers={"Content-Type": mime},
    )
    if r.status_code >= 300:
        sys.exit(f"Upload {lang}/{kind}/{path.name} failed ({r.status_code}): {r.text}")


if __name__ == "__main__":
    main()
