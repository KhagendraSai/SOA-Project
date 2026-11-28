# =============================================================================
# Compute: SSH key pair, EC2 instance, Elastic IP
# =============================================================================

# Uploads YOUR public key. The private key stays on your PC (~/.ssh/edupulse-key).
resource "aws_key_pair" "admin" {
  key_name   = "${local.name}-key"
  public_key = file(pathexpand(var.public_key_path))
}

resource "aws_instance" "app" {
  # The AMI ID is public information; SSM parameters are marked sensitive by default.
  ami                    = nonsensitive(data.aws_ssm_parameter.al2023_ami.value)
  instance_type          = var.instance_type
  subnet_id              = aws_subnet.public.id
  vpc_security_group_ids = [aws_security_group.app.id]
  key_name               = aws_key_pair.admin.key_name
  iam_instance_profile   = aws_iam_instance_profile.ec2.name

  # First-boot script: installs Docker, Compose, Buildx, Git and creates swap.
  # It contains NO secrets - the .env with passwords is created on the server.
  user_data = templatefile("${path.module}/user_data.sh.tftpl", {
    swap_size_gb = var.swap_size_gb
    repo_url     = var.repo_url
  })

  # Burstable types (t3/t4g): "standard" credits can never cause extra charges.
  dynamic "credit_specification" {
    for_each = local.is_burstable ? [1] : []
    content {
      cpu_credits = var.cpu_credits
    }
  }

  root_block_device {
    volume_type           = "gp3"
    volume_size           = var.root_volume_gb
    encrypted             = true
    delete_on_termination = true

    tags = {
      Name = "${local.name}-root-volume"
    }
  }

  # IMDSv2 only (protects instance metadata against SSRF)
  metadata_options {
    http_endpoint               = "enabled"
    http_tokens                 = "required"
    http_put_response_hop_limit = 2
  }

  lifecycle {
    # A newer Amazon Linux AMI or an edited bootstrap script must NOT destroy
    # the running server (and the PostgreSQL data on its disk).
    ignore_changes = [ami, user_data]
  }

  tags = {
    Name = "${local.name}-app-server"
  }

  depends_on = [aws_internet_gateway.main]
}

# Static public IPv4 address: survives instance stop/start, so the demo URL
# and the Postman baseUrl never change.
resource "aws_eip" "app" {
  domain   = "vpc"
  instance = aws_instance.app.id

  tags = {
    Name = "${local.name}-eip"
  }

  depends_on = [aws_internet_gateway.main]
}
