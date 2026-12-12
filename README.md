# UganiLink Tanzania

A full-stack **MVP**, built from an empty repository and informed by the included Material 3 reference. It combines a responsive editorial public site with a same-origin REST API, persistent SQLite data and a role-aware portal. It is **not yet production-ready** or the complete platform described in the project brief; see limitations below.

## Run locally

Requires Node.js 22.13 or newer and npm.

```sh
npm install
npm run dev
```

Open the Vite URL printed in the terminal. Vite proxies `/api` to the local Express service; the browser never needs a localhost backend URL. Demo data is seeded only in development when the content table is empty. The database is created in `data/uganilink.db` and is excluded from Git. To start with an empty database use `DEMO_MODE=false npm run dev`. To reset local demo data, stop the app and remove the database files in `data/`.

Seven **local demonstration accounts** are seeded: `farmer`, `agent`, `expert`, `researcher`, `trainer`, `admin` and `superadmin`, each at `<role>@demo.uganilink.local`, with password `DemoPass123!`. Never use these credentials or demo data in a real deployment. Demo profiles cannot be verified or receive advisory requests, and demo programmes cannot accept registrations. All homepage photographs are AI-generated illustrative images, not documentary evidence of actual Tanzanian people or programmes.

## Build and start

```sh
npm run build
NODE_ENV=production PORT=3001 npm start
```

Production mode serves the built SPA and API on one port, uses secure cookies, and disables demo seeding. Terminate HTTPS at a trusted reverse proxy. Set `DB_PATH` to persistent storage with restricted filesystem permissions. Copy `.env.example` as a reference; environment variables must be provided by your process manager (the application does not automatically load `.env`). For a new empty production database, start the server once to create the schema, then stop it and create the first super administrator:

```sh
ADMIN_EMAIL='admin@example.org' ADMIN_PASSWORD='a-unique-long-password' ADMIN_NAME='Administrator' node server/create-admin.js
```

Use a secret manager or protected process environment instead of shell history for real credentials. The setup command fails if that email already exists. Remove setup secrets afterwards. Do not expose this MVP to real user data until the security and infrastructure work below is completed.

## Current functionality

- Public home, about, learning, training, experts, research, resources, news and contact pages, responsive navigation and search/filtering of seeded resources.
- Password-hashed farmer registration, login/logout, expiring database-backed HttpOnly sessions, protected dashboard API, server-side roles. Public registration always creates a farmer; it cannot select privileged roles.
- Admin/superadmin content workflow (draft, review, published, archived), expert verification controls for non-demo profiles, live database counts; trainer/researcher draft creation; farmer training registration for non-demo published programmes; expert-specific question inbox and response endpoint. Question submission requires a non-demo verified expert.
- SQLite tables: `users`, `sessions`, `content`, `experts`, `registrations`, `questions`, `audit`. Foreign keys are enabled. Counts in demo mode include seeded records and are labelled accordingly.
- The language switch currently translates **only selected homepage text**, not the full application. Content filters include English and Kiswahili; demo records are illustrative, not translated instructional materials.

## API overview

All API responses are JSON. Mutations use JSON request bodies and the session cookie. Errors use `{ "error": "..." }`. `/api/me` provides the current account. Main endpoints:

| Method | Route | Access |
|---|---|---|
| GET | `/api/health`, `/api/me` | Public |
| POST | `/api/register`, `/api/login` | Public |
| POST | `/api/logout` | Signed in |
| GET | `/api/content?type=&q=&category=&crop=&language=&format=` | Public, published only |
| GET | `/api/experts?q=&region=` | Public |
| GET | `/api/dashboard` | Signed in; output scoped by role |
| POST | `/api/registrations`, `/api/questions` | Signed in; expert must be verified and non-demo |
| POST | `/api/questions/:id/respond` | Assigned expert only |
| POST | `/api/content` | Administrator, trainer or researcher; role-specific types; always creates draft |
| PATCH | `/api/content/:id` | Administrator; body `{ "status": "draft|review|published|archived" }` |
| PATCH | `/api/experts/:id` | Administrator; body `{ "verified": true }`; demo profiles excluded |

## Testing

Run `npm test` for API integration tests and `npm run build` for the frontend build. Manual checklist: check desktop and narrow mobile navigation, search and each filter, registration validation, farmer and admin sign-in, admin-only workflow, demo verification/registration restrictions, dashboard sign-out, empty/error states, and keyboard focus.

## Important limitations and deployment work

This is a foundation, not a completed government-ready platform. SQLite and local sessions are suitable for a single-node demonstration, not the requested scalable PostgreSQL/object-storage architecture. Migration, backups and recovery, configurable Tanzania geography, file/media uploads and secure object storage, email verification and password reset, rate limiting, anti-CSRF hardening, robust audit retention, security review, operational monitoring, data protection policy and accessibility testing are still needed before real deployment. There is no expert onboarding/profile management, credential review evidence, consultation scheduling, programme dates/capacity management, editing/deleting content, user/role administration, CMS pages, analytics exports/charts, mobile API token scheme, complete translations or upload-progress implementation. Training/research/learning records are currently short metadata descriptions, not complete courses or publication files. Some dashboard roles have only shared navigation. No verified expert or real contact channel is included. Production deployments need real administrators, content, expert verification procedures, operational data and integrations. Validate all agricultural guidance with qualified professionals before publication.
