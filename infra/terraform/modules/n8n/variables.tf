variable "name" {
  description = "Name prefix, for example solidaria-qa-a1."
  type        = string
}

variable "environment" {
  description = "Environment: qa or prod."
  type        = string
}

variable "session_on" {
  description = "True runs the instance; false stops it and keeps the volume."
  type        = bool
}

variable "vpc_id" {
  description = "VPC of the account."
  type        = string
}

variable "subnet_id" {
  description = "Private application subnet (image pulls go through the NAT gateway)."
  type        = string
}

variable "client_security_group_ids" {
  description = "Security groups allowed on port 5678 (EKS nodes, bastion), by a static key."
  type        = map(string)
}

variable "instance_type" {
  description = "Instance type of n8n."
  type        = string
  default     = "t3.small"
}

variable "volume_size" {
  description = "Root volume in GiB: workflows, credentials and execution history (SQLite)."
  type        = number
  default     = 20
}

variable "n8n_image" {
  description = "n8n image; pin the version."
  type        = string
  default     = "docker.n8n.io/n8nio/n8n:1.123.0"
}
