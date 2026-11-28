variable "aws_region" {
  description = "AWS region to deploy into"
  type        = string
  default     = "ap-south-1"
}

variable "project_name" {
  description = "Name prefix for AWS resources"
  type        = string
  default     = "edupulse-academy"
}

variable "instance_type" {
  description = "EC2 instance type. Seven JVM containers + PostgreSQL need about 6-8 GB of RAM."
  type        = string
  default     = "t3.large"
}

variable "root_volume_gb" {
  description = "Root EBS volume size in GB"
  type        = number
  default     = 30
}

variable "key_name" {
  description = "Existing EC2 key pair name for SSH access"
  type        = string
}

variable "admin_cidr" {
  description = "CIDR allowed to reach SSH and the Eureka dashboard, e.g. 203.0.113.10/32"
  type        = string
}

variable "gateway_allowed_cidrs" {
  description = "CIDRs allowed to call the API Gateway"
  type        = list(string)
  default     = ["0.0.0.0/0"]
}

variable "repo_url" {
  description = "Git URL of this project"
  type        = string
}

variable "repo_branch" {
  description = "Branch to deploy"
  type        = string
  default     = "main"
}

variable "jwt_secret" {
  description = "Shared JWT secret (at least 32 characters)"
  type        = string
  sensitive   = true
}

variable "db_password" {
  description = "PostgreSQL password used inside the Docker network"
  type        = string
  sensitive   = true
  default     = "root"
}
