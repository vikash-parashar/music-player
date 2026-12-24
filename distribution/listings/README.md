# Play Store listings

One folder per store language, in the layout fastlane uses:
`<language>/title.txt` (30 chars max), `short_description.txt` (80), `full_description.txt` (4000),
and optionally `images/phoneScreenshots/*.png` (max 8, sent in name order) and `images/featureGraphic.png`.

Languages: en-IN (default), hi-IN, en-US, de-DE, fr-FR, es-ES.

Rules kept in every language: no prices, no other apps' names, no "best"/"#1", and only features
that are in the build that is live on Play.

## How it reaches Play

Merging a change under `distribution/listings/` into main runs the "Update Play listings" workflow
(it can also be run by hand from Actions). It uses the `PLAY_SERVICE_ACCOUNT_JSON` secret and the
Play Developer API: text for every language folder, and screenshots/feature graphic for languages
that have an `images/` folder (those replace the old ones). No build is uploaded.
If managed publishing is on, press "Publish changes" in Play Console afterwards.

So merge a listing change only once the app version it describes is live.

## Screenshots

`.github/workflows/store-screenshots.yml` runs the real app on an emulator with an original demo
library (`.github/scripts/store_media.py`: made-up songs, artists and cover art) and captures each
feature screen in English and Hindi (`store_shots.py`). The raw screens land in a `store-shots-N`
pre-release; the captioned 1080x1920 slides in `images/` are made from them.
