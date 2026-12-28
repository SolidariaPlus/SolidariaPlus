environment   = "qa"
slot          = "A1"
region        = "us-west-2"
platform_slot = true

node_instance_types   = ["t3.large"]
node_desired_size     = 1
node_min_size         = 1
node_max_size         = 1
system_addon_replicas = 1
nat_gateway_count     = 1

services = ["identity-access-service", "member-management-service"]

database_services = {
  "identity-access-service"   = "identity_access"
  "member-management-service" = "member_management"
}

cache_services = {
  "identity-access-service"   = "ia"
  "member-management-service" = "mm"
}

aurora_instance_class = "db.t4g.medium"
aurora_reader_count   = 0
valkey_node_type      = "cache.t4g.micro"
valkey_replicas       = 0

# A2 pods leave through this fixed NAT address.
broker_public_client_cidrs = ["54.71.202.36/32"]

# Savings (D-02) and teller (D-04) run in A2.
remote_apis = {
  "/api/savings" = "https://4dtp2c5yok.execute-api.us-west-2.amazonaws.com"
  "/api/cash"    = "https://4dtp2c5yok.execute-api.us-west-2.amazonaws.com"
}

api_throttling_rate_limit  = 200
api_throttling_burst_limit = 400
log_retention_days         = 14
