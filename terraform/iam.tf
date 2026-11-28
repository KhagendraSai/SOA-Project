# =============================================================================
# IAM role for the EC2 instance.
#
# Grants only AmazonSSMManagedInstanceCore, which enables AWS Systems Manager
# Session Manager: a browser-based shell (EC2 console > Connect > Session
# Manager) that works even if SSH is blocked, e.g. because your home IP
# changed. No access keys are stored on the server.
# =============================================================================

data "aws_iam_policy_document" "ec2_assume_role" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ec2.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "ec2" {
  name               = "${local.name}-ec2-role"
  description        = "EduPulse EC2 host role (SSM Session Manager)"
  assume_role_policy = data.aws_iam_policy_document.ec2_assume_role.json
}

resource "aws_iam_role_policy_attachment" "ssm_core" {
  role       = aws_iam_role.ec2.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "ec2" {
  name = "${local.name}-ec2-profile"
  role = aws_iam_role.ec2.name
}
