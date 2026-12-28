environment   = "prod"
slot          = "A1"
region        = "us-east-1"
platform_slot = true

node_instance_types = ["t3.large"]
node_desired_size   = 2
node_min_size       = 2
node_max_size       = 3
nat_gateway_count   = 2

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
aurora_reader_count   = 1
valkey_node_type      = "cache.t4g.micro"
valkey_replicas       = 1

api_throttling_rate_limit  = 500
api_throttling_burst_limit = 1000
log_retention_days         = 30

# Set after the first apply of PROD-A2 (infra/README.md): its NAT address and HTTP API.
# broker_public_client_cidrs = ["<A2 NAT EIP>/32"]
# remote_apis = {
#   "/api/savings" = "https://<A2 HTTP API>"
#   "/api/cash"    = "https://<A2 HTTP API>"
# }
