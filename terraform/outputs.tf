output "alb_dns_name" {
  description = "Public DNS name of the load balancer (demo URL until a domain is attached)"
  value       = aws_lb.main.dns_name
}

output "ecr_repository_url" {
  description = "Push the Docker image here in Phase 3"
  value       = aws_ecr_repository.api.repository_url
}

output "ecs_cluster" {
  value = aws_ecs_cluster.main.name
}

output "db_endpoint" {
  description = "RDS endpoint (private, app-only)"
  value       = aws_db_instance.postgres.address
  sensitive   = true
}

output "health_url" {
  description = "Readiness probe URL once deployed"
  value       = "http://${aws_lb.main.dns_name}/actuator/health/readiness"
}
