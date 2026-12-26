# Account slot A2 of one environment: savings domain (MS-03 core-savings-service, MS-04
# interest-and-contributions-service).
#
# Applied by the self-hosted runner of the account (bootstrap/ creates the state bucket, the VPC and the runner):
#   infra.yml    on a push to qa (QA) or main (Production), with the current session value
#   session.yml  session=on (twice: the second pass wires the HTTP API to the ALB) or session=off
#
# Holds only: NAT gateway, EKS, ECR, ALB (created by the Ingress), HTTP API, bastion, Aurora, Valkey
# and the secrets and parameters of its services. The CA, brokers, directory, n8n and the MS-01 and
# MS-17 resources live in account A1 only.
#
# Resources with an hourly price depend on var.session: NAT gateways, EKS cluster and node group,
# Valkey. Aurora is stopped, not deleted. The rest has no hourly price and stays.

locals {
  environment_tag = var.environment == "prod" ? "production" : "qa"
  name            = "solidaria-${var.environment}-${lower(var.slot)}"
  session_on      = var.session == "on"
}

# ---------------------------------------------------------------------------------------------
# Permanent network and runner, created by infra/terraform/bootstrap
# ---------------------------------------------------------------------------------------------
data "aws_vpc" "this" {
  tags = {
    Name = local.name
  }
}

data "aws_subnets" "public" {
  filter {
    name   = "vpc-id"
    values = [data.aws_vpc.this.id]
  }

  tags = {
    tier = "public"
  }
}

data "aws_subnet" "public" {
  for_each = toset(data.aws_subnets.public.ids)

  id = each.value
}

data "aws_security_group" "runner" {
  vpc_id = data.aws_vpc.this.id
  name   = "${local.name}-runner"
}

locals {
  public_subnets     = sort([for subnet in data.aws_subnet.public : "${subnet.availability_zone}|${subnet.id}"])
  availability_zones = [for entry in local.public_subnets : split("|", entry)[0]]
  public_subnet_ids  = [for entry in local.public_subnets : split("|", entry)[1]]
}

# ---------------------------------------------------------------------------------------------
# Persistent security groups (no hourly price): the stores and the broker admit them, so their
# rules survive the recreation of the cluster at every session.
# ---------------------------------------------------------------------------------------------
resource "aws_security_group" "nodes" {
  name        = "${local.name}-nodes"
  description = "Added to every EKS node of ${local.name}"
  vpc_id      = data.aws_vpc.this.id

  tags = {
    Name = "${local.name}-nodes"
  }
}

resource "aws_vpc_security_group_ingress_rule" "nodes_self" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "Node to node"
  ip_protocol                  = "-1"
  referenced_security_group_id = aws_security_group.nodes.id
}

# Pods reach AWS APIs, the broker Elastic IP and image registries through the NAT gateway.
#trivy:ignore:AVD-AWS-0104
resource "aws_vpc_security_group_egress_rule" "nodes_all" {
  security_group_id = aws_security_group.nodes.id
  description       = "Outbound"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

resource "aws_security_group" "alb" {
  name        = "${local.name}-alb"
  description = "ALB of the Ingress (AWS Load Balancer Controller); admits the VPC link"
  vpc_id      = data.aws_vpc.this.id

  tags = {
    Name = "${local.name}-alb"
  }
}

resource "aws_vpc_security_group_egress_rule" "alb_nodes" {
  security_group_id            = aws_security_group.alb.id
  description                  = "To the pods on the nodes"
  ip_protocol                  = "tcp"
  from_port                    = 0
  to_port                      = 65535
  referenced_security_group_id = aws_security_group.nodes.id
}

# The ALB reaches the pods by IP (target-type ip), and the pods sit on the ENIs of the nodes. The
# egress rule above is not enough: the nodes must admit the ALB. The AWS Load Balancer Controller
# is meant to add this rule itself, but it does not in the Learner Lab (targets stay unhealthy with
# Target.Timeout), so it is declared here, on a security group that survives the sessions.
resource "aws_vpc_security_group_ingress_rule" "nodes_from_alb" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "Pod ports from the ALB of the Ingress"
  ip_protocol                  = "tcp"
  from_port                    = 1024
  to_port                      = 65535
  referenced_security_group_id = aws_security_group.alb.id
}

locals {
  store_clients = {
    nodes   = aws_security_group.nodes.id
    bastion = module.bastion.security_group_id
  }
}

# ---------------------------------------------------------------------------------------------
# Network, compute and registry (KAN-29)
# ---------------------------------------------------------------------------------------------
module "network" {
  source = "../../../modules/network"

  name               = local.name
  vpc_id             = data.aws_vpc.this.id
  vpc_cidr           = data.aws_vpc.this.cidr_block
  availability_zones = local.availability_zones
  public_subnet_ids  = local.public_subnet_ids
  session_on         = local.session_on
  nat_gateway_count  = var.nat_gateway_count
  # The broker of A1 admits these addresses, so they stay between sessions
  keep_nat_addresses   = true
  enable_ssm_endpoints = false
  cluster_name         = local.name
}

module "alerting" {
  source = "../../../modules/alerting"

  name                      = local.name
  environment               = var.environment
  slot                      = var.slot
  alert_email               = var.alert_email
  log_retention_days        = var.log_retention_days
  aurora_cluster_identifier = length(var.database_services) > 0 ? module.aurora[0].cluster_identifier : ""
  create_aurora_alarm       = length(var.database_services) > 0
}

module "eks" {
  source = "../../../modules/eks-cluster"

  name                   = local.name
  environment            = var.environment
  slot                   = var.slot
  session_on             = local.session_on
  kubernetes_version     = var.kubernetes_version
  subnet_ids             = module.network.private_app_subnet_ids
  node_security_group_id = aws_security_group.nodes.id
  api_client_security_group_ids = {
    runner  = data.aws_security_group.runner.id
    bastion = module.bastion.security_group_id
  }
  node_instance_types   = var.node_instance_types
  node_desired_size     = var.node_desired_size
  node_min_size         = var.node_min_size
  node_max_size         = var.node_max_size
  system_addon_replicas = var.system_addon_replicas

  # The NAT route must exist before the nodes join; the log group before the control plane.
  # A module depends_on would replace the cluster on any change in those modules.
  prerequisites = concat(module.network.egress_route_ids, [module.alerting.eks_log_group])
}

module "ecr" {
  source = "../../../modules/ecr"

  repositories     = toset(var.services)
  pull_account_ids = var.promotion_pull_account_ids
}

# ---------------------------------------------------------------------------------------------
# Data stores, secrets and bastion (KAN-30)
# ---------------------------------------------------------------------------------------------
module "bastion" {
  source = "../../../modules/bastion"

  name       = local.name
  vpc_id     = data.aws_vpc.this.id
  subnet_ids = module.network.private_app_subnet_ids
}

module "aurora" {
  source = "../../../modules/aurora"
  count  = length(var.database_services) > 0 ? 1 : 0

  name                      = local.name
  environment               = var.environment
  session_on                = local.session_on
  vpc_id                    = data.aws_vpc.this.id
  subnet_ids                = module.network.private_data_subnet_ids
  client_security_group_ids = local.store_clients
  services                  = var.database_services
  instance_class            = var.aurora_instance_class
  reader_count              = var.aurora_reader_count
}

module "valkey" {
  source = "../../../modules/valkey"
  count  = length(var.cache_services) > 0 ? 1 : 0

  name                      = local.name
  environment               = var.environment
  session_on                = local.session_on
  vpc_id                    = data.aws_vpc.this.id
  subnet_ids                = module.network.private_data_subnet_ids
  client_security_group_ids = local.store_clients
  services                  = var.cache_services
  node_type                 = var.valkey_node_type
  replicas                  = var.valkey_replicas
}

# ---------------------------------------------------------------------------------------------
# Client entry (KAN-32). The ALB is created by the Ingress of the shared Helm chart; the second
# pass of session-start finds it by the tags of the AWS Load Balancer Controller.
# ---------------------------------------------------------------------------------------------
data "aws_lbs" "ingress" {
  count = local.session_on ? 1 : 0

  tags = {
    "elbv2.k8s.aws/cluster" = local.name
    "ingress.k8s.aws/stack" = local.name
  }
}

data "aws_lb_listener" "ingress_http" {
  count = local.session_on && length(try(data.aws_lbs.ingress[0].arns, [])) > 0 ? 1 : 0

  load_balancer_arn = one(data.aws_lbs.ingress[0].arns)
  port              = 80
}

module "http_api" {
  source = "../../../modules/http-api"

  name                   = local.name
  environment            = var.environment
  vpc_id                 = data.aws_vpc.this.id
  subnet_ids             = module.network.private_app_subnet_ids
  alb_security_group_id  = aws_security_group.alb.id
  alb_listener_arn       = try(data.aws_lb_listener.ingress_http[0].arn, "")
  cors_allow_origins     = var.cors_allow_origins
  throttling_rate_limit  = var.api_throttling_rate_limit
  throttling_burst_limit = var.api_throttling_burst_limit
}

# ---------------------------------------------------------------------------------------------
# Settings read by the services and the pipelines (/solidaria/<env>/<service>/...)
# ---------------------------------------------------------------------------------------------
module "service_settings" {
  source = "../../../modules/service-settings"

  environment = var.environment
  # The brokers and MS-17 live in account A1 and are reached through their public endpoints.
  parameters = merge(
    var.broker_external_kafka_bootstrap != "" ? {
      for service in var.services : "${service}/kafka/bootstrap-servers" => var.broker_external_kafka_bootstrap
    } : {},
    var.broker_external_amqps_endpoint != "" ? {
      for service in var.services : "${service}/rabbitmq/endpoint" => var.broker_external_amqps_endpoint
    } : {},
    var.identity_origin != "" ? {
      for service in var.services : "${service}/identity/origin" => var.identity_origin
    } : {},
  )
  # Secrets that no other module writes (db: aurora, cache: valkey).
  secrets = merge(local.ms03 ? {
    "core-savings-service/m2m-client" = "Credentials of the M2M client solidaria-services of account A1 (copy of identity-access-service/m2m-client there, set by hand): clientId, clientSecret"
    # The SCRAM password is created in A1 by the messaging module (kafka/users); copy the same value here by hand
    "kafka/users/core-savings-service" = "SCRAM-SHA-512 password of the Kafka user core-savings-service (copy of the secret of account A1, set by hand)"
    } : {}, local.ms04 ? {
    "interest-and-contributions-service/m2m-client"  = "Credentials of the M2M client solidaria-services of account A1 (copy of identity-access-service/m2m-client there, set by hand): clientId, clientSecret"
    "kafka/users/interest-and-contributions-service" = "SCRAM-SHA-512 password of the Kafka user interest-and-contributions-service (copy of the secret of account A1, set by hand)"
  } : {})
  initial_values = merge(local.ms03 ? {
    "core-savings-service/m2m-client" = jsonencode({ clientId = "solidaria-services", clientSecret = "PENDING" })
    } : {}, local.ms04 ? {
    "interest-and-contributions-service/m2m-client" = jsonencode({ clientId = "solidaria-services", clientSecret = "PENDING" })
  } : {})
}

locals {
  ms03 = contains(var.services, "core-savings-service")
  ms04 = contains(var.services, "interest-and-contributions-service")
}

# Values that the workflows and the platform root read (no account ids in workflows).
resource "aws_ssm_parameter" "platform" {
  for_each = {
    "cluster-name"           = local.name
    "alb-security-group-id"  = aws_security_group.alb.id
    "node-security-group-id" = aws_security_group.nodes.id
    "vpc-id"                 = data.aws_vpc.this.id
    "http-api-endpoint"      = module.http_api.api_endpoint
    "apps-log-group"         = module.alerting.apps_log_group
  }

  name  = "/solidaria/${var.environment}/${lower(var.slot)}/platform/${each.key}"
  type  = "String"
  value = each.value
}

# CA of A1: the services validate the TLS certificate of the broker with it.
locals {
  # Public certificate of the CA of A1, versioned so that the pipelines apply the same value.
  ca_file        = "${path.root}/a1-ca.crt"
  ca_certificate = var.ca_certificate_pem != "" ? var.ca_certificate_pem : (fileexists(local.ca_file) ? file(local.ca_file) : "")
}

resource "aws_ssm_parameter" "ca_certificate" {
  count = local.ca_certificate != "" ? 1 : 0

  name  = "/solidaria/${var.environment}/pki/ca-certificate"
  type  = "String"
  tier  = "Advanced"
  value = local.ca_certificate
}

resource "aws_ssm_parameter" "session_state" {
  name        = "/solidaria/${var.environment}/${lower(var.slot)}/session/state"
  description = "Session state of the slot, read by the deployment workflows and the status endpoint (ADR-106)."
  type        = "String"
  value       = var.session
}
