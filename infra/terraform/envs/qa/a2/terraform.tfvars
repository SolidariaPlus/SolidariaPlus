environment = "qa"
slot        = "A2"
region      = "us-west-2"

node_instance_types   = ["t3.large"]
node_desired_size     = 1
node_min_size         = 1
node_max_size         = 1
system_addon_replicas = 1
nat_gateway_count     = 1

services = ["core-savings-service", "interest-and-contributions-service", "teller-transactions-service"]

database_services = {
  "core-savings-service"               = "core_savings"
  "interest-and-contributions-service" = "interest_contributions"
  "teller-transactions-service"        = "teller_transactions"
}

# SAD 6.5: the Valkey cache of A2 serves MS-08 only. MS-03 keeps its revoked sessions in PostgreSQL and MS-04 has no cache.
cache_services = {
  "teller-transactions-service" = "tt"
}

aurora_instance_class = "db.t4g.medium"
aurora_reader_count   = 0
valkey_node_type      = "cache.t4g.micro"
valkey_replicas       = 0

api_throttling_rate_limit  = 200
api_throttling_burst_limit = 400
log_retention_days         = 14

# Brokers and MS-17 live in QA-A1. The broker keeps its address; the CA is in a1-ca.crt.
# Update these if the A1 account is replaced.
broker_external_kafka_bootstrap = "32.190.219.195:9094"
broker_external_amqps_endpoint  = "amqps://32.190.219.195:5671/solidaria"
identity_origin                 = "https://i0mmqaihld.execute-api.us-west-2.amazonaws.com"
