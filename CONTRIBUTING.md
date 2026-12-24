# Contributing

Thanks for your interest in the Job Application Tracker API.

## Getting started

1. Fork and clone the repository.
2. Run the full stack with `docker compose up --build`, or run PostgreSQL
   locally and start the API with `mvn spring-boot:run`.
3. Open Swagger UI at <http://localhost:8080/swagger-ui.html>.

## Making changes

- Create a branch from `main` (for example `feature/csv-export` or
  `fix/stats-count`).
- Keep the layered structure: controller → service → repository, with DTOs
  for request/response payloads.
- Add or update tests for behaviour you change.
- Run `mvn -B verify` before opening a pull request; CI runs the same command.
- Write clear commit messages (for example `feat: add CSV export endpoint`).

## Pull requests

- Describe what changed and how you tested it.
- Dependency updates from Dependabot, and PRs labelled `automerge`, are set to
  auto-merge (squash) once all required checks pass. Everything else is
  reviewed manually.
- Never commit secrets. Use environment variables (see `.env.example`).
