# QuikoSeva Partner (Android)

The partner app uses the QuikoSeva backend for sign-in, bookings, services and settings.
In-memory repositories live exclusively in `app/src/test`. Booking tests create their own cases.
Kotlin, Jetpack Compose, Hilt, Retrofit/OkHttp + kotlinx.serialization, Firebase Auth/FCM, DataStore + Android Keystore.

## What it does

* **Sign-in:** Google (Credential Manager → Firebase → `POST /auth/partner/google`). Only e-mails an administrator added
  to the allow-list can sign in; others see "not authorised".
* **Bookings:** requests offered to this partner, accept/reject (the server decides who wins), status updates
  (`on the way → arrived → in progress → completed`), history. The customer's phone/full address appear only once the
  partner has accepted.
* **Services/Categories/Availability/Profile:** managed through `/partner/*` endpoints; images are uploaded to the backend.
* **Push:** FCM token registered after sign-in and on rotation; notification taps open the booking; the list refreshes
  when a push arrives or the app resumes.
* **Notifications:** Profile → Notifications shows the server-stored history with read/unread.
* Session handling: encrypted token storage, silent refresh, sign-out on a revoked session, clear offline/error states.

The app does not include support tickets, start-code entry or quotation enquiries.

## Build and test

```bash
./gradlew :app:testDebugUnitTest        # JVM tests including network tests
./gradlew :app:assembleDebug            # debug APK
./gradlew :app:assembleRelease          # R8-minified, HTTPS-only, unsigned
```

Configuration (Gradle properties, never committed secrets):

| Property | Default | Meaning |
|---|---|---|
| `QUIKOSEVA_API_ORIGIN` | `https://quikoseva.quiko.cloud` | Debug HTTPS origin without a path |
| `QUIKOSEVA_WEB_CLIENT_ID` | Configured in app/build.gradle.kts | OAuth web client ID for Google sign-in |

Release builds use `https://quikoseva.quiko.cloud/api/v1/`.

`app/google-services.json` is the Firebase client config for package `com.quikoseva.quikosevapartner`. Google sign-in
needs your SHA-1 registered in Firebase first: see `../docs/FIREBASE.md`.
