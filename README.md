# Zana

A full-stack agricultural learning and advisory **MVP** with a responsive public site, a role-aware portal, REST API, and PostgreSQL or local SQLite persistence. The repository began with the included Material 3 reference document. **This is not yet ready for sensitive real-world data or public production use:** the security, editorial, accessibility and deployment work listed below remains necessary.

## Branding and existing deployments

Zana means tools, equipment or resources in Kiswahili. The supplied Zana logo appears in the web header and footer and in the Android app; the launcher icon and favicon are derived from its leaf and wireless motif. Payment-network logos are illustrative, not payment-method buttons or proof of availability. DPO and the merchant account determine available methods; DPO integration still requires real sandbox verification. Confirm permission to use third-party trademarks before public deployment.

The public name changed, but existing Android application ID, stored preference names, demo email addresses, database filenames and API routes remain unchanged to preserve compatibility. Existing database content and administrator-saved website overrides are not rewritten: review them for the old name and update them in the portal. Brand-related catalog keys change with their source text; review and reapply any affected overrides after upgrading. New demo databases use the updated seed text; existing records require manual review.

## Android app

A separate early-stage Android Studio project is in [`android/`](android/README.md). It provides Material 3 onboarding and native screens connected to the platform API. It needs an official HTTPS deployment and has not yet been built or tested on a device; some features are not yet implemented natively. See the Android README for setup and limitations.

## Requirements and local test

- Node.js **22.13 or newer** and npm. SQLite support uses Node's experimental `node:sqlite` API.
- PostgreSQL for a PostgreSQL deployment (SQLite is used when `DATABASE_URL` is absent).
- A real SMTP service and public HTTPS domain for email password recovery.

```sh
npm ci
npm run dev
```

Open the Vite URL printed in the terminal. The development frontend proxies `/api` to the backend. Local SQLite data and uploads are in `data/` and excluded from Git. Seven local demo accounts are seeded on an empty development database: `farmer`, `agent`, `expert`, `researcher`, `trainer`, `admin`, and `superadmin`, each at `<role>@demo.uganilink.local`, password `DemoPass123!`. Demo profiles cannot be verified or receive requests, and demonstration programmes cannot accept registrations. Seed data is not operational data. The photographs supplied with the project are AI-generated illustrations, not documentary evidence.

Set `DEMO_MODE=false` before `npm run dev` to avoid seeding. Production mode never seeds demo records. Existing demo databases are **not automatically cleaned** when changing modes: use a separate, empty production database. PostgreSQL support does not automatically migrate data from an existing SQLite database.

## What is implemented

- Public pages and searchable learning, training, expert, research, resources and news records.
- Farmer registration, login/logout, database-backed expiring HttpOnly sessions, server-side roles, security headers, basic origin checks and in-process rate limits on authentication/recovery routes.
- Password recovery via SMTP: random, hashed, single-use tokens expire after 30 minutes; successful resets revoke existing sessions. Recovery is unavailable unless SMTP and `APP_URL` are configured.
- Farmers can submit a professional expert application. Administrators can review the submitted details and verify or revoke the profile. Verification promotes a farmer to the expert role; changing professional details requires re-verification. This is an administrative workflow, **not independent proof of credentials**. Administrators must verify credentials outside the platform before approval.
- JPEG, PNG and PDF uploads, up to 5 MB, by administrators, trainers and researchers. Files are stored on a local persistent filesystem under random names. Type signatures are checked; PDFs are delivered as downloads; draft files are restricted to their uploader and administrators until published. Uploading is available when creating learning records and for the homepage hero image.
- Admin content draft/review/publish/archive workflow and editing of titles, descriptions, category, crop, language, format, images and attachments; superadmin role management; expert question and response flow; actual database counts, with demo counts clearly labelled.
- Portal editor for structured homepage and page-introduction fields, selected images, project background and a generated catalog of fixed UI text and static link targets. English and Kiswahili values can be edited independently; changes publish immediately. The catalog includes shared text/link overrides and separate overrides for many individual static occurrences, with file and source location shown for context. Individual overrides take precedence over shared legacy overrides. Occurrence keys depend on source file, text and occurrence order: changing or reordering repeated text can invalidate or reassign them, so review/reapply overrides after rebuilding. Navigation destinations can also be changed. **Dynamic expressions, user-generated content, some image/link targets, page layout and every possible page element are not editable through this catalog.** Only local paths and HTTPS URLs are allowed for editable destinations.
- English/Kiswahili language choice is saved locally. Catalogued fixed interface strings and many common server errors have curated Kiswahili translations; administrators may override them in the portal. Course authors can supply Kiswahili course and lesson text. **Optional automatic English-to-Kiswahili translation** is available for missing course details, section titles, lesson text, quiz questions/options and resource titles/descriptions when a compatible provider is configured. Other user-authored material, dynamic text, captions, private messages and existing records are not automatically translated. In the website editor administrators can request a translation suggestion in either direction for one text field; it is not published until they review and save it. Agricultural translations require qualified human review.

## Courses and instructor workflow

The new learning module is independent of Udemy and supports free courses and an initial DPO Pay integration for paid courses. Sign in as a trainer, researcher or administrator and open **Dashboard → Instructor dashboard**. Create a course draft, fill in its landing page, objectives and intended learners, then create curriculum sections and lessons. Edit each lesson to add article text, an MP4 video and an optional downloadable PDF or image. Upload progress is shown. The bulk uploader accepts up to 10 files sequentially, then instructors can assign uploaded items to lessons. Lesson editors also allow multiple-choice quiz questions and upload of English or Kiswahili WebVTT captions. Learners may submit answers for a server-calculated score and use the video caption tracks. Authors supply and review captions; they are not generated automatically. Add Kiswahili course details, section titles, lesson text and quiz text manually, or configure the optional translation service described below. Edit each generated section title and quiz question to review and confirm the translation before submitting. If a translation is missing, learners see the original text.

Submit the draft for review once it has a description, objectives, audience and at least one lesson with article or video content. An administrator can approve it from the instructor dashboard. Published courses appear at `/courses`; signed-in users can enroll in free courses or, when configured, pay for access to paid courses and mark lessons complete. Owners and administrators can preview drafts. Returning a course to draft removes it from the public catalog until it is reviewed and published again. Demo mode seeds one clearly labelled sample course; it is illustrative, not a verified agricultural lesson.

Video uploads use streamed disk storage and are limited to 100 MB by default (`MAX_VIDEO_MB` can change this, capped at 250 MB). JPEG, PNG and PDF attachments remain limited to 5 MB. Video files use basic MP4 signature checks and authenticated range delivery for enrolled learners; no malware scan, transcoding, adaptive streaming, caption generation or accessibility review is provided. Configure matching proxy request-size limits, sufficient storage and backups before testing larger files. Ordering/deletion tools for courses and lessons, assignments, automatic caption generation, certificates, course cover images, instructor payouts, learner messaging and full instructor analytics are not implemented. User-uploaded files and agricultural guidance require moderation and independent security and subject-matter review.

The About page includes project background based on the abstract supplied by the project owner. Its reported study and acceptance figures are attributed to that abstract, not presented as verified website usage statistics or proof of an institutional partnership.

## DPO Pay course payments (requires further testing before launch)

Course authors can set whole-TZS prices in a draft: a one-time purchase, 30-day access, both options, or zero for both to keep a course free. Prices are saved and reviewed with the course; the server—not the browser—selects the amount. Demo courses cannot be sold. Existing free enrollments remain valid if a course is later made paid. The 30-day period starts when a successful payment is verified. Subscriptions **do not renew or charge automatically**: after expiry the learner must make a new payment. Early renewal and stacked subscription periods are not supported.

Obtain your own DPO Pay merchant account, `CompanyToken`, and approved numeric `ServiceType`. Set `DPO_COMPANY_TOKEN`, `DPO_SERVICE_TYPE`, and the public HTTPS origin `APP_URL` in protected environment variables. Without all three, checkout is disabled. The server calls DPO's v6 API, then sends the learner to DPO's hosted payment page; it does not collect card or mobile-money credentials. Verify actual TZS, mobile-money operator and account eligibility with DPO. This integration has **only been tested with a simulated provider**, not a DPO sandbox or live account. Do not enable real payments until DPO has confirmed the API fields, hosted payment URL, reference lookup, transaction amounts/currency, status codes, service type, fees and end-to-end test results for your account. Confirmation of payment methods, settlement, tax, consumer/refund policy and a security review are essential before launch.

A browser return is not proof of payment. The server verifies its stored token (or unique merchant reference when token creation has an ambiguous failure), checks the paid result and exact TZS amount/currency, then atomically marks the order paid; repeated verification does not extend access. Purchases are tied to the signed-in account. The learner can check or resume a pending order from **My learning**. Pending orders block another purchase of the same course. In the event of a provider timeout, an order may remain pending without a resumable token; ask an administrator to investigate with DPO rather than retry blindly. Declined, expired or cancelled responses close an order; pending/unknown responses do not grant access.

There is no webhook or scheduled reconciliation. Administrators must regularly reconcile unresolved orders even if the learner never returns: authenticated admin `GET /api/payments/admin/orders` lists up to 200 pending orders, and `POST /api/payments/admin/orders/:ref/verify` checks one against DPO. The provider's BackURL is treated only as a browser return, not trusted as a webhook. Reconciliation of older closed orders requires the order reference from protected records and provider review. Refunds, chargebacks, revocation, financial reporting, receipts, payouts, recurring billing, and an admin payment UI are not implemented. A paid entitlement is not automatically revoked on refund or chargeback. Operators need a safe reconciliation/revocation process, support procedure and appropriate financial controls before accepting money. Do not manually alter payment records without an audited operational procedure.

## Optional automatic translation

Set `TRANSLATE_URL` to the **HTTPS** `/translate` endpoint of a trusted LibreTranslate-compatible service, and optionally `TRANSLATE_API_KEY`. When configured, saving English course landing-page details, section titles, lessons, quiz questions/options, or resource titles/descriptions sends missing fields to that service and fills their Kiswahili counterparts. Existing human-entered translations are never replaced automatically. No service is bundled and no automatic translation occurs without configuration; if it fails, the original is saved with a warning. Clear a Kiswahili field and save to request a fresh translation. Website-editor translation suggestions support both English-to-Kiswahili and Kiswahili-to-English for individual text fields; they are not published until an administrator saves them. Course and resource auto-fill is English-to-Kiswahili only. This feature does **not** automatically translate captions, private advice, documents, user profiles or arbitrary dynamic page content. It does not process existing records in bulk.

Configuring this endpoint authorizes sending public course, section, quiz and resource **draft text** to that provider. Website-editor suggestions also send the selected field’s saved source-language text. Do not request translation of confidential information. Assess provider location, privacy, data retention and cost before enabling it, and do not put confidential information in such fields. Machine translations can be inaccurate, especially for agricultural or safety guidance. The owner must review them and tick the review confirmation on the course, section, lesson, quiz question or content editor before submitting for review or publishing. Changes to an English source with an unchanged translation also require renewed review. This is an application workflow, not independent certification.

## PostgreSQL and administrator setup

Create a UTF-8 PostgreSQL database and a dedicated least-privileged application user. Provide `DATABASE_URL` in your process environment; passwords containing URL-special characters must be percent-encoded. The application creates its tables and additive columns on startup. It does not import existing SQLite records. Test migrations and backups before upgrading an existing installation.

```sh
# Example only; use your own database, credentials and protected environment.
export DATABASE_URL='postgresql://uganilink:encoded-password@db-host:5432/uganilink'
ADMIN_EMAIL='admin@example.org' ADMIN_PASSWORD='a-unique-long-password' ADMIN_NAME='Administrator' node server/create-admin.js
```

The command creates a superadministrator and initializes the schema if needed. Passwords must be 12–72 bytes. For real credentials, use a secret manager or protected process environment rather than shell history. Remove bootstrap secrets afterwards. Public registration always creates a farmer, never a privileged account. A superadmin may manage other users' roles from the portal; superadmin accounts cannot be modified through that screen.

## SMTP password recovery

Provide `APP_URL` as the public HTTPS origin and set `SMTP_HOST`, `SMTP_PORT`, `SMTP_FROM`, and, when required, `SMTP_USER` and `SMTP_PASSWORD`. Set `SMTP_SECURE=true` for implicit TLS, commonly port 465; otherwise STARTTLS is required in production (commonly port 587). Configure an authenticated provider and test delivery to real mailboxes, including spam handling and sender-domain verification. Do not use an untrusted SMTP provider. If configuration is absent, the application reports recovery as unavailable and the UI explains this. `.env.example` documents environment names; the application does **not** automatically load `.env` files.

## Build and deployment preparation

```sh
npm ci
npm run build
NODE_ENV=production npm start
```

Production serves the built frontend and `/api` on port 3001 by default. A `Dockerfile` is included but has not been tested against every hosting provider. The server must have Node.js support or run the container; ordinary static/shared web hosting alone cannot run it. Point a purchased domain's DNS to your hosting provider, terminate HTTPS on a properly configured reverse proxy, and forward the original `Host` header to the application. Use secure persistent storage for `UPLOAD_DIR` and a managed PostgreSQL instance. If and only if there is exactly one trusted proxy in front of the application, set `TRUST_PROXY=1`; otherwise leave it unset and configure rate limiting at the edge. Limit direct network access to the app and database. Production cookies require HTTPS.

Before exposing the service, have an experienced operator perform an independent security review, vulnerability scan, load test, restore rehearsal and accessibility review; configure TLS, firewall, monitoring, abuse controls, SMTP, privacy/retention policy, real contact information, credential verification, editorial review and an incident-response plan. The in-process rate limiter is not shared between multiple servers and resets on restart. Uploaded files are not virus-scanned or re-encoded; deploy malware scanning and stronger content controls. Use a proper object-storage design before scaling to multiple instances. Email verification, MFA, session administration, CSRF tokens, detailed audit administration, comprehensive validation and other production safeguards remain incomplete. Do not present the app as fully secure or use it for real farmer data until these are addressed.

Back up PostgreSQL with a tested provider-managed backup or `pg_dump`, and separately back up the upload directory. Protect backups with encryption and access controls, document retention, and regularly test restoring the database and matching files into an isolated environment. Coordinate backups so references and files are consistent. There is no automated backup or disaster recovery in this repository.

## API overview

JSON responses and same-origin session cookies are used, except multipart upload. Main routes:

| Method | Route | Access |
|---|---|---|
| GET | `/api/health`, `/api/me`, `/api/content`, `/api/experts`, `/api/site-content?language=en` | Public |
| POST | `/api/register`, `/api/login`, `/api/forgot-password`, `/api/reset-password` | Public; rate limited |
| POST | `/api/logout`, `/api/registrations`, `/api/questions`, `/api/expert-application` | Signed in; profile submission limited to farmers/experts |
| GET | `/api/dashboard` | Signed in; role-scoped |
| POST | `/api/questions/:id/respond` | Assigned expert |
| POST | `/api/content`, `/api/media` | Admin, trainer or researcher; type restrictions apply |
| GET | `/api/media/:id` | Published files are public; draft files are restricted |
| PATCH | `/api/content/:id`, `/api/experts/:id` | Admin/superadmin |
| PUT | `/api/site-content` | Admin/superadmin; publishes immediately |
| POST | `/api/site-content/translate` | Admin/superadmin; returns an unpublished translation suggestion |
| PATCH | `/api/users/:id/role` | Superadmin |
| GET | `/api/lms/courses`, `/api/lms/courses/:id` | Published courses are public; drafts are limited to their owner and administrators |
| GET | `/api/lms/mine`, `/api/lms/enrolled` | Instructors/admins or enrolled learners |
| POST/PATCH | `/api/lms/courses`, `/api/lms/courses/:id`, `/api/lms/courses/:id/sections`, `/api/lms/courses/:id/lessons/:lessonId` | Owner/admin; edits require draft status |
| POST | `/api/lms/courses/:id/status`, `/api/lms/courses/:id/enroll`, `/api/lms/courses/:id/lessons/:lessonId/complete` | Role- and enrollment-scoped |
| GET/POST | `/api/payments/availability`, `/api/payments/orders`, `/api/payments/checkout`, `/api/payments/orders/:ref/verify`, `/api/payments/orders/:ref/resume` | Availability public; orders and checkout signed in and owner-scoped |
| GET/POST | `/api/payments/admin/orders`, `/api/payments/admin/orders/:ref/verify` | Admin/superadmin reconciliation |
| POST | `/api/course-media` | Instructor/admin MP4 upload |

## Tests

`npm test` exercises SQLite-backed authentication, authorization, expert applications, CMS, course authoring, enrollment and simulated payment verification, uploads, localization catalog and SMTP recovery using an isolated local SMTP test server. `npm run build` verifies the frontend build. The same integration tests can run against a **new disposable PostgreSQL database** by supplying `DATABASE_URL` to `npm test`; tests create and alter records and must never use a real database. The test suite was also run against PostgreSQL 17 locally. Manually check desktop/mobile navigation, each editable field, email delivery, upload limits and download permissions, role boundaries and your specific hosting setup.

## Remaining product work

Complete website editing, verified full English/Kiswahili localization, automatic translation of all content, email verification, image/video processing, object storage, expert evidence and private crop-photo uploads, appointment scheduling, training dates/capacity, full content and user management, geography administration, analytics exports/charts, feedback management, pagination, comprehensive CMS workflows/version history, automated backups, accessibility and security hardening remain unfinished. Existing research and learning records are short metadata descriptions, not complete educational documents. Some role dashboards have only shared navigation. No real contact information, verified experts or agricultural partners are provided. Review agricultural materials with qualified professionals before publication.
