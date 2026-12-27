# Job Tracker — Frontend

React + TypeScript (Vite) frontend for the Job Application Tracker API in
the parent directory. It talks only to the real backend endpoints — there is
no mock data and no feature the API does not support.

> **Status:** v0.1, built 2026-12-27. TypeScript build and unit tests pass
> locally (see below). It has **not** been deployed anywhere yet, and it was
> not run end-to-end against a live backend during this build (no
> PostgreSQL/backend was running in the build environment) — the API shapes
> were taken directly from the backend controllers/DTOs. Run both halves
> locally as described below to use it.

## Pages

| Route | What it does | API used |
| --- | --- | --- |
| `/login`, `/register` | Log in / create account, stores the JWT | `POST /api/auth/login`, `POST /api/auth/register` |
| `/` | Dashboard: totals, pipeline bars, follow-ups due, reminders widget (counts, top suggested action, urgent items), recent applications | `GET /api/applications/stats`, `GET /api/applications`, `GET /api/applications/reminders` |
| `/applications` | List with debounced search (company/role), status filter, sort, page size, pagination, delete, CSV export, CSV import with dry-run preview dialog | `GET /api/applications`, `DELETE /api/applications/{id}`, `GET /api/applications/export.csv`, `POST /api/applications/import` |
| `/applications/new` | Create an application | `POST /api/applications` |
| `/applications/:id/edit` | Edit an application, with its status-history timeline below the form | `GET` + `PUT /api/applications/{id}`, `GET /api/applications/{id}/history` |
| `/board` | Pipeline board by status; drag a card or use its status menu (keyboard-friendly) | `GET /api/applications` (paged through), `PATCH /api/applications/{id}/status` |
| `/analytics` | Funnel + conversion, 8-week volume bars, top locations, salary medians, stale applications (pure CSS bars, no charts library) | `GET /api/applications/analytics` |
| `/applications/:id/prep` | Interview prep: checklist (standard seed, toggle, add/delete), question bank by category (behavioral/technical/company) with answer notes, confidence, practiced toggle, progress summary | `GET/POST/PUT/DELETE /api/applications/{id}/prep/...` |
| `/contacts` | Contacts & referrals: pipeline counts, follow-ups due, status/search filters, add/edit/delete, referral-status moves, optional application link | `GET/POST/PUT/PATCH/DELETE /api/contacts...` |
| `/reminders` | Reminders digest: suggested actions, overdue / due today / next 7 days, interview stage, stale — each item with its rule-based suggested action | `GET /api/applications/reminders` |
| `/follow-ups` | Due now, due in the next 14 days, and open applications with no follow-up date | Derived client-side from `GET /api/applications` — there is no follow-ups endpoint; the due rule matches the backend stats query (date reached, status not OFFER/REJECTED/WITHDRAWN) |

Every page has loading, empty and error states; backend validation errors
(`fieldErrors`) are shown next to the matching form fields.

## Auth handling

- The JWT from `AuthResponse` is kept in **sessionStorage** (cleared when
  the tab closes) together with the user profile and an expiry timestamp
  computed from `expiresInMs`. It is sent as `Authorization: Bearer …`.
- An expired token, or any `401` from the API, clears the session and
  returns you to the login page. There are no refresh tokens in the API
  yet, so an expired session means logging in again.
- The token is never logged or put in a URL.

## Run it locally

You need Node 20+ (built with Node 24) and the backend running first.

```bash
# 1. Backend (from the repo root) — API on http://localhost:8080
docker compose up --build
# …or: mvn spring-boot:run   (needs PostgreSQL; see ../README.md)

# 2. Frontend (this directory)
npm install
npm run dev        # http://localhost:5173
```

Vite proxies `/api` to `http://localhost:8080` in development, and the
backend's default `CORS_ALLOWED_ORIGINS` already includes
`http://localhost:5173`. To point at a different API origin, copy
`.env.example` to `.env` and set `VITE_API_BASE_URL` (and add this site's
origin to the backend's `CORS_ALLOWED_ORIGINS`).

## Scripts

```bash
npm run dev        # dev server with HMR on :5173
npm test           # Vitest: unit + component tests (jsdom + Testing Library)
npm run build      # tsc typecheck + production build into dist/
npm run preview    # serve the production build locally
```

Verified 2026-12-27: `npm install` clean, **52/52 tests passed**
(follow-up/salary formatting, API client token expiry + 401 handling,
board status menu incl. optimistic rollback, form validation incl.
backend `fieldErrors`, CSV import dialog dry-run preview flow, CSV
export/import API client, analytics page funnel/stale/empty/error,
status-history timeline render/empty/error + history API client,
reminders page groups/all-clear/error, reminders widget, reminders API client,
interview prep page render/filter/add/blank-validation/checklist-toggle/seed/error,
contacts page pipeline/due-badge/referral-move/add/filter/empty),
`npm run build` succeeded (JS ≈ 300 kB, ≈ 92 kB gzip).

## Notes / honest limits

- Salary is shown as a plain number because the API stores no currency.
- Board and follow-up views page through the list API at 100 per page;
  fine at personal scale, not a substitute for a dedicated endpoint.
- Analytics charts are pure CSS bars (no charts library); the funnel is
  computed from recorded status history, so rejected-after-interview
  applications count toward the stages they passed — applications created
  before history existed only have a backfilled starting entry, and the
  page shows the backend's honest-label note. The edit-page timeline says
  the same.
- Reminders are a digest only: suggested actions are fixed rule-based
  text from the backend, nothing is emailed or sent, and there is no
  interview-date field, so the interview-stage list shows stage, not
  schedule. The dashboard widget loads independently — a digest failure
  hides the widget instead of blanking the dashboard.
- CSV import is capped at 1,000 rows per file by the backend; duplicates
  (same company + role + applied date) are skipped, never overwritten.
- Accessibility: labelled controls, visible focus, skip link, 44px touch
  targets, `prefers-reduced-motion` and dark-mode support. The board's
  drag-and-drop always has the status-menu alternative.
