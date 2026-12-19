# Firebase Analytics: how long people use Ampli before buying

Play builds send one anonymous event, `ampli_purchase`, for each completed purchase
(code: `app/src/main/java/com/vikash/mp3player/data/UsageStats.kt`). Its parameters:

| Parameter | Meaning |
|---|---|
| `kind` | pro, supporter, looks_pack, stories_pass or tip |
| `sku` | Play product ID, e.g. `ampli_pro` |
| `days_since_install` | Whole days from install to the purchase (-1 if unknown, e.g. reinstalled later) |
| `trial` | `welcome_trial` (bought during the 14-day free Pro), `after_trial` or `unknown` |
| `active_days` | Different days the app was opened before buying (-1 for an older purchase) |

Purchases made before this build are sent once too, when the buyer opens the updated app,
using Play's own purchase time.

Nothing is sent until the four repo variables below exist. Test APKs (qa, debug, r8) never send.

## One-time setup (about 10 minutes, free Spark plan, no card)

1. https://console.firebase.google.com > **Add project** > name `Ampli` > keep **Google Analytics on** >
   pick or create an Analytics account (region India).
2. In the project: **Add app > Android**. Package name `com.vikash.ampli`, nickname `Ampli MP3`.
   Skip the google-services.json download and the SDK steps (the app does this itself).
3. **Project settings > General > Your apps > Ampli MP3**: copy these into GitHub
   (repo **Settings > Secrets and variables > Actions > Variables**). They are public IDs, not secrets.

   | Repo variable | Where in Firebase |
   |---|---|
   | `FIREBASE_APP_ID` | App ID (`1:…:android:…`) |
   | `FIREBASE_API_KEY` | Web API key (Project settings > General) |
   | `FIREBASE_PROJECT_ID` | Project ID |
   | `FIREBASE_SENDER_ID` | Project number (Cloud Messaging tab: Sender ID) |

4. In Google Analytics (Firebase > Analytics > **Custom definitions**) add custom dimensions
   `kind`, `trial` and custom metrics `days_since_install`, `active_days` (event scope), so they show
   in reports. Until then they are visible in **Realtime** and **DebugView**.
5. The next main build uploads to Play with Firebase on.

## Play Console > App content > Data safety (update before the release goes to production)

Data collected (not shared; processing by Google as our service provider does not count as sharing):

- **App activity > App interactions**: collected, not shared, processed ephemerally: No,
  optional (users can turn it off), purpose **Analytics**.
- **App activity > Other actions** (purchase timing): same answers, purpose **Analytics**.
- **App info and performance**: nothing new.
- **Device or other IDs**: already declared for AdMob; add purpose **Analytics** (Firebase app-instance ID).

Encrypted in transit: Yes. Users can request deletion: Yes (support@ampliapps.in / Settings switch).
