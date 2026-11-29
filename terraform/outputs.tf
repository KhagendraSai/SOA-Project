# =============================================================================
# Outputs - print them any time with:  terraform output
# =============================================================================

output "public_ip" {
  description = "Elastic IP of the EduPulse server"
  value       = aws_eip.app.public_ip
}

output "api_gateway_url" {
  description = "PUBLIC DEPLOYMENT URL - use as {{baseUrl}} in Postman"
  value       = "http://${aws_eip.app.public_ip}:${var.gateway_port}"
}

output "instance_id" {
  description = "EC2 instance ID"
  value       = aws_instance.app.id
}

output "instance_type" {
  description = "EC2 instance type"
  value       = aws_instance.app.instance_type
}

output "ami_id" {
  description = "Amazon Linux 2023 AMI used"
  value       = aws_instance.app.ami
}

output "availability_zone" {
  description = "Availability Zone of the subnet and instance"
  value       = aws_subnet.public.availability_zone
}

output "vpc_id" {
  description = "VPC ID"
  value       = aws_vpc.main.id
}

output "public_subnet_id" {
  description = "Public subnet ID"
  value       = aws_subnet.public.id
}

output "internet_gateway_id" {
  description = "Internet Gateway ID"
  value       = aws_internet_gateway.main.id
}

output "security_group_id" {
  description = "Security group ID"
  value       = aws_security_group.app.id
}

output "ssh_command" {
  description = "Connect from Windows PowerShell"
  value       = "ssh -i ~/.ssh/edupulse-key ec2-user@${aws_eip.app.public_ip}"
}

output "eureka_dashboard_url" {
  description = "Direct Eureka URL (works only from eureka_allowed_cidrs and with EUREKA_BIND=0.0.0.0 on EC2)"
  value       = length(var.eureka_allowed_cidrs) > 0 ? "http://${aws_eip.app.public_ip}:8761" : "closed - use eureka_tunnel_command"
}

output "eureka_tunnel_command" {
  description = "Open the Eureka dashboard through an SSH tunnel, then browse http://localhost:8761"
  value       = "ssh -i ~/.ssh/edupulse-key -N -L 8761:127.0.0.1:8761 ec2-user@${aws_eip.app.public_ip}"
}
