# Production release (Ampli MP3)

## How builds reach Play

- Every merge to `main` builds `Ampli-N.apk` + `Ampli-N.aab` (N = Actions run number = versionCode,
  versionName `1.0.N`) and attaches them to the GitHub release `build-N`.
- The same run uploads the bundle to the **closed test (alpha)** track, unless
  `distribution/PLAY_UPLOAD_PAUSED` exists. It never uploads to production by itself.
- Production goes through `.github/workflows/release-production.yml`, which takes an
  **already-built** bundle from release `build-N` (the exact bundle that passed QA) and sends it to
  the production track as a staged rollout.

## Release steps

1. All feature PRs and the final translation pass are merged; the `main` build N is green and its
   `qa-report.md` (on release `build-N`) shows no failures. Install `Ampli-N.apk` and smoke test.
2. One PR containing:
   - `distribution/PLAY_UPLOAD_PAUSED` (any text): while Google reviews the production release,
     a new closed-test upload would cancel that review.
   - `distribution/whatsnew-production/whatsnew-<lang>` for each Play listing language
     (500 characters max each).
   - `distribution/production-release.env`:
     ```
     BUILD=N
     ROLLOUT=0.2
     ```
3. Merging that PR runs "Release to Production": build N goes to production at 20% and into review.
   If Play refuses to send it for review automatically, it is saved and the owner presses
   **Send for review** in Play Console > Publishing overview.
4. After approval, watch Android vitals (crashes/ANRs) for 1–2 days, then raise `ROLLOUT`
   (0.5, then 1.0) in `production-release.env` with the same `BUILD` and merge again.
5. Once rolled out, delete `distribution/PLAY_UPLOAD_PAUSED` so closed-test uploads resume.

## Checks before every production release

- Repo variable `TESTER_PRO` is not `true` (the workflow refuses it). The constant also expires on
  its own after `TESTER_PRO_UNTIL`.
- New permissions or SDKs: update Play Console > App content (Data safety, permission declarations)
  **before** sending for review.
- Store listing text and screenshots match the features in the build.
