# Firebase setup for ShiftPay Trucker (anonymous stats)

The app works fully without Firebase. Until `app/google-services.json` exists, the release builds compile normally and any stats a user opted in to are **queued on the phone** (up to 60 records). After you add the file and publish an update, queued stats are uploaded.

## 1. Create the Firebase project
1. Go to https://console.firebase.google.com and sign in with the Google account you want to own the data.
2. Click **Add project** (or **Create a project**). Name it e.g. **ShiftPay**.
3. Google Analytics: choose **Enable** and pick or create an Analytics account (needed for Analytics for Firebase). Finish creating the project.

## 2. Add the Android app
1. On the project overview, click the **Android** icon ("Add app").
2. **Android package name:** `com.frostcoregames.shiftpay` (must be exactly this).
3. App nickname (optional): `ShiftPay Trucker`.
4. **Debug signing certificate SHA-1:** add the upload-key fingerprints below.
   - SHA-1: `53:F8:2F:67:BF:C3:EE:02:F1:F7:10:FC:F4:66:D9:D6:A3:6D:42:6A`
   - SHA-256: `A2:1D:85:08:B7:98:CF:BF:65:85:A3:61:AB:37:89:D2:32:F2:6D:B9:85:06:E6:D0:67:81:96:66:85:40:BA:E7`
   (Firestore and Analytics do not need the fingerprints, but adding them is harmless and useful if Firebase Auth/App Check is added later.)
5. **Important for Play:** if you publish through Google Play with Play App Signing, Google re-signs the app with a different key. In Play Console go to **Test and release > Setup > App signing**, copy the **App signing key certificate** SHA-1 and SHA-256, and add them too in Firebase (**Project settings > Your apps > Add fingerprint**).
6. Click **Download google-services.json**.

## 3. Put the file in the project and rebuild
1. Copy the file to `app/google-services.json` in the ShiftPay project (next to `app/build.gradle.kts`). The file is git-ignored, so it is not pushed to GitHub.
2. Build the release:
   ```
   ./gradlew assembleRelease bundleRelease
   ```
   The build detects the file, applies the Google services plugin and sets `BuildConfig.FIREBASE_CONFIGURED = true`.
3. Bump `versionCode` before uploading to Play.
4. Check: install the build, finish setup choosing **Yes, share anonymous stats**, then look in Firebase console > **Firestore Database** for `driver_profiles`.

## 4. Create the Firestore database
1. Firebase console > **Build > Firestore Database** > **Create database**.
2. Choose a location close to your users (e.g. `europe-west3` Frankfurt or `eur3`).
3. Start in **production mode**.
4. Open the **Rules** tab and paste:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    // Anonymous, opt-in stats. Anyone can create/update a document under a random ID,
    // nobody can read or list them from the app. Only you read them in the console.
    match /driver_profiles/{id} {
      allow create, update: if request.resource.data.anonId == id
        && request.resource.data.keys().hasOnly(['type','anonId','appVersion','mode','region','country','language','ageRange','payMode','distanceUnit','ruleSet','currency','updatedAt']);
      allow delete: if true;   // lets users delete their data when they withdraw consent
      allow read: if false;
    }
    match /weekly_stats/{id} {
      allow create, update: if id.matches(request.resource.data.anonId + '_.*')
        && request.resource.data.keys().hasOnly(['type','anonId','week','appVersion','mode','region','country','language','ageRange','payMode','distanceUnit','ruleSet','currency','kmBucket','drivingHoursBucket','earningsBucket','tripCountBucket']);
      allow delete: if true;
      allow read: if false;
    }
  }
}
```

Notes:
- The app writes to two collections: `driver_profiles/{anonymousId}` and `weekly_stats/{anonymousId}_{week}` (week like `2026-W52`).
- `allow delete: if true` lets a user delete their own anonymous documents when they turn sharing off. Someone who knows an ID could delete that one document; the IDs are random, so this risk is small. For stronger protection, enable **Firebase App Check** later.
- Analytics events sent: `shiftpay_profile` and `shiftpay_weekly`, with the same fields except the anonymous ID. Analytics collection stays **off until the user agrees** (the manifest disables it by default, and advertising-ID collection is disabled).

## 5. Where to see the data
- Firestore: Firebase console > Firestore Database > Data, collections `driver_profiles` and `weekly_stats`. Export to BigQuery or download if needed.
- Analytics: Firebase console > Analytics > Events.
- Google Analytics for Firebase and AdMob are separate; linking them is optional.

## 6. Privacy and Play Console
- Publish the updated privacy policy (see `PRIVACY_POLICY.md`) at a public URL and add it in Play Console.
- Update the **Data safety** form (see the list in the v1.1 report / below).

Data safety changes when Firebase stats are enabled:
| Data type | Collected | Shared | Optional | Purpose |
|---|---|---|---|---|
| App activity > Other user-generated content / App interactions (profile choices, weekly stat buckets) | Yes, only if user opts in | No | Yes | Analytics |
| App info and performance (nothing extra beyond what AdMob/Firebase SDKs collect automatically) | see below | | | |
| Device or other IDs (random anonymous ID generated by the app) | Yes, only if user opts in | No | Yes | Analytics |
| Personal info (age range = "Other info"? use the closest category; no name/email) | Age range only, opt-in | No | Yes | Analytics |
Also declare: data is encrypted in transit (yes); users can request deletion (yes, in-app switch).
Firebase Analytics by default collects some device/app info automatically (e.g. app version, device model, country estimated from IP). Declare **Device or other IDs** and **App info and performance > Diagnostics/Other** if Google's Firebase disclosure lists them: https://firebase.google.com/support/privacy#data_collection
