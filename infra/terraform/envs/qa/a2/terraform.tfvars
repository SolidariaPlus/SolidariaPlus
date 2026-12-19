environment   = "qa"
slot          = "A2"
region        = "us-west-2"
platform_slot = false

node_instance_types   = ["t3.large"]
node_desired_size     = 1
node_min_size         = 1
node_max_size         = 1
system_addon_replicas = 1
nat_gateway_count     = 1

services = ["core-savings-service"]

database_services = {
  "core-savings-service" = "core_savings"
}

# MS-03 keeps its revoked sessions in PostgreSQL, so it has no Valkey user.
cache_services = {}

aurora_instance_class = "db.t4g.medium"
aurora_reader_count   = 0
valkey_node_type      = "cache.t4g.micro"
valkey_replicas       = 0

api_throttling_rate_limit  = 200
api_throttling_burst_limit = 400
log_retention_days         = 14

# Brokers and MS-17 live in QA-A1 and are reached through their public endpoints. Fill these in once A1
# publishes a stable address (the Elastic IP of the broker changes at every session, see the README of the
# messaging module); the A1 broker must also admit the NAT address of this account in broker_public_client_cidrs.
# broker_external_kafka_bootstrap = "<A1 EIP>:9094"
# broker_external_amqps_endpoint  = "amqps://<A1 EIP>:5671/solidaria"
# identity_origin                 = "https://<A1 HTTP API>"
