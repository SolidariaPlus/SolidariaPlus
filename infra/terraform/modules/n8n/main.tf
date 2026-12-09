# n8n on one EC2 instance of A1 (KAN-89): the n8n image in Docker, Amazon Linux 2023,
# LabInstanceProfile, SQLite on the root volume. No public address and no inbound rule from the
# Internet; the editor is opened with a Session Manager port forward to 5678.
#
# Session mode: session_on = false stops the instance; the volume keeps workflows and credentials.

data "aws_region" "current" {}

data "aws_ssm_parameter" "al2023" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-x86_64"
}

locals {
  secret_name = "/solidaria/${var.environment}/n8n/encryption-key"
}

# Encrypts the credentials stored by n8n; losing it makes them unreadable.
resource "random_password" "encryption_key" {
  length  = 32
  special = false
}

resource "aws_secretsmanager_secret" "encryption_key" {
  name                    = local.secret_name
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "encryption_key" {
  secret_id     = aws_secretsmanager_secret.encryption_key.id
  secret_string = random_password.encryption_key.result
}

resource "aws_security_group" "n8n" {
  name        = "${var.name}-n8n"
  description = "n8n instance: port 5678 from EKS nodes and the bastion only"
  vpc_id      = var.vpc_id

  tags = {
    Name = "${var.name}-n8n"
  }
}

resource "aws_vpc_security_group_ingress_rule" "n8n" {
  for_each = var.client_security_group_ids

  security_group_id            = aws_security_group.n8n.id
  description                  = "n8n from ${each.key}"
  ip_protocol                  = "tcp"
  from_port                    = 5678
  to_port                      = 5678
  referenced_security_group_id = each.value
}

# Image pulls, AWS APIs and the services that the workflows call.
#trivy:ignore:AVD-AWS-0104
resource "aws_vpc_security_group_egress_rule" "n8n_all" {
  security_group_id = aws_security_group.n8n.id
  description       = "Image pulls, AWS APIs, workflow calls"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

resource "aws_instance" "n8n" {
  ami                    = data.aws_ssm_parameter.al2023.value
  instance_type          = var.instance_type
  subnet_id              = var.subnet_id
  vpc_security_group_ids = [aws_security_group.n8n.id]
  iam_instance_profile   = "LabInstanceProfile"

  user_data = templatefile("${path.module}/templates/n8n-user-data.sh.tftpl", {
    region      = data.aws_region.current.region
    secret_name = local.secret_name
    n8n_image   = var.n8n_image
  })
  user_data_replace_on_change = false

  metadata_options {
    http_tokens                 = "required"
    http_put_response_hop_limit = 1
  }

  maintenance_options {
    auto_recovery = "default"
  }

  root_block_device {
    volume_type           = "gp3"
    volume_size           = var.volume_size
    encrypted             = true
    delete_on_termination = false
  }

  tags = {
    Name = "${var.name}-n8n"
    role = "n8n"
  }

  lifecycle {
    # A replacement would lose the volume with the workflows and credentials.
    ignore_changes = [ami, user_data]
  }

  depends_on = [aws_secretsmanager_secret_version.encryption_key]
}

resource "aws_ec2_instance_state" "n8n" {
  instance_id = aws_instance.n8n.id
  state       = var.session_on ? "running" : "stopped"
}
