# =============================================================================
# Input variables. Set your own values in terraform.tfvars
# (copy terraform.tfvars.example -> terraform.tfvars; it is git-ignored).
# =============================================================================

# ---------------------------------------------------------------- general ----
variable "aws_region" {
  description = "AWS region to deploy into (ap-south-1 = Mumbai)"
  type        = string
  default     = "ap-south-1"
}

variable "aws_profile" {
  description = "AWS CLI profile that holds your credentials (see `aws configure --profile ...`)"
  type        = string
  default     = "edupulse"
}

variable "project_name" {
  description = "Name prefix used for every AWS resource"
  type        = string
  default     = "edupulse"
}

variable "environment" {
  description = "Environment name, used in tags"
  type        = string
  default     = "review3"
}

# ---------------------------------------------------------------- network ----
variable "vpc_cidr" {
  description = "CIDR block of the VPC"
  type        = string
  default     = "10.20.0.0/16"
}

variable "public_subnet_cidr" {
  description = "CIDR block of the public subnet (must be inside vpc_cidr)"
  type        = string
  default     = "10.20.1.0/24"
}

# --------------------------------------------------------------- security ----
variable "admin_cidr" {
  description = "Your public IP in CIDR form, e.g. 49.37.12.34/32. Only this address may SSH into the server."
  type        = string

  validation {
    condition     = can(cidrhost(var.admin_cidr, 0)) && var.admin_cidr != "0.0.0.0/0"
    error_message = "admin_cidr must be a valid CIDR (e.g. 49.37.12.34/32) and must not be 0.0.0.0/0."
  }
}

variable "gateway_allowed_cidrs" {
  description = "Who may call the API Gateway on port 8080. 0.0.0.0/0 = everyone (needed for a public demo URL)."
  type        = list(string)
  default     = ["0.0.0.0/0"]
}

variable "eureka_allowed_cidrs" {
  description = <<-EOT
    Networks allowed to open the Eureka dashboard directly at http://<public_ip>:8761.
    Empty list = port closed (use the SSH tunnel). Eureka has no authentication and
    accepts service registrations, so only list your own network - never 0.0.0.0/0.
    The server must also publish the port: EUREKA_BIND=0.0.0.0 in .env on EC2.
  EOT
  type        = list(string)
  default     = []

  validation {
    condition     = alltrue([for c in var.eureka_allowed_cidrs : can(cidrhost(c, 0)) && c != "0.0.0.0/0"])
    error_message = "eureka_allowed_cidrs must contain valid CIDRs and must not contain 0.0.0.0/0."
  }
}

variable "gateway_port" {
  description = "Public port of the Spring Cloud API Gateway"
  type        = number
  default     = 8080
}

# -------------------------------------------------------------------- EC2 ----
variable "instance_type" {
  description = <<-EOT
    EC2 instance type. Must be allowed by your account (free plan accounts:
    run `aws ec2 describe-instance-types --filters Name=free-tier-eligible,Values=true`).
      m7i-flex.large : 2 vCPU / 8 GB  - recommended, runs all 7 JVMs comfortably
      c7i-flex.large : 2 vCPU / 4 GB  - works
      t3.small       : 2 vCPU / 2 GB  - works only thanks to the swap file, slow first start
  EOT
  type        = string
  default     = "m7i-flex.large"
}

variable "cpu_credits" {
  description = "Only for burstable t2/t3/t4g types: 'standard' (never billed extra) or 'unlimited'"
  type        = string
  default     = "standard"

  validation {
    condition     = contains(["standard", "unlimited"], var.cpu_credits)
    error_message = "cpu_credits must be 'standard' or 'unlimited'."
  }
}

variable "root_volume_gb" {
  description = "Root EBS volume size in GB (holds OS, Docker images and PostgreSQL data). 30 GB is the free-tier maximum."
  type        = number
  default     = 30
}

variable "swap_size_gb" {
  description = "Size of the swap file created on first boot (safety net against out-of-memory kills)"
  type        = number
  default     = 4
}

variable "public_key_path" {
  description = "Path to YOUR SSH public key (.pub). The private key never leaves your PC."
  type        = string
  default     = "~/.ssh/edupulse-key.pub"
}

variable "repo_url" {
  description = "Public Git repository of the project (cloned on EC2 in the deployment phase)"
  type        = string
  default     = "https://github.com/KhagendraSai/SOA-Project.git"
}
