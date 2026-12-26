# Parameter Store entries and Secrets Manager placeholders of the services of one account
# (KAN-30). Names follow /solidaria/<env>/<service>/<key>, as LocalStack does on localhost.
# - parameters: plain settings known to Terraform (for example the broker bootstrap address).
# - secrets: entries whose value is filled in at deployment or by hand; Terraform creates them with
#   a placeholder and never overwrites the value afterwards. No value is ever written in Git.
# - managed_values: secrets whose value Terraform keeps up to date.
# - hashed_values: the same for salted hashes, rewritten only when their version changes.
# - initial_values: optional first value of some of those secrets (generated keys, JSON skeletons),
#   written once instead of the placeholder; later manual changes (rotation) are kept.

terraform {
  required_version = ">= 1.11"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }
}

variable "environment" {
  description = "Environment: qa or prod."
  type        = string
}

variable "parameters" {
  description = "Plain settings: \"<service>/<key>\" => value."
  type        = map(string)
  default     = {}
}

variable "secrets" {
  description = "Secrets filled in later: \"<service>/<key>\" => description."
  type        = map(string)
  default     = {}
}

variable "initial_values" {
  description = "Optional first value of a secret of var.secrets: \"<service>/<key>\" => value. Missing keys get \"PENDING\"."
  type        = map(string)
  default     = {}
  sensitive   = true
}

variable "managed_values" {
  description = "Value that Terraform keeps in a secret of var.secrets: \"<service>/<key>\" => value."
  type        = map(string)
  default     = {}
  sensitive   = true
}

variable "hashed_values" {
  description = "Salted hash kept in a secret of var.secrets: \"<service>/<key>\" => value."
  type        = map(string)
  default     = {}
  sensitive   = true
}

variable "hashed_versions" {
  description = "For each key of hashed_values, a digest of its plain value: the secret is rewritten when it changes."
  type        = map(string)
  default     = {}
}

locals {
  managed_keys = nonsensitive(toset(keys(var.managed_values)))
  hashed_keys  = nonsensitive(toset(keys(var.hashed_values)))
}

resource "aws_ssm_parameter" "this" {
  for_each = var.parameters

  name  = "/solidaria/${var.environment}/${each.key}"
  type  = "String"
  value = each.value
}

resource "aws_secretsmanager_secret" "this" {
  for_each = var.secrets

  name                    = "/solidaria/${var.environment}/${each.key}"
  description             = each.value
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "placeholder" {
  for_each = { for key, description in var.secrets : key => description if !contains(local.managed_keys, key) && !contains(local.hashed_keys, key) }

  secret_id     = aws_secretsmanager_secret.this[each.key].id
  secret_string = lookup(var.initial_values, each.key, "PENDING")

  lifecycle {
    ignore_changes = [secret_string]
  }
}

resource "aws_secretsmanager_secret_version" "managed" {
  for_each = local.managed_keys

  secret_id     = aws_secretsmanager_secret.this[each.key].id
  secret_string = var.managed_values[each.key]
}

resource "terraform_data" "hashed_version" {
  for_each = local.hashed_keys

  triggers_replace = var.hashed_versions[each.key]
}

resource "aws_secretsmanager_secret_version" "hashed" {
  for_each = local.hashed_keys

  secret_id     = aws_secretsmanager_secret.this[each.key].id
  secret_string = var.hashed_values[each.key]

  lifecycle {
    ignore_changes        = [secret_string]
    replace_triggered_by  = [terraform_data.hashed_version[each.key]]
    create_before_destroy = true
  }
}

output "parameter_names" {
  description = "Created parameter names."
  value       = [for parameter in aws_ssm_parameter.this : parameter.name]
}

output "secret_names" {
  description = "Created secret names."
  value       = [for secret in aws_secretsmanager_secret.this : secret.name]
}

# Secrets that were placeholders before: updated in place
moved {
  from = aws_secretsmanager_secret_version.placeholder["identity-access-service/m2m-client"]
  to   = aws_secretsmanager_secret_version.managed["identity-access-service/m2m-client"]
}

moved {
  from = aws_secretsmanager_secret_version.placeholder["identity-access-service/ldap"]
  to   = aws_secretsmanager_secret_version.managed["identity-access-service/ldap"]
}

moved {
  from = aws_secretsmanager_secret_version.placeholder["identity-access-service/clients"]
  to   = aws_secretsmanager_secret_version.hashed["identity-access-service/clients"]
}

moved {
  from = aws_secretsmanager_secret_version.placeholder["core-savings-service/m2m-client"]
  to   = aws_secretsmanager_secret_version.managed["core-savings-service/m2m-client"]
}

moved {
  from = aws_secretsmanager_secret_version.placeholder["kafka/users/core-savings-service"]
  to   = aws_secretsmanager_secret_version.managed["kafka/users/core-savings-service"]
}
