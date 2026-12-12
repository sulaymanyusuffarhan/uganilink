# UganiLink Tanzania

A full-stack agricultural learning and advisory **MVP** with a responsive public site, a role-aware portal, REST API, and PostgreSQL or local SQLite persistence. The repository began with the included Material 3 reference document. **This is not yet ready for sensitive real-world data or public production use:** the security, editorial, accessibility and deployment work listed below remains necessary.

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
- Admin content draft/review/publish/archive workflow and title/description editing; superadmin role management; expert question and response flow; actual database counts, with demo counts clearly labelled.
- Portal website editor for navigation labels, homepage hero text and image, each public page's headline and description, and two footer text fields. English and Kiswahili values are edited separately and changes publish immediately. **Other static sections, links, layouts, images and UI strings are not yet editable in the portal.**
- English/Kiswahili language choice is saved locally and translates the managed fields above. The rest of the interface, operational messages, and demo content are **not fully translated**.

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
| PATCH | `/api/users/:id/role` | Superadmin |

## Tests

`npm test` exercises SQLite-backed authentication, authorization, expert applications, CMS, uploads and SMTP recovery using an isolated local SMTP test server. `npm run build` verifies the frontend build. The same integration tests can run against a **new disposable PostgreSQL database** by supplying `DATABASE_URL` to `npm test`; tests create and alter records and must never use a real database. The test suite was also run against PostgreSQL 17 locally. Manually check desktop/mobile navigation, each editable field, email delivery, upload limits and download permissions, role boundaries and your specific hosting setup.

## Remaining product work

Full website editing, complete English/Kiswahili localization, content translations, email verification, image/video processing, video uploads, object storage, expert evidence and private crop-photo uploads, appointment scheduling, training dates/capacity, full content and user management, geography administration, analytics exports/charts, feedback management, pagination, comprehensive CMS workflows/version history, automated backups, accessibility and security hardening remain unfinished. Existing research and learning records are short metadata descriptions, not complete educational documents. Some role dashboards have only shared navigation. No real contact information, verified experts or agricultural partners are provided. Review agricultural materials with qualified professionals before publication.
