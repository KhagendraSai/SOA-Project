# =============================================================================
# Security group = the instance firewall.
#
#   PUBLIC   : 8080/tcp  API Gateway (the only application entry point)
#   ADMIN    : 22/tcp    SSH, only from admin_cidr (your own public IP)
#   NOT OPEN : 8761 Eureka, 8081-8084 business services, 5432/5433 PostgreSQL
#              -> reachable only inside the Docker network on the instance
#                 (or through an SSH tunnel for the Eureka dashboard / pgAdmin)
# =============================================================================

resource "aws_security_group" "app" {
  name        = "${local.name}-app-sg"
  description = "EduPulse: API Gateway public, SSH from admin IP only"
  vpc_id      = aws_vpc.main.id

  tags = {
    Name = "${local.name}-app-sg"
  }
}

resource "aws_vpc_security_group_ingress_rule" "gateway" {
  for_each = toset(var.gateway_allowed_cidrs)

  security_group_id = aws_security_group.app.id
  description       = "API Gateway (Spring Cloud Gateway)"
  ip_protocol       = "tcp"
  from_port         = var.gateway_port
  to_port           = var.gateway_port
  cidr_ipv4         = each.value
}

resource "aws_vpc_security_group_ingress_rule" "ssh_admin" {
  security_group_id = aws_security_group.app.id
  description       = "SSH from the administrator public IP only"
  ip_protocol       = "tcp"
  from_port         = 22
  to_port           = 22
  cidr_ipv4         = var.admin_cidr
}

# Optional: Eureka dashboard for the administrator's own network only
# (closed by default - eureka_allowed_cidrs = []).
resource "aws_vpc_security_group_ingress_rule" "eureka_admin" {
  for_each = toset(var.eureka_allowed_cidrs)

  security_group_id = aws_security_group.app.id
  description       = "Eureka dashboard from the administrator network only"
  ip_protocol       = "tcp"
  from_port         = 8761
  to_port           = 8761
  cidr_ipv4         = each.value
}

# Outbound: the server must reach the internet to install Docker, pull base
# images, clone GitHub and download Maven dependencies during the image build.
resource "aws_vpc_security_group_egress_rule" "all_outbound" {
  security_group_id = aws_security_group.app.id
  description       = "All outbound traffic"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}
