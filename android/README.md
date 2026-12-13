# Zana Android (native app)

This is a **separate Android Studio project**. Its screens are native Kotlin/Jetpack Compose Material 3 screens and communicate directly with the Zana JSON API. It does **not** embed the Zana website or use a WebView. The English/Kiswahili walkthrough, service setup, navigation, settings and the following initial workflows are implemented:

- Sign in, farmer registration, sign out and password recovery (paste the emailed recovery link or token into the native reset screen).
- Browse and search published courses; view course details and lesson text; enroll in free courses; mark lessons complete; answer and submit multiple-choice quizzes.
- Browse the learning library, training, research, resources and news; register for non-demo training; save permitted attachments via the Android document picker.
- Browse expert profiles, send questions to verified non-demo experts, view questions/responses and registrations, submit expert applications and respond to assigned questions.
- View enrolled courses, check payment orders, and start or resume DPO hosted checkout. Verified access is determined by the server, never a browser redirect. Subscriptions require manual renewal.
- Play lesson MP4s in a native MediaPlayer using authenticated, bounded range requests, with play/pause, seek and basic synchronized English/Kiswahili WebVTT captions. Captions can also be read as transcripts, and permitted MP4s can be saved to a user-selected location.
- Instructors can create courses, edit bilingual course details and prices, add/edit sections and lessons, upload MP4/PDF/JPEG/PNG files and attach their returned IDs, edit WebVTT captions and create/edit/delete multiple-choice quiz questions. Drafts can be submitted for review; admins can publish reviewed courses or return them to draft. Translation-review controls do not bypass the server's checks.
- Administrators can edit and change status of existing content, verify non-demo expert profiles, and edit/reset known website content keys (the list shows saved overrides). Superadmins can change other users' roles. Review and role changes require confirmation; the server enforces permissions and workflow rules.

**This is not feature parity with the website and is not production-ready.** Native management does not include creation of general library content, all content fields and media, discovery/editing of every possible site key, automatic site translation suggestions, course/section/lesson deletion or reordering, analytics, push notifications or offline use. Some dynamic-content localization is missing. The server may return messages or user-authored text in its original language. Demo records are labelled, and verification and authorization remain server-enforced. The supplied Zana artwork is used for the logo and launcher icon. Payment network logos are illustrative only; availability depends on DPO and merchant configuration. Verify permission to use third-party marks before release. The Android application ID and preference storage retain their previous internal names for upgrade compatibility.

## Build and run

1. Install Android Studio, Android SDK Platform 35 and build tools, and JDK 17. Open the `android/` directory as a separate project. The included Gradle 8.10.2 wrapper uses a distribution checksum. Dependencies require Google Maven, Maven Central and the Gradle distribution host.
2. Sync the Gradle project; run `app` on an emulator or physical device (Android 8.0/API 26 or later). Alternatively:

   ```sh
   cd android
   ./gradlew testDebugUnitTest assembleDebug
   ```

   The debug APK should be generated at `app/build/outputs/apk/debug/app-debug.apk`. Release builds require a separately configured signing key; never commit it. This repository does not contain a built or signed APK.
3. Complete or skip the walkthrough and enter the **official HTTPS service origin** provided by the operator, e.g. `https://your-domain.example` (no path, username, query or fragment). The app does not ship a real service address. Only sign in to an origin you trust. It must expose this repository’s `/api` routes, and the deployment must use the same trusted origin for recovery links.

For local emulator development only: run `npm run dev` in the web repository root, and enter `http://10.0.2.2:3001` for direct access to the development API. Debug network security permits cleartext only to that emulator-host alias; release builds reject HTTP and do not include the exception. `10.0.2.2` does not work as a physical-device address. A physical device requires a trusted HTTPS deployment.

## Security and limitations

- Authentication uses the existing server-issued session cookie, held **only in app memory** and scoped to the selected origin. It is not saved in preferences or sent to DPO. Activity recreation or process termination can require signing in again; server sessions may remain valid until expiry if logout did not reach the server. Changing the origin creates a separate session. No passwords are persisted by the native app.
- HTTP API and protected-media requests use normal Android TLS validation, disallow redirects and never attach cookies to a different origin. Playback uses range requests and requires a server/proxy that supports HTTP byte ranges. The player pauses when the app stops and releases resources when the screen is disposed; audio focus, interruptions, playback formats, WebVTT styling/cue edge cases and lifecycle behavior need device testing. The simple captions parser does not support all WebVTT features. There is no offline playback or download protection.
- File selection uses the Android document picker. Uploads are streamed and capped by the app at 250 MB for MP4 or 5 MB for resources; the server may impose a lower MP4 limit (100 MB by default). Uploading alone does not attach a file: enter the returned ID in the lesson and save. Server-side media validation is basic and no malware scanning/transcoding is provided. Downloads use a 250 MB transfer limit; interrupted files are removed where the document provider allows it. Saved files may be visible to others who use the device.
- DPO is an external payment provider and **must** open in a browser; the app opens only its validated hosted-checkout host. DPO may return to the configured website in that browser. Close the browser, return to the native app and use **My learning → Check payment**. The app and browser do not share a login. DPO integration remains unverified with a real sandbox account, lacks automatic reconciliation/refund handling and must not accept real money yet.
- Password recovery requires configured SMTP. The email contains a web-style link; copy and paste it into the native reset screen rather than opening the website. The app accepts either its own service-origin recovery URL or the 64-character token.
- The app uses a provisional UI, has no Android deep links, and does not implement every web/portal capability. Native Kiswahili interface copy is provided, but server-side errors, captions, expert content and untranslated course content may appear in the original language.

## Validation before release

The local environment lacked the Android SDK and access to the Gradle distribution host and Google Maven, so **Gradle compilation, Android unit tests, emulator/device tests and release signing have not been performed**. No APK was generated. `python3 scripts/check_project.py` checks XML, resource parity, native-only imports and basic API-route configuration; it cannot detect Kotlin/Compose type errors, dependency or runtime problems. Kotlin syntax was parsed, and standalone JVM smoke tests exercised origin validation, sign-in, protected media, bounded video-range reads, multipart upload and redirect denial against local servers. These are not Android tests and do not compile the Compose screens or exercise MediaPlayer.

Before shipping, build and run the Gradle tests and validate first-run/skip/replay, rotation and backgrounding, both languages, TalkBack and large text, low connectivity, account recovery, role permissions, course creation/edit/review/publish, translation review, quiz/caption authoring, admin permissions and confirmation flows, document-provider uploads/downloads, video ranges, seeking, captions, audio interruptions, backgrounding and rotation, DPO checkout and server-side reconciliation, logout, TLS failures and multiple screen sizes. Independently review security, privacy, accessibility and agricultural content before use with real data.
