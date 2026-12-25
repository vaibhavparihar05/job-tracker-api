variable "aws_region" {
  description = "AWS region (Mumbai = closest to Pune, low latency)"
  type        = string
  default     = "ap-south-1"
}

variable "environment" {
  description = "Environment name"
  type        = string
  default     = "prod"
}

variable "project" {
  description = "Name prefix for all resources"
  type        = string
  default     = "job-tracker"
}

variable "container_image" {
  description = "ECR image URI for the API (set after first image push; placeholder until Phase 3)"
  type        = string
  default     = "REPLACE-ME.dkr.ecr.ap-south-1.amazonaws.com/job-tracker-api:latest"
}

variable "domain_name" {
  description = "Public domain for HTTPS (leave empty to use ALB DNS + HTTP listener only in a first test deploy)"
  type        = string
  default     = ""
}

variable "certificate_arn" {
  description = "ACM certificate ARN for HTTPS listener (required when domain_name is set)"
  type        = string
  default     = ""
}

variable "db_name" {
  type    = string
  default = "jobtracker"
}

variable "db_username" {
  type    = string
  default = "app"
}

variable "db_password" {
  description = "Database password. NEVER commit a real value: pass via TF_VAR_db_password or, preferably, generate/store in SSM/Secrets Manager in Phase 3."
  type        = string
  sensitive   = true
  default     = ""
}

variable "jwt_secret" {
  description = "JWT signing secret (>=32 chars). NEVER commit a real value: pass via TF_VAR_jwt_secret or SSM SecureString reference in Phase 3."
  type        = string
  sensitive   = true
  default     = ""
}

variable "desired_count" {
  description = "ECS tasks (1 is enough for a demo; scale later)"
  type        = number
  default     = 1
}

variable "task_cpu" {
  description = "Fargate CPU units (256 = 0.25 vCPU, cheapest)"
  type        = number
  default     = 256
}

variable "task_memory" {
  description = "Fargate memory MiB"
  type        = number
  default     = 512
}
