# Changelog

Every update recorded: date, what, why, tests, next step.
Commit hash recorded after push.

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
