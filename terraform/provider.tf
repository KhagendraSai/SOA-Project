# =============================================================================
# Terraform + AWS provider configuration
#
# Credentials are NOT stored here. The AWS provider reads them from the AWS CLI
# profile configured with `aws configure` (C:\Users\<you>\.aws\credentials),
# selected through var.aws_profile.
# =============================================================================

terraform {
  required_version = ">= 1.6.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.70"
    }
  }
}

provider "aws" {
  region  = var.aws_region
  profile = var.aws_profile

  # Every resource gets these tags automatically -> easy to find in the console
  # (and in Billing > Cost Explorer, filtered by tag "Project").
  default_tags {
    tags = {
      Project     = var.project_name
      Environment = var.environment
      ManagedBy   = "Terraform"
    }
  }
}
