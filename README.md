# Job Application Tracker API

[![CI](https://github.com/vaibhavparihar05/job-tracker-api/actions/workflows/ci.yml/badge.svg)](https://github.com/vaibhavparihar05/job-tracker-api/actions/workflows/ci.yml)

A Spring Boot REST API for tracking job applications end to end — company, role,
pipeline status, follow-up dates, salary range and notes — with JWT
authentication so each user only ever sees their own applications.

> **Status:** actively developed, v0.1. The backend below is implemented and
> tested; the roadmap section lists what is planned next. There is no public
> deployment yet — run it locally with Docker Compose in one command.
> Cloud design is scaffolded (Terraform, gated CD) at ₹0; see
> [ARCHITECTURE.md](ARCHITECTURE.md), [COST.md](COST.md) and
> [CHANGELOG.md](CHANGELOG.md).

Built by [Vaibhav Parihar](https://github.com/vaibhavparihar05) ·
[LinkedIn](https://www.linkedin.com/in/vaibhav-parihar-83b3b7217)

## Why I built this

Applying to many roles at once gets messy fast: spreadsheets go stale,
follow-ups get missed, and it is hard to see where applications are stuck.
This API is the backend for a personal tracker that fixes that — and a
hands-on way to practise production-style Spring Boot: layered architecture,
security, database migrations, testing and CI.

## Implemented (v0.1)

- **Authentication** — register/login with BCrypt-hashed passwords and
  stateless JWT (Bearer) tokens; single `USER` role.
- **Application CRUD** — create, read, replace, delete, plus a dedicated
  `PATCH /{id}/status` endpoint for moving an application through the pipeline
  (`APPLIED → SCREENING → INTERVIEW → OFFER / REJECTED / WITHDRAWN`).
- **Ownership scoping** — every query is scoped to the authenticated user;
  another user's application returns `404`, so ids cannot be probed.
- **List, filter, search, paginate** — filter by status, search company/role,
  sorted by applied date (newest first) by default.
- **CSV export/import** — `GET /api/applications/export.csv` downloads your
  applications (RFC 4180 quoting, spreadsheet formula-injection guard);
  `POST /api/applications/import` (multipart, `?dryRun=true` previews)
  validates every row with the create rules, skips duplicates (same
  company + role + applied date), and reports imported / skipped / per-row
  errors instead of failing the whole file.
- **Stats endpoint** — total applications, counts per status, and follow-ups
  due (follow-up date reached and application not closed).
- **Status history** — every transition is recorded in `status_history`
  (Flyway `V3`): creation (including CSV import), status moves, and edits
  that change the status; no-op moves to the same status record nothing.
  `GET /api/applications/{id}/history` returns one application's
  transitions oldest first (owner-scoped, `404` for anyone else's).
  Applications that predate `V3` were backfilled with a single entry at
  their creation time — earlier transitions were never recorded and are
  not invented.
- **Analytics endpoint** — `GET /api/applications/analytics`: pipeline
  funnel with stage conversion, applications per ISO week (last 8 weeks,
  zero-filled), top locations, salary medians/span, and stale active
  applications (no update in 14+ days, by `updatedAt`). The funnel uses
  recorded status history, so an application rejected after interviewing
  is credited to the stages it passed. Honest label: pre-`V3` applications
  only have the backfilled entry, so stages they passed earlier stay
  uncredited and rates including them remain a floor; the response `note`
  field says so.
- **Reminders digest** — `GET /api/applications/reminders`: follow-ups
  grouped overdue / due today / due in the next 7 days (closed statuses
  excluded), stale active applications (14+ days untouched, same rule as
  analytics), everything at interview stage, and rule-based suggested
  actions per item and for the digest. Lists cap at 20 per group with
  exact counts. Honest label: derived from stored follow-up dates, status
  and `updatedAt` only — nothing is emailed or sent, and there is no
  interview-date field, so the interview list shows stage, not schedule;
  the response `note` says so. Frontend: `/reminders` page plus a
  dashboard widget.
- **Interview prep** — per application, a question bank
  (`BEHAVIORAL` / `TECHNICAL` / `COMPANY`) with answer notes, self-rated
  confidence (1–5) and practiced flags, plus a prep checklist with an
  idempotent standard-checklist seed. `GET /api/applications/{id}/prep`
  returns questions, checklist and progress (practiced count, average
  confidence over rated questions only, checklist done/total) in one
  owner-scoped call; full CRUD under `.../prep/questions` and
  `.../prep/checklist` (Flyway `V4`, cascade-deletes with the
  application). Honest label: confidence/practiced are self-reported.
  Frontend: `/applications/:id/prep` page linked from the edit view.
- **Contacts & referrals** — networking contacts (name, company, title,
  email, LinkedIn, relationship, notes) optionally linked to one of your
  applications, with a referral pipeline
  (`NOT_ASKED → ASKED → AGREED → REFERRED`, plus `DECLINED` /
  `NO_RESPONSE`), last-contacted and follow-up dates, and follow-ups-due
  counting (settled asks excluded). `GET /api/contacts?status=&search=`
  returns contacts + pipeline counts; full CRUD plus
  `PATCH /api/contacts/{id}/referral-status` (Flyway `V5`; deleting an
  application keeps the contact, link set null). Honest label: status and
  dates are self-reported; nothing is sent to contacts. Frontend:
  `/contacts` page.
- **Validation & consistent errors** — Bean Validation on DTOs and a global
  exception handler returning one JSON error shape, including per-field errors.
- **Database migrations** — PostgreSQL schema managed by Flyway
  (`V1` users, `V2` job applications, `V3` status history, `V4` interview prep, `V5` contacts); Hibernate
  runs in `validate` mode.
- **API docs** — Swagger UI / OpenAPI with a Bearer-auth scheme.
- **Health endpoint** — Spring Boot Actuator `/actuator/health`.
- **Tests** — JUnit 5 + Mockito service tests, JWT tests, and MockMvc
  controller/security tests; JaCoCo coverage report on `mvn verify`.
- **Automation** — GitHub Actions CI on every push/PR, weekly Dependabot
  updates (Maven + GitHub Actions), and auto-merge (squash) for Dependabot
  PRs once checks pass.
- **React frontend** (`frontend/`) — Vite + React + TypeScript: login/register,
  dashboard (stats + pipeline), searchable/filterable/paginated application
  list, create/edit, drag-and-drop pipeline board, and a follow-ups view.
  JWT kept in sessionStorage; see [frontend/README.md](frontend/README.md).
  Not deployed yet — run it locally against the API.

## Roadmap (not built yet)

- Frontend polish: screenshots, charts, deployed live demo
- Email follow-up reminders (digest endpoint + UI shipped 2026-12-27; sending is the remaining piece)
- Refresh tokens and password reset
- Cloud deployment (Phase 3: Terraform ALB/ECS/RDS design scaffolded in
  `terraform/`, manual gated CD in `.github/workflows/cd.yml`; deploys only
  after explicit approval + billing alerts) with a live demo link
- Testcontainers integration tests against real PostgreSQL

## Cloud platform (phased, ₹0 so far)

1. **Docker + local** — Compose with healthchecks, restart policies,
   memory limits, Actuator liveness/readiness, JSON logs. ✅
2. **Terraform + CI/CD scaffolding** — ALB/HTTPS → ECS Fargate → RDS
   design in `terraform/`, CI builds the image, CD is manual and gated
   (cannot deploy or spend). ✅ scaffolded, nothing applied
3. **Cloud deploy + monitoring** — only after explicit approval and
   billing alerts; secrets via SSM, GitHub OIDC, CloudWatch alarms.
4. **Screenshots / live demo polish** — after Phase 3.

Details: [ARCHITECTURE.md](ARCHITECTURE.md) · [COST.md](COST.md) ·
[terraform/README.md](terraform/README.md)

## Tech stack

| Area | Technology |
| --- | --- |
| Language / runtime | Java 21 |
| Framework | Spring Boot 3.3 (Web, Data JPA, Security, Validation, Actuator) |
| Auth | JWT (jjwt), BCrypt |
| Database | PostgreSQL 16, Flyway migrations |
| API docs | springdoc-openapi (Swagger UI) |
| Tests | JUnit 5, Mockito, MockMvc, JaCoCo |
| Build / run | Maven, Docker, Docker Compose |
| CI / automation | GitHub Actions, Dependabot, auto-merge workflow |

## Architecture

```mermaid
flowchart LR
    Client["Client / Swagger UI"] -->|"HTTPS + Bearer JWT"| Controller
    subgraph API["Spring Boot API"]
        Controller["Controllers<br/>(DTOs + validation)"] --> Service["Services<br/>(business rules, ownership)"]
        Service --> Repository["Repositories<br/>(Spring Data JPA)"]
        Security["JWT filter + Spring Security"] -.-> Controller
    end
    Repository --> DB[("PostgreSQL<br/>Flyway-managed schema")]
```

Packages follow the layers: `auth`, `application`, `user`, `security`,
`config`, `common`.

## API overview

All endpoints except `/api/auth/**`, Swagger and `/actuator/health` require an
`Authorization: Bearer <token>` header.

| Method | Endpoint | Description |
| --- | --- | --- |
| POST | `/api/auth/register` | Create account, returns JWT (201) |
| POST | `/api/auth/login` | Log in, returns JWT |
| POST | `/api/applications` | Create an application (201) |
| GET | `/api/applications` | List yours — `?status=&search=&page=&size=&sort=` |
| GET | `/api/applications/stats` | Totals, counts by status, follow-ups due |
| GET | `/api/applications/analytics` | Funnel (from status history), weekly volume, locations, salary, stale |
| GET | `/api/applications/reminders` | Digest: overdue / due today / next 7 days, stale, interview stage, suggested actions |
| GET | `/api/applications/export.csv` | Download your applications as CSV |
| POST | `/api/applications/import` | Import CSV (multipart `file`, `?dryRun=true` previews) |
| GET | `/api/applications/{id}` | Get one application |
| GET | `/api/applications/{id}/history` | Status transitions, oldest first |
| PUT | `/api/applications/{id}` | Replace one application |
| PATCH | `/api/applications/{id}/status` | Move to a new pipeline status |
| DELETE | `/api/applications/{id}` | Delete (204) |
| GET | `/api/applications/{id}/prep` | Interview prep summary (questions + checklist) |
| POST/PUT/DELETE | `/api/applications/{id}/prep/questions[/{qid}]` | Question bank CRUD |
| POST/PUT/PATCH/DELETE | `/api/applications/{id}/prep/checklist[/{itemId}]` | Checklist CRUD + toggle + defaults seed |
| GET | `/api/contacts` | Contacts + referral counts — `?status=&search=` |
| POST | `/api/contacts` | Add a contact, optionally linked to an application (201) |
| PUT | `/api/contacts/{id}` | Replace a contact |
| PATCH | `/api/contacts/{id}/referral-status` | Move referral status, stamp dates |
| DELETE | `/api/contacts/{id}` | Delete (204) |
| GET | `/actuator/health` | Health check |
| GET | `/swagger-ui.html` | Interactive API docs |

Example error response (validation):

```json
{
  "timestamp": "2026-12-24T07:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/applications",
  "fieldErrors": { "company": "Company is required" }
}
```

## Run it

### Option A — Docker Compose (recommended)

```bash
docker compose up --build
```

- API: <http://localhost:8080>
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- Health: <http://localhost:8080/actuator/health>

### Option B — Local Java + your own PostgreSQL

Requirements: JDK 21, Maven 3.9+, PostgreSQL with a `jobtracker` database.

```bash
mvn spring-boot:run
# or build and run the jar
mvn -B verify && java -jar target/job-tracker-api-0.1.0.jar
```

Flyway creates the schema automatically on first start.

## Try it with curl

```bash
# 1. Register (returns a JWT)
curl -s -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Vaibhav Parihar","email":"vaibhav@example.com","password":"secret123"}'

# 2. Log in and capture the token
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"vaibhav@example.com","password":"secret123"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')

# 3. Create an application
curl -s -X POST http://localhost:8080/api/applications \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"company":"Acme","role":"Java Developer","location":"Pune",
       "status":"APPLIED","followUpDate":"2026-12-31",
       "salaryMin":400000,"salaryMax":600000}'

# 4. List, search and check stats
curl -s "http://localhost:8080/api/applications?status=APPLIED&search=acme" \
  -H "Authorization: Bearer $TOKEN"
curl -s http://localhost:8080/api/applications/stats \
  -H "Authorization: Bearer $TOKEN"
```

## Configuration

Configuration is environment-based (see [`.env.example`](.env.example)):

| Variable | Default (local dev only) | Purpose |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/jobtracker` | Database URL |
| `SPRING_DATASOURCE_USERNAME` | `app` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | `app` | Database password |
| `JWT_SECRET` | dev-only placeholder | JWT signing secret, **≥ 32 characters**; always set a real random value outside local development |
| `JWT_EXPIRATION_MS` | `86400000` (24 h) | Token lifetime |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | Allowed frontend origins |
| `PORT` | `8080` | HTTP port |

## Testing

```bash
mvn -B verify
```

Runs unit tests (services, JWT) and MockMvc controller/security tests, then
produces a JaCoCo report at `target/site/jacoco/index.html`. CI runs the same
command on every push and pull request to `main`.

## Automation notes

- **CI** (`.github/workflows/ci.yml`) builds and tests on push/PR to `main`.
- **Dependabot** (`.github/dependabot.yml`) opens weekly update PRs for Maven
  dependencies and GitHub Actions.
- **Auto-merge** (`.github/workflows/auto-merge.yml`) enables squash
  auto-merge for Dependabot PRs and PRs labelled `automerge`. GitHub only
  completes the merge after required checks pass, so failing builds are never
  merged. One-time setup by the repo owner: **Settings → General → Pull
  Requests → tick "Allow auto-merge"** (and optionally protect `main` with
  the CI `build` job as a required status check).

## Project structure

```text
src/main/java/com/vaibhav/jobtracker/
├── JobTrackerApplication.java
├── auth/            # register/login controller, service, DTOs
├── application/     # job application entity, repository, service, controller, DTOs
├── user/            # AppUser entity, Role, UserRepository
├── security/        # JWT service, JWT filter, UserDetailsService
├── config/          # SecurityConfig, OpenApiConfig
└── common/          # ApiError, global exception handler, PageResponse
src/main/resources/
├── application.yml
└── db/migration/    # Flyway: V1 users, V2 job_applications
src/test/java/...    # service, auth, JWT and controller tests
```

## Author

**Vaibhav Parihar** — entry-level software developer, Pune, India.
[GitHub](https://github.com/vaibhavparihar05) ·
[LinkedIn](https://www.linkedin.com/in/vaibhav-parihar-83b3b7217) ·
vaibhavparihar03@gmail.com

## License

[MIT](LICENSE)
