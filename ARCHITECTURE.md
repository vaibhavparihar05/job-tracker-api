# Architecture — Job Tracker API

> Deployment status: **not yet deployed.** Runs locally via Docker Compose;
> cloud design below is scaffolded in `terraform/` (Phase 2) and deploys in
> Phase 3 only after explicit approval + billing alerts. ₹0 spent so far.

## Runtime (target cloud design)

```mermaid
flowchart LR
    Client[Client / Swagger UI] -->|HTTPS 443| ALB[Application Load Balancer<br/>TLS termination, health checks]
    ALB -->|HTTP 8080, app SG only| ECS[ECS Fargate task<br/>Spring Boot container<br/>non-root, readiness probe]
    ECS -->|PostgreSQL 5432, DB SG only| RDS[(RDS PostgreSQL 16<br/>private, Flyway migrations)]
    ECS --> Logs[CloudWatch Logs<br/>JSON logs, 7-day retention]
    SSM[SSM / Secrets Manager<br/>JWT secret, DB password] -.->|injected at start| ECS
```

Local equivalent: `docker compose up --build` — `api` container waits for
the `db` healthcheck (`depends_on: service_healthy`), both services have
healthchecks, restart policies and memory limits.

## Application layers

```mermaid
flowchart TD
    C[Controllers + DTO validation] --> S[Services<br/>ownership scoping, pipeline rules]
    S --> R[Repositories - JPA]
    R --> DB[(PostgreSQL)]
    Sec[JWT filter + Spring Security<br/>stateless, BCrypt] --> C
    Act[Actuator health/info<br/>liveness + readiness groups] --> C
```

## CI/CD flow

```mermaid
flowchart LR
    Push[Push / PR] --> CI[GitHub Actions CI<br/>Maven verify + tests<br/>Docker image build, no push]
    CI -->|green| Merge[Merge to main<br/>Dependabot auto-merge]
    Manual[Manual CD dispatch<br/>BUILD_ONLY gate] --> Img[Image build only<br/>no deploy, ₹0]
    Img -.->|Phase 3, approval + OIDC| Deploy[ECR push → ECS update<br/>health verify → rollback on fail]
```

## Secrets flow

- Local: `.env` (gitignored) from `.env.example`; dev-only defaults are
  clearly marked and must be replaced outside local development.
- CI: no cloud secrets; image build only.
- Cloud (Phase 3): SSM SecureString / Secrets Manager → ECS task
  `secrets` injection; GitHub → AWS via OIDC role, no long-lived keys.
- Never in code, Docker image, Terraform files, or git history.

## Health, logs, monitoring

- `/actuator/health/liveness` and `/actuator/health/readiness`
  (readiness includes DB), `/actuator/info`. Details never exposed.
- Structured JSON console logs (`logback-spring.xml`), text logs under
  the `local` profile.
- Graceful shutdown (20s phase timeout) for safe container replacement.
- Phase 3 monitoring: CloudWatch logs/alarms on ALB 5xx + ECS CPU/memory,
  billing alerts (see `COST.md`).
