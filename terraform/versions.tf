terraform {
  required_version = ">= 1.6.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }

  # Local backend by default (₹0, nothing created).
  # Before any real deploy, move state to a remote backend
  # (S3 + DynamoDB lock) — see terraform/README.md checklist.
  # backend "s3" {
  #   bucket         = "REPLACE-ME-tfstate"
  #   key            = "job-tracker-api/terraform.tfstate"
  #   region         = "ap-south-1"
  #   dynamodb_table = "REPLACE-ME-tf-lock"
  #   encrypt        = true
  # }
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project     = "job-tracker-api"
      Owner       = "vaibhavparihar05"
      Environment = var.environment
      ManagedBy   = "terraform"
    }
  }
}
