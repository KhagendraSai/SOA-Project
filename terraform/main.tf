# =============================================================================
# EduPulse Academy (PS031) - AWS infrastructure (Review 3)
#
#   Internet
#      |
#   Internet Gateway ---- VPC 10.20.0.0/16
#                           |
#                        Public subnet 10.20.1.0/24 (route 0.0.0.0/0 -> IGW)
#                           |
#                        Security group: 8080 from anywhere, 22 from admin_cidr only
#                           |
#                        EC2 (Amazon Linux 2023) + Elastic IP
#                           Docker Compose: gateway, eureka, auth, student,
#                           attendance, result, postgres (EBS-backed volume)
#
# Files:
#   provider.tf         Terraform/AWS provider, default tags
#   variables.tf        all inputs
#   main.tf             shared data sources and locals (this file)
#   network.tf          VPC, subnet, internet gateway, route table
#   security_groups.tf  firewall rules
#   iam.tf              EC2 role + instance profile (SSM Session Manager)
#   ec2.tf              key pair, EC2 instance, Elastic IP
#   outputs.tf          IP, IDs, URLs, SSH command
#   user_data.sh.tftpl  first-boot script (Docker, Compose, Buildx, Git, swap)
# =============================================================================

# Latest Amazon Linux 2023 AMI for the CPU architecture of the chosen instance
# type (x86_64 for t3/m7i-flex/c7i-flex, arm64 for t4g). Read from the public
# SSM parameter maintained by AWS, so no AMI ID is hardcoded.
data "aws_ec2_instance_type" "selected" {
  instance_type = var.instance_type
}

locals {
  architecture = contains(data.aws_ec2_instance_type.selected.supported_architectures, "arm64") ? "arm64" : "x86_64"
  is_burstable = can(regex("^t[0-9]", var.instance_type))
  name         = "${var.project_name}-${var.environment}"
}

data "aws_ssm_parameter" "al2023_ami" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-${local.architecture}"
}

# Pick an Availability Zone in which the chosen instance type is actually
# offered (not every type exists in every AZ).
data "aws_ec2_instance_type_offerings" "available" {
  location_type = "availability-zone"

  filter {
    name   = "instance-type"
    values = [var.instance_type]
  }
}

locals {
  availability_zone = sort(data.aws_ec2_instance_type_offerings.available.locations)[0]
}
