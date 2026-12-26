# Changelog

Every update recorded: date, what, why, tests, next step.
Commit hash recorded after push.

## 2026-12-26 — Dependabot major-version guardrail

- **What:** `.github/dependabot.yml` now ignores major-version updates for
  `org.springdoc:*` and `org.springframework.boot:*`; README automation
  notes explain why. Dependabot PR #7 (springdoc 2.6.0 → 3.3.0) closed as
  incompatible.
- **Why:** springdoc 3.x is built for Spring Boot 4, while this app runs
  Spring Boot 3.3.5. With auto-merge enabled for Dependabot PRs, an
  unreviewed major framework bump is exactly the kind of change that must
  not merge on green checks alone. Minor/patch updates still flow weekly.
- **Tests:** Dependabot config validated as YAML locally; no application
  code changed, CI on push confirms the repo still builds.
- **Next:** Plan the Spring Boot 4 upgrade as its own reviewed change
  (Boot + springdoc together), not as a drive-by dependency bump.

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
