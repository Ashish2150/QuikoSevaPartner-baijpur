# QuikoSeva Partner (Android)

The service-provider app. It talks to the QuikoSeva backend (`../QuikoSevaBackend`); production code is bound to the backend; the in-memory repositories and `PartnerMockData` fixtures are used by unit tests only.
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

Not included: partner support/issue reporting screen, start-OTP flow, quotation enquiries (the Enquiries tab is empty
until a backend exists for it). See `../docs/STATUS.md`.

## Build and test

```bash
./gradlew :app:testDebugUnitTest        # 79 tests (JVM; MockWebServer for the network layer)
./gradlew :app:assembleDebug            # debug APK; talks to http://10.0.2.2:4000/api/v1/ by default
./gradlew :app:assembleRelease          # R8-minified, HTTPS-only, unsigned
```

Configuration (Gradle properties, never committed secrets):

| Property | Default | Meaning |
|---|---|---|
| `QUIKOSEVA_API_BASE_URL` | `http://10.0.2.2:4000/api/v1/` | Debug base URL (use `http://<LAN-IP>:4000/api/v1/` on a real device) |
| `QUIKOSEVA_PROD_API_BASE_URL` | `https://api.quikoseva.in/api/v1/` | Release base URL |
| `QUIKOSEVA_WEB_CLIENT_ID` | empty | OAuth *Web* client id from Firebase (needed for Google sign-in) |

`app/google-services.json` is the Firebase client config for package `com.quikoseva.quikosevapartner`. Google sign-in
needs your SHA-1 registered in Firebase first: see `../docs/FIREBASE.md`.
