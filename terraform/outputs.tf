output "public_ip" {
  description = "Public IP of the EduPulse host"
  value       = aws_instance.edupulse.public_ip
}

output "api_gateway_url" {
  description = "Use this as {{baseUrl}} in Postman"
  value       = "http://${aws_instance.edupulse.public_dns}:8080"
}

output "eureka_dashboard_url" {
  description = "Eureka dashboard (reachable from admin_cidr only)"
  value       = "http://${aws_instance.edupulse.public_dns}:8761"
}
