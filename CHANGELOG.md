# Changelog

Every update recorded: date, what, why, tests, next step.
Commit hash recorded after push.

## 2026-12-27 — Contacts & referrals (networking tracker)

- **What:** Backend `contact` package: owner-scoped contacts CRUD
  (`GET/POST/PUT/DELETE /api/contacts`, `?status=&search=` filters over
  name/company/title) optionally linked to one of the owner's
  applications (another user's application id → 404, never a link),
  referral pipeline `NOT_ASKED/ASKED/AGREED/REFERRED/DECLINED/
  NO_RESPONSE` with quick `PATCH /api/contacts/{id}/referral-status`
  (optionally stamping last-contacted/follow-up dates), summary counts
  per status, follow-ups due (date reached, settled REFERRED/DECLINED
  excluded) and linked count. Flyway `V5` adds `contacts` (deleting an
  application keeps the contact with the link set null; deleting the
  user cascades). Frontend: `/contacts` page + nav link — pipeline line,
  due badges, filters, add/edit/delete form with application picker,
  per-contact referral-status select.
- **Why:** Referral networking was happening on LinkedIn with no record
  of who was asked, who agreed, or who to follow up — the tracker knew
  applications but not the people behind referrals.
- **Honest label:** Referral status and dates are self-reported;
  nothing is sent to contacts by this app (stated in API note, README
  and on the page).
- **Tests:** Backend 77 → 90 by `@Test` count (8 service + 5 MockMvc:
  pipeline/due/linked aggregation, status+search filters, trim/default/
  link, cross-user application 404 with no save, missing-contact 404s,
  status-move date stamping, delete, due-rule units, validation field
  errors, unauthenticated rejection). `mvn` cannot run in the authoring
  sandbox (Maven Central egress blocked), so GitHub CI is the real
  backend check, including Flyway V5. Frontend **52/52 passed**
  (47 + 5 contacts page tests, actually run), `npm run build` succeeded
  (JS 315.56 kB / 95.47 kB gzip).
- **Next:** Confirm CI green; numbers refresh (90 backend + 52
  frontend) on portfolio/profile.

## 2026-12-27 — Interview prep (question bank + checklist per application)

- **What:** Backend `prep` package: `GET /api/applications/{id}/prep`
  summary (questions, per-category counts, practiced count, average
  confidence over rated questions only, checklist done/total, honest
  self-reported note) plus full CRUD — questions
  (`BEHAVIORAL`/`TECHNICAL`/`COMPANY`, answer notes, confidence 1–5,
  practiced flag) and checklist items (add/rename/toggle/delete, plus
  `POST .../prep/checklist/defaults` seeding a standard 7-item
  checklist idempotently by label). Flyway `V4` adds
  `interview_questions` + `prep_checklist_items`, both cascade-deleting
  with their application. Every lookup is owner-scoped through the
  parent application (other users' ids → 404). Frontend:
  `/applications/:id/prep` page (linked from the edit view) with
  progress line, checklist, category filter, question bank with
  practiced toggles, and add-question/item forms.
- **Why:** Interview-stage applications had nowhere to hold likely
  questions, answer notes or a prep checklist — the tracker knew the
  stage but couldn't help prepare for it.
- **Honest label:** Confidence and practiced flags are self-reported;
  nothing here measures skill or generates questions.
- **Tests:** Backend 65 → 77 by `@Test` count (8 service + 4 MockMvc:
  summary aggregation, null average when unrated, owner/cross-application
  404s with no writes, defaults/trimming, toggle both ways, idempotent
  seeding, append ordering, validation field errors). `mvn` cannot run
  in the authoring sandbox (Maven Central egress blocked), so GitHub CI
  is the real backend check, including Flyway V4. Frontend **47/47
  passed** (41 + 6 prep page tests, actually run), `npm run build`
  succeeded.
- **Next:** Confirm CI green; numbers refresh (77 backend + 47
  frontend) on portfolio/profile.

## 2026-12-27 — CI fix: lenient owner stub in service tests

- **What:** `JobApplicationServiceTest.setUp` now stubs the owner
  lookup with `lenient().when(...)` instead of strict `when(...)`.
- **Why:** CI failed with Mockito `UnnecessaryStubbingException`:
  the static `computeAnalytics`/`computeReminders` tests exercise pure
  computation and never resolve the authenticated owner, so the shared
  `setUp` stub was unused in those tests. No production code changed;
  the reminders increment (65 backend tests) is kept as-is.
- **Tests:** Backend still 65 by `@Test` count. `mvn` cannot run in
  the authoring sandbox (Maven Central egress blocked), so GitHub CI
  is the real check for this fix.
- **Next:** Confirm CI green on the fix commit before stacking more
  feature commits.

## 2026-12-27 — Reminders digest (backend endpoint + page + dashboard widget)

- **What:** Backend `GET /api/applications/reminders` (owner-scoped,
  computed from the owner's rows): follow-ups grouped **overdue / due
  today / due in the next 7 days** (open statuses only — closed never
  appear, same rule as stats), **stale** active applications (14+ days
  untouched, same rule as analytics), everything at **interview stage**,
  per-item and digest-level **rule-based suggested actions**, exact
  counts with lists capped at 20 per group, and an honest-label `note`.
  Frontend: `/reminders` page (nav link added) with suggested actions,
  all five groups, per-item actions, capped-list notice, loading/
  all-clear/error states; dashboard **Reminders widget** (counts, top
  suggested action, up to 3 urgent items, link to the digest) that loads
  independently so a digest failure hides the widget instead of blanking
  the dashboard; `api.reminders()` client.
- **Why:** Follow-ups, stale and interview stage lived on three
  different views; one digest answers "what needs attention today?"
  and is the payload an email job would send later.
- **Honest label:** Derived from stored follow-up dates, current status
  and `updatedAt` only. Suggested actions are fixed rule-based text
  (no AI, no external service) and **nothing is emailed or sent**.
  There is no interview-date field, so the interview-stage list shows
  stage, not schedule. The payload `note`, both READMEs and the page
  itself say so. Email sending remains roadmap.
- **Tests:** Frontend `npm test` **41/41 passed** (6 new: reminders page
  groups/actions/note, all-clear, error; widget counts/urgent/quiet;
  reminders API client with bearer token); `npm run build` succeeded
  (JS 299.57 kB / 92.03 kB gzip). Backend 6 new tests (59 → 65 by
  `@Test` count: due-window grouping + closed excluded + boundary +7/+8
  days, stale/interview with undated handling, all-clear, list cap with
  exact counts, owner scoping, controller digest JSON). `mvn` still
  cannot run in the build sandbox (Maven Central egress blocked;
  offline run fails on the uncached Spring Boot parent POM — retried
  this run) — GitHub CI is the real backend check; new DTO compiled
  standalone with javac, brace/paren balance clean on changed Java.
- **Next:** Confirm CI green (65 backend tests); email sending on top
  of this digest when approved; portfolio/profile numbers then need
  Job Tracker 65 backend + 41 frontend.

## 2026-12-27 — Status history (true funnel conversion)

- **What:** New `status_history` table (Flyway `V3`, FK cascade on
  application delete) recording every transition: creation (including CSV
  import, `from_status` null), `PATCH /{id}/status` moves, and `PUT` edits
  that change the status. No-op moves to the same status record nothing.
  `GET /api/applications/{id}/history` returns one application's
  transitions oldest first, owner-scoped (`404` for another user's id,
  same as every other endpoint). Analytics funnel upgraded to use recorded
  history: reached stages are the union of statuses ever held plus the
  current status, so rejected-after-interview now credits screening and
  interview. Frontend: status-history timeline under the edit form
  (loads independently; a history failure shows a note, editing still
  works), `applicationHistory` API client, `formatDateTime`.
- **Why:** The analytics changelog entry named this as the real fix for
  the snapshot funnel; conversion rates are only meaningful if stages
  passed before a rejection count.
- **Honest label:** `V3` backfills pre-existing applications with one
  entry at their `created_at` holding their status at migration time —
  intermediate transitions before `V3` were never recorded and are not
  invented, so rates including those rows remain a floor. The analytics
  `note`, the timeline hint, and both READMEs say so. Stage order still
  implies earlier stages for rows created directly at a later stage
  (e.g. CSV import at INTERVIEW counts as having passed screening).
- **Tests:** Frontend `npm test` **35/35 passed** (4 new: timeline
  render/empty/error, history API client); `npm run build` succeeded
  (JS 293.82 kB / 91.11 kB gzip). Backend 8 new tests (51 → 59 by
  `@Test` count: creation entry, transition vs no-op, update-only-on-change,
  history ordering + owner 404, funnel crediting stages before rejection,
  controller history JSON + 404). `mvn` still cannot run in the build
  sandbox (Maven Central egress blocked; offline run fails on the
  uncached Spring Boot parent POM) — GitHub CI is the real backend check,
  including Flyway `V3` against PostgreSQL; brace/paren balance checked
  on all changed Java files.
- **Next:** Confirm CI green (59 backend tests, `V3` migration);
  screenshots once frontend + backend run together; portfolio/profile
  numbers then need Job Tracker 59 backend + 35 frontend.

## 2026-12-27 — Analytics (funnel, weekly volume, stale)

- **What:** Backend `GET /api/applications/analytics` (owner-scoped,
  computed from the owner's rows): reached-stage funnel
  (applied → screening → interview → offer) with stage-to-stage and
  overall conversion rates (null when a denominator is 0), applications
  per ISO week for the last 8 weeks (Monday start, zero-filled), top 5
  locations (case-insensitive grouping), salary medians/span over rows
  that carry figures, and stale active applications (APPLIED/SCREENING/
  INTERVIEW with `updatedAt` 14+ days old — `updatedAt` already existed
  via `@PreUpdate`; list capped at 20, oldest first, with total count).
  Frontend: `/analytics` page (nav link added) with pure-CSS funnel/
  location bars, 8-week column chart with an aria-label summary, salary
  medians, and stale list linking to each application; loading/empty/
  error states like every page.
- **Why:** Stats counts say where things stand; analytics say whether the
  hunt is converting and which applications have gone quiet — the two
  questions a job seeker actually asks weekly.
- **Honest label:** The funnel is a snapshot from *current* statuses —
  there is no status-history table, so a rejected-after-interview
  application counts in the total but cannot be credited to the stages it
  passed. Rates are a floor, not true historical conversion; the API
  `note` field and the page both say so. A status-history table is the
  real fix and stays roadmap.
- **Tests:** Frontend `npm test` **31/31 passed** (4 new: funnel rates +
  snapshot note, stale list/edit link, empty state, error state);
  `npm run build` succeeded (JS 292.04 kB / 90.70 kB gzip). Backend 6 new
  tests (45 → 51 by `@Test` count: funnel arithmetic, weekly buckets +
  location grouping, salary medians + stale boundary at exactly 14 days,
  empty-store null rates, owner scoping, controller JSON). `mvn` still
  cannot run in the build sandbox (Maven Central egress blocked; offline
  run fails on the uncached Spring Boot parent POM) — GitHub CI is the
  real backend check; the new DTO was compiled standalone with javac.
- **Next:** Confirm CI green (51 backend tests); status-history table if
  true conversion tracking is wanted; screenshots once frontend + backend
  run together.

## 2026-12-27 — CSV export/import

- **What:** Backend `GET /api/applications/export.csv` (owner-scoped,
  RFC 4180 quoting, spreadsheet formula-injection guard) and
  `POST /api/applications/import` (multipart upload, `?dryRun=true`
  preview): header must include company/role, every row validated with
  the create rules (lengths, URL scheme, status enum, ISO dates, salary
  range), duplicates skipped on company + role + appliedDate
  (case-insensitive, against existing rows and within the file),
  1,000-row cap, per-row error report (`ImportReport`) instead of
  whole-file failure. Hand-rolled `CsvSupport` parser/writer (quoted
  commas/quotes/newlines, CRLF, BOM) — no new dependency. Frontend:
  Export CSV button (authenticated blob download) and an import dialog
  with mandatory dry-run preview showing to-import / duplicates /
  row errors before confirming.
- **Why:** Closes the CSV roadmap item; spreadsheets are where job
  hunts actually live, so getting data in and out is table stakes —
  and the dry-run preview makes import safe to try.
- **Tests:** Frontend `npm test` **27/27 passed** (5 new: import dialog
  preview→confirm, disabled states, backend error display, multipart
  client call, export download); `npm run build` succeeded
  (JS 286.62 kB / 89.61 kB gzip). Backend 8 new tests (37 → 45 by
  `@Test` count: export quoting/owner scope, import
  valid/duplicate/error rows, dry-run saves nothing, bad header/empty,
  export→import round-trip incl. formula-guard, controller
  download/dry-run/empty-file). `mvn` still cannot run in the build
  sandbox (Maven Central egress blocked, SSL error on parent POM) —
  GitHub CI is the real backend check; `CsvSupport` was compiled and
  exercised standalone with javac as a partial check.
- **Next:** Confirm CI green; screenshots once frontend + backend run
  together.

## 2026-12-27 — Frontend component tests (5 → 22 tests)

- **What:** Vitest + jsdom + Testing Library setup (`vitest.config.ts`,
  `src/test-setup.ts`). New tests: API client — token save/expiry
  clearing, tampered session, Bearer header, 401 with token clears
  session + fires unauthorized event, 401 without token (bad login)
  does not, backend `fieldErrors` propagation, network-failure mapping;
  board — card/column rendering, status-menu move calls PATCH with
  confirmation notice, optimistic rollback + error on PATCH failure,
  empty state; application form — required fields, job-URL scheme,
  salary max-below-min and negative salary, backend `fieldErrors`
  rendered per field, trimmed submit with blanks as null + navigation.
- **Why:** Auth expiry/401 and the board's optimistic update are the
  frontend behaviours most likely to break silently; they now have
  regression tests, not just formatting unit tests.
- **Tests:** `npm test` **22/22 passed** (4 files); `npm run build`
  (tsc + Vite) succeeded, bundle unchanged (test files not shipped).
  Dev dependencies added: `@testing-library/react`, `jsdom`.
- **Next:** Screenshots once frontend + backend run together; ₹0
  hosting decision for a live demo.

## 2026-12-27 — Backend test expansion (16 → 37 tests)

- **What:** 21 new tests. Service: ownership 404 on update/delete/status
  (with no save/delete side effects), owned update trimming/blank-nulling,
  pipeline status move, delete-exactly-that-row, list search trimming +
  blank-search-as-null + page metadata mapping, stats aggregation with
  distinct per-status counts summing to the total, and follow-ups-due
  verified to query with today's date excluding OFFER/REJECTED/WITHDRAWN.
  Controller: stats JSON, default pagination/sort (page 0, size 20,
  appliedDate desc), explicit status/search/page/size/sort pass-through,
  invalid status query param → 400, PATCH status success / missing → 400
  with field error / unknown enum → 400, other-user GET → 404 body,
  DELETE → 204. New `AuthControllerTest`: duplicate email → 409,
  register → 201 with token (service-level duplicate test already existed).
- **Why:** Ownership scoping and stats are the flagship's interview
  talking points; they deserve tests that prove the behaviour, not just
  the happy path.
- **Bug found & fixed:** an unknown enum value in a JSON body
  (`{"status": "HIRED"}`) fell through to the generic 500 handler.
  `GlobalExceptionHandler` now maps `HttpMessageNotReadableException`
  to 400 with a generic "Malformed request body" message. Note: status
  transitions are intentionally unrestricted (any → any) — no transition
  rules exist to test; the PATCH tests cover validation instead.
- **Tests:** `mvn -B verify` could not run in the build sandbox —
  Maven Central egress blocked (parent POM download fails with an SSL
  error), local `.m2` has no cached dependencies. GitHub CI is the real
  check for this increment; result recorded after push. Test count
  16 → 37 by `@Test` count.
- **Next:** Confirm CI green, then screenshots once frontend + backend
  run together.

## 2026-12-27 — React frontend v0.1

- **What:** `frontend/` — Vite + React + TypeScript app against the real
  API: login/register (JWT in sessionStorage, expiry + 401 handling),
  dashboard (stats endpoint, pipeline bars, recent), applications list
  (debounced search, status filter, sort, pagination, delete), create/edit
  form mirroring backend validation with per-field errors, pipeline board
  (drag-and-drop + accessible status menu via `PATCH /{id}/status`), and
  follow-ups view derived client-side with the backend's due rule (no
  dedicated endpoint exists). Loading/empty/error states throughout,
  responsive, dark mode, reduced-motion support. Root README updated;
  details in `frontend/README.md`.
- **Why:** The API was the flagship's proof; a usable UI makes it a
  product a recruiter can click through, and closes the top roadmap item.
- **Tests:** `npm install` clean (Node 24); Vitest 5/5 passed (follow-up
  due/upcoming rules, salary/date formatting); `npm run build`
  (tsc + Vite) succeeded; `npm run preview` served HTTP 200. Not run
  end-to-end against a live backend in the build environment and not
  deployed — stated plainly in `frontend/README.md`.
- **Next:** Run frontend + backend together locally, screenshots for the
  README/portfolio, then a ₹0 hosting decision for a live demo.

## 2026-12-25 — Cloud platform Phase 1 hardening + Phase 2 scaffolding

- **What:** Compose healthchecks for app+DB, restart policies, memory
  limits, JVM RAM percentage; Dockerfile HEALTHCHECK; Actuator
  liveness/readiness probe groups + info; graceful shutdown; structured
  JSON logging (`logback-spring.xml`, text under `local` profile);
  complete `.env.example`; CI now also builds the Docker image (no push);
  manual gated CD workflow (BUILD_ONLY, cannot deploy/spend);
  `terraform/` scaffolding for ALB → ECS Fargate → RDS PostgreSQL in
  ap-south-1 (local state default, secrets as variables/SSM references,
  nothing applied); `ARCHITECTURE.md` + `COST.md`.
- **Why:** Run the flagship like a real company product — Docker,
  PostgreSQL, IaC, CI/CD, HTTPS design, health checks, logs, monitoring
  plan — while staying at ₹0 until an explicitly approved Phase 3 deploy.
- **Tests:** Maven verify result and YAML/Terraform validation recorded
  in the push report; deployment status honestly **not yet deployed**.
- **Next:** Phase 3 only after Vaibhav's approval + billing alerts:
  remote state, SSM secrets, OIDC CD, domain/ACM HTTPS, live demo +
  screenshots (Phase 4).

## 2026-12-24 — v0.1 flagship + CI + auto-merge

- Spring Boot 3 / Java 21 API: JWT auth, application CRUD + pipeline,
  ownership scoping, search/filter/pagination, stats, PostgreSQL/Flyway,
  Swagger, Docker Compose, Dependabot.
- 16 tests passing locally; GitHub CI green; auto-merge workflow added
  for Dependabot/labelled PRs.
