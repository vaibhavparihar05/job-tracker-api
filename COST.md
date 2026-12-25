# Cost — Job Tracker API

## Now: ₹0

Local Docker Compose + GitHub Actions CI (free for public repos) +
Terraform scaffolding that has **not** been applied. No cloud account,
no resources, no spend.

## If deployed (Phase 3 estimate, ap-south-1, verify before deploy)

| Item | Est. ₹/month |
|---|---|
| ECS Fargate 0.25 vCPU / 512 MiB × 1 | ~₹750–900 |
| Application Load Balancer | ~₹1,400–1,700 |
| RDS PostgreSQL db.t3.micro 20 GB | ~₹1,100–1,300 (free-tier eligible 12 months on new AWS accounts) |
| ECR + CloudWatch logs (7-day) | ~₹50–150 |
| Data transfer (demo) | ~₹0–100 |
| **Total** | **~₹3,300–4,200/month** |

Free-tier/credit notes: new AWS accounts get 12-month free tier for
eligible RDS/EC2 classes and small always-free allowances; startup/student
credits may offset Fargate/ALB. Prices change — re-check with the AWS
Pricing Calculator immediately before any deploy decision.

Cheaper paths if needed: single EC2 free-tier instance running Compose
(~₹0–500/month in year one), or scale ECS desired_count to 0 between
demos (ALB + RDS still bill ~₹2,500/month, so destroy is cleaner).

## Safeguards (mandatory before Phase 3)

1. AWS Budgets alerts at ₹500 / ₹1,000 / ₹2,000 to Vaibhav's email.
2. MFA on root account; deploys via IAM role/OIDC only.
3. Explicit approval from Vaibhav before `terraform apply`.
4. Monthly cost review; destroy when the demo is not needed.

## Shutdown plan

```bash
# Pause app only (ALB/RDS keep billing):
aws ecs update-service --cluster job-tracker-cluster \
  --service job-tracker-api --desired-count 0

# Full teardown (stops all charges; data deleted):
cd terraform && terraform destroy
```

After destroy, verify in AWS Billing that no resources remain and check
the next invoice. Keep the Docker Compose local path as the always-free
fallback demo.
