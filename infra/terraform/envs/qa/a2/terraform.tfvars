environment = "qa"
slot        = "A2"
region      = "us-west-2"

node_instance_types   = ["t3.large"]
node_desired_size     = 1
node_min_size         = 1
node_max_size         = 1
system_addon_replicas = 1
nat_gateway_count     = 1

services = ["core-savings-service", "interest-and-contributions-service"]

database_services = {
  "core-savings-service"               = "core_savings"
  "interest-and-contributions-service" = "interest_contributions"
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

# Brokers and MS-17 live in QA-A1 and are reached through their public endpoints.
# The broker Elastic IP changes at every A1 session: pass it with -var at apply time
#   broker_external_kafka_bootstrap = "<A1 EIP>:9094"
#   broker_external_amqps_endpoint  = "amqps://<A1 EIP>:5671/solidaria"
# and the CA of A1 with TF_VAR_ca_certificate_pem. A1 admits this account in broker_public_client_cidrs.
identity_origin = "https://bki2l06hla.execute-api.us-west-2.amazonaws.com"
