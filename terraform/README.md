# Terraform — Job Tracker API cloud scaffolding

> **Status: scaffolding only. Nothing applied, ₹0 spent, no cloud account
> touched.** Phase 3 (actual deploy) happens only after Vaibhav's explicit
> approval with billing alerts set. AWS is the documented target based on
> exposure/familiarity — no AWS certification is claimed.

## Design choice

**ALB (HTTPS) → ECS Fargate → RDS PostgreSQL**, region `ap-south-1`
(Mumbai). Smallest credible production-style stack: managed containers,
managed database, TLS termination, health-checked target group, CloudWatch
logs, security groups chained ALB → app → DB, no NAT gateway (cost),
7-day log retention (cost).

Cheaper alternative considered: single EC2 + Docker Compose + RDS.
Cheaper/free-tier friendly, but server patching, no managed health/rollback
story, weaker interview signal. Kept as fallback if cost wins.

## Estimated cost (ap-south-1, on-demand, ~₹84/USD, verify before deploy)

| Item | Spec | Est. ₹/month |
|---|---|---|
| ECS Fargate | 0.25 vCPU / 512 MiB, 1 task, 24×7 | ~₹750–900 |
| Application Load Balancer | 1 ALB + minimal LCU | ~₹1,400–1,700 |
| RDS PostgreSQL | db.t3.micro, 20 GB | ~₹1,100–1,300 (free-tier eligible 12 mo on new accounts) |
| ECR + CloudWatch logs | small images, 7-day logs | ~₹50–150 |
| Data transfer | demo traffic | ~₹0–100 |
| **Total** | | **~₹3,300–4,200/month** (less with free tier/credits) |

Cost controls: desired_count can scale to 0 when not demoing (ALB+RDS
still bill), `terraform destroy` removes everything, billing alerts below
are mandatory. See `../COST.md`.

## Pre-deploy checklist (Phase 3 gate — all required)

- [ ] Vaibhav's explicit approval to deploy and spend
- [ ] AWS account secured: MFA on root, IAM user/role for deploys, no root keys
- [ ] **Billing alerts**: AWS Budgets alert at ₹500 / ₹1,000 / ₹2,000 + email
- [ ] Remote state: S3 bucket + DynamoDB lock, uncomment backend in `versions.tf`
- [ ] Secrets in SSM Parameter Store (SecureString) / Secrets Manager;
      task definition `secrets` block wired to ARNs; nothing secret in git
- [ ] Domain + ACM certificate for real HTTPS (or accept ALB DNS test first)
- [ ] GitHub OIDC role for CD (no long-lived AWS keys in GitHub)
- [ ] Shutdown plan rehearsed: scale to 0 / `terraform destroy` steps in COST.md

## Usage (Phase 3 only — do not run yet)

```bash
cd terraform
terraform init
terraform fmt -check && terraform validate
terraform plan   # review every resource + cost before apply
# terraform apply   # ONLY after checklist above
```

Secrets are variables with empty defaults (`db_password`, `jwt_secret`),
passed via `TF_VAR_*` environment or SSM references — never committed.
`terraform.tfvars` is gitignored; see `.gitignore`.
