# PROD-A2, Kubernetes side. Only this file differs from envs/qa/a2-platform (principle E-03).
environment = "prod"
slot        = "A2"
region      = "us-east-1"
enable_xray = false

database_services = {
  "core-savings-service"               = "core_savings"
  "interest-and-contributions-service" = "interest_contributions"
  "teller-transactions-service"        = "teller_transactions"
}
