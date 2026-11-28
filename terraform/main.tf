# =============================================================================
# EduPulse Academy (PS031) - optional AWS deployment (single EC2 host + Docker Compose)
#
# This configuration has NOT been applied by the project authors; run it with
# your own AWS account:  terraform init && terraform apply
# It creates: 1 security group, 1 EC2 instance (Amazon Linux 2023) that installs
# Docker, clones this repository and runs `docker compose up -d --build`.
# =============================================================================

terraform {
  required_version = ">= 1.5.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

data "aws_ssm_parameter" "al2023_ami" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64"
}

data "aws_vpc" "default" {
  default = true
}

resource "aws_security_group" "edupulse" {
  name        = "${var.project_name}-sg"
  description = "EduPulse Academy: API Gateway public, Eureka and SSH restricted"
  vpc_id      = data.aws_vpc.default.id

  ingress {
    description = "API Gateway (single public entry point)"
    from_port   = 8080
    to_port     = 8080
    protocol    = "tcp"
    cidr_blocks = var.gateway_allowed_cidrs
  }

  ingress {
    description = "Eureka dashboard (admin only)"
    from_port   = 8761
    to_port     = 8761
    protocol    = "tcp"
    cidr_blocks = [var.admin_cidr]
  }

  ingress {
    description = "SSH (admin only)"
    from_port   = 22
    to_port     = 22
    protocol    = "tcp"
    cidr_blocks = [var.admin_cidr]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Project = var.project_name
  }
}

resource "aws_instance" "edupulse" {
  ami                    = data.aws_ssm_parameter.al2023_ami.value
  instance_type          = var.instance_type
  key_name               = var.key_name
  vpc_security_group_ids = [aws_security_group.edupulse.id]

  root_block_device {
    volume_size = var.root_volume_gb
    volume_type = "gp3"
  }

  user_data = templatefile("${path.module}/user_data.sh.tftpl", {
    repo_url    = var.repo_url
    repo_branch = var.repo_branch
    jwt_secret  = var.jwt_secret
    db_password = var.db_password
  })

  tags = {
    Name    = "${var.project_name}-host"
    Project = var.project_name
  }
}
