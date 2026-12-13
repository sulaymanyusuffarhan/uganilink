# UganiLink Android (early hybrid app)

This is a **separate Android Studio project**. It uses Kotlin, Jetpack Compose and Material 3 for its English/Kiswahili first-time walkthrough, server setup, settings and navigation. The four main destinations lead to the existing responsive UganiLink website **inside a WebView**. Courses and quizzes, accounts, learning materials, expert directory, instructor/admin tools and other platform workflows are web functionality, not independently implemented native screens. Server-side permissions and existing website limitations still apply. Internet access is required; there is no offline mode, native push notification service, speech support or automatic caption generation.

This is an early implementation, **not a production-ready or device-verified release**. No approved brand logo was provided; the launcher graphic is a provisional generic leaf. Do not publish or use with sensitive data until the Android build, UX, security and accessibility checks below have been completed.

## Build and run

1. Install a current Android Studio, Android SDK Platform 35, build tools, and JDK 17. Open the `android/` directory, not the repository root. Gradle 8.10.2 downloads using the included wrapper and checksum. Dependencies require Google Maven, Maven Central and the Gradle distribution host.
2. Sync the Gradle project; run the `app` configuration on an emulator or a physical device (Android 8.0/API 26 or later). Alternatively:

   ```sh
   cd android
   ./gradlew testDebugUnitTest assembleDebug
   ```

   The debug APK should be generated at `app/build/outputs/apk/debug/app-debug.apk`. Release builds require a separately configured signing key; never commit it. This repository does not contain a built or signed APK.
3. Choose a language and complete or skip the walkthrough. Enter the **official public HTTPS origin** of your UganiLink deployment, e.g. `https://your-domain.example` (no path, username, query or fragment). This address is not provided or invented by the app. The app stores the choice in app-private preferences, and website authentication uses WebView's cookies. Only connect to an address you trust.

For local emulator development only: run `npm run dev` from the web repository root and enter `http://10.0.2.2:5173`. Debug network security permits cleartext only to that emulator-host alias; a release build rejects all HTTP origins and does not include this exception. `10.0.2.2` does not work as a physical-device address. For a physical device use a trusted HTTPS deployment, not a cleartext LAN server. Production website cookies require HTTPS and `APP_URL` must match the public website origin for account recovery and payments.

## How the integration works

- JavaScript and DOM storage are enabled for the existing SPA; no JavaScript-to-native bridge is exposed. The WebView permits document-provider access for explicitly selected uploads, blocks local file URLs and mixed content, rejects invalid TLS certificates, and does not accept third-party cookies. The top-level website origin is validated; external links open in the user's browser or a suitable app. A user can change the trusted origin in Settings. This setting must be treated as security-sensitive.
- Uploads use the Android document picker for image, PDF, MP4 and text/VTT files; device camera capture is not implemented. Download links on the trusted origin use the system save dialog and an authenticated same-origin HTTP request with redirects disabled. A download is limited to 250 MB and an interrupted or failed transfer is removed where the document provider supports deletion. Download behaviour must be tested on supported devices and providers.
- DPO checkout opens in the external browser, so the app and browser do not share an authenticated website session. After completing checkout, return to **My learning** in the app and check the order. Payment availability, reconciliation and other limitations remain those in the root README; this Android project does not make DPO production-ready.
- The native language selection sets the website language when a page loads; the website's own language selector can change it in the meantime. Not all dynamic website content is translated. Changing a server does not automatically delete the old site's cookies; clear the app's data if you need to remove all locally stored website data.
- The Android Back button navigates WebView history or closes a full-screen video. Main navigation reloads the destination from the connected website. There are no Android deep links or push notifications.

## Validation before release

The local implementation environment lacked the Android SDK and access to the Gradle distribution host and Google Maven, so **Gradle compilation, emulator/device tests and a signed release have not been performed**. An isolated JDK and Kotlin compiler were used to run a small origin-validation smoke test; the Android app itself was not compiled. `python3 scripts/check_project.py` checks XML, resource parity and basic route/security configuration only; it cannot detect Kotlin, dependency, runtime or visual errors. Run the Gradle unit tests and test on real devices after installing the toolchain. Check first launch, skipped and replayed onboarding, both languages, large text/TalkBack, rotation, small and large screens, network loss/recovery, authentication/logout, role permissions, all portal links, uploads, video/full-screen/captions, downloads, DPO hand-off and reconciliation, Android back navigation, TLS errors, and browser-return flows. Have an independent security review before deployment.
