# QA-A2, Kubernetes side. Only this file differs from envs/prod/a2-platform (principle E-03).
environment = "qa"
slot        = "A2"
region      = "us-west-2"
enable_xray = false

database_services = {
  "core-savings-service"               = "core_savings"
  "interest-and-contributions-service" = "interest_contributions"
  "teller-transactions-service"        = "teller_transactions"
}
