environment = "prod"
slot        = "A2"
region      = "us-east-1"

node_instance_types = ["t3.large"]
node_desired_size   = 2
node_min_size       = 2
node_max_size       = 3
nat_gateway_count   = 2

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
aurora_reader_count   = 1
valkey_node_type      = "cache.t4g.micro"
valkey_replicas       = 1

api_throttling_rate_limit  = 500
api_throttling_burst_limit = 1000
log_retention_days         = 30

# Brokers and MS-17 live in PROD-A1; see envs/qa/a2/terraform.tfvars for how these are filled in.
# broker_external_kafka_bootstrap = "<A1 EIP>:9094"
# broker_external_amqps_endpoint  = "amqps://<A1 EIP>:5671/solidaria"
# identity_origin                 = "https://<A1 HTTP API>"
