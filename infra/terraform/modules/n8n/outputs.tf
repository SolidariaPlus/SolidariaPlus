output "instance_id" {
  description = "EC2 instance of n8n."
  value       = aws_instance.n8n.id
}

output "security_group_id" {
  description = "Security group of n8n."
  value       = aws_security_group.n8n.id
}

output "private_ip" {
  description = "Private address; the webhook base is http://<private_ip>:5678."
  value       = aws_instance.n8n.private_ip
}

output "encryption_key_secret_arn" {
  description = "Secrets Manager secret with the n8n encryption key."
  value       = aws_secretsmanager_secret.encryption_key.arn
}
