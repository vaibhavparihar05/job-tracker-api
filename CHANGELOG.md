# Changelog

Every update recorded: date, what, why, tests, next step.
Commit hash recorded after push.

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
